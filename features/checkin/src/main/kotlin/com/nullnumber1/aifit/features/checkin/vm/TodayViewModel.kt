package com.nullnumber1.aifit.features.checkin.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.defaultPlaceId
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.supportsRunning
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.today.BlockLine
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.NextWorkoutUi
import com.nullnumber1.aifit.features.checkin.today.RunPlacesUi
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import com.nullnumber1.aifit.features.checkin.today.runSessionPlan
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-off navigation requests emitted by the Today screen. */
sealed interface TodayEvent {
  /** [blockIndex] is the block the preview scrolls to; null opens the top of the plan. */
  data class OpenPreview(val id: String, val blockIndex: Int? = null) : TodayEvent

  data class OpenRun(val id: String) : TodayEvent
}

private data class GenerationState(
  val generating: Boolean = false,
  val error: GenerationErrorKind? = null,
  val lateCaption: Boolean = false,
  val progress: WorkoutStreamProgress? = null,
  val elapsedSeconds: Int? = null,
)

/** One repository read, kept as a value so `combine` survives a failed collection. */
internal sealed interface Read<out T> {
  data class Success<T>(val value: T) : Read<T>

  /** The read failed after a value was already shown; that value must stay on screen. */
  data class Stale<T>(val value: T) : Read<T>

  data object Failed : Read<Nothing>
}

internal fun <T> Read<T>.valueOrNull(): T? =
  when (this) {
    is Read.Success -> value
    is Read.Stale -> value
    Read.Failed -> null
  }

internal fun <T> Flow<T>.asRead(): Flow<Read<T>> = flow {
  var last: Read<T> = Read.Failed
  try {
    collect { value ->
      last = Read.Success(value)
      emit(last)
    }
  } catch (failure: CancellationException) {
    throw failure
  } catch (_: Exception) {
    emit(
      when (val previous = last) {
        is Read.Success -> Read.Stale(previous.value)
        is Read.Stale -> previous
        Read.Failed -> Read.Failed
      },
    )
  }
}

internal const val MINUTE_TICK_MS = 60_000L

/**
 * Current instants for date-dependent values. Emits immediately, then at most once a minute, so a
 * date or greeting boundary is picked up without a repository emission or a tab switch.
 */
internal fun minuteTicker(clock: Clock): Flow<Instant> = flow {
  while (true) {
    emit(clock.now())
    delay(MINUTE_TICK_MS)
  }
}

/**
 * Resolves the zone for every recompute. A host passing the device zone keeps following changes to
 * it; a host passing a fixed zone, such as UTC in previews, keeps that zone.
 */
internal fun zoneProviderFor(zone: ZoneId): () -> ZoneId {
  val followsSystem = zone == ZoneId.systemDefault()
  return { if (followsSystem) ZoneId.systemDefault() else zone }
}

/** One repository snapshot; the tick and the zone are read when this snapshot is turned into UI. */
private data class TodayInputs(
  val ai: Read<AiSettings>,
  val next: Read<WorkoutRecord?>,
  val all: Read<List<WorkoutRecord>>,
  val progress: GenerationState,
  val runPlaces: RunPlacesUi?,
)

/** Hosts Today state and generation; the screen stays stateless (F4, F9). */
class TodayViewModel(
  private val workouts: WorkoutRepository,
  settings: SettingsRepository,
  private val generator: WorkoutGenerator,
  private val clock: Clock,
  /**
   * Current-instant signal. A system clock drives a real minute ticker; an injected clock supplies
   * its own instants and is read once, so hosts control exactly when state is recomputed.
   */
  private val ticks: Flow<Instant> =
    if (clock === Clock.System) minuteTicker(clock) else flowOf(clock.now()),
  /** Zone supplied by the host; the device zone keeps being re-read, a fixed zone stays fixed. */
  zone: ZoneId = ZoneId.systemDefault(),
  /** Read on every recompute so a zone change made while the app was away is picked up. */
  private val zoneProvider: () -> ZoneId = zoneProviderFor(zone),
) : ViewModel() {

  private val generation = MutableStateFlow(GenerationState())
  private val runPlaces = MutableStateFlow<RunPlacesUi?>(null)
  private var startingRun = false
  private val retryRead = MutableStateFlow(0)
  private val navigation = Channel<TodayEvent>(Channel.BUFFERED)
  private var lastRequest: (suspend () -> Unit)? = null
  private var generationJob: Job? = null
  private var captionJob: Job? = null
  /** The route reports its own visibility: a result is kept even when the tab is not on screen. */
  @Volatile var isActive: Boolean = true

  val events: Flow<TodayEvent> = navigation.receiveAsFlow()

  val state: StateFlow<TodayUiState> =
    retryRead
      .flatMapLatest {
        combine(
            settings.ai.asRead(),
            workouts.observeNext().asRead(),
            workouts.observeAll().asRead(),
            generation,
            runPlaces,
          ) { ai, next, all, progress, places ->
            TodayInputs(ai, next, all, progress, places)
          }
          .combine(ticks) { inputs, now ->
            todayState(
              inputs.ai,
              inputs.next,
              inputs.all,
              inputs.progress,
              inputs.runPlaces,
              now,
              zoneProvider(),
            )
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(RETRY_STOP_TIMEOUT_MS),
        initialValue = TodayUiState.Loading,
      )

  /** Restarts the repository reads after a failed one; generation retry is [retry]. */
  fun retryLoad() {
    retryRead.update { it + 1 }
    if (runPlaces.value?.failed == true) retryRunPlaces()
  }

  /**
   * Generate ahead of a workout, without a check-in (F9). The default place is passed beside the
   * absent check-in: the request keeps its implicit duration and the saved workout still records
   * the place. No portable items are carried.
   */
  fun generateWithoutCheckin() = launchRequest { generate(null, resolvePlace = true) }

  /**
   * Opens the place sheet for a run session (F18). The same default as a check-in is used, narrowed
   * to the places that have a running route or a treadmill. No AI request is made.
   */
  fun openRunSheet() {
    if (generation.value.generating || runPlaces.value != null) return
    runPlaces.value = RunPlacesUi(emptyList(), null, starting = true)
    viewModelScope.launch {
      // A second active session would strand the workout the owner is already doing (F7).
      if (workoutInProgress()) {
        runPlaces.value = null
        return@launch
      }
      val options =
        try {
          generator.checkinOptions()
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          runPlaces.value = RunPlacesUi(emptyList(), null, failed = true)
          return@launch
        }
      val places = options.places.filter(Place::supportsRunning)
      val default =
        defaultPlaceId(options, clock.now(), zoneProvider())?.takeIf { id ->
          places.any { it.id == id }
        } ?: places.firstOrNull()?.id
      runPlaces.value = RunPlacesUi(places, default, noPlace = places.isEmpty())
    }
  }

  /** Selects another place in the open sheet. */
  fun selectRunPlace(id: String) {
    runPlaces.update { current ->
      current?.takeIf { it.places.any { place -> place.id == id } }?.copy(selectedId = id)
    }
  }

  fun closeRunSheet() {
    runPlaces.value = null
  }

  /** Repeats a failed options read; an empty place list is not a transport failure. */
  private fun retryRunPlaces() {
    runPlaces.value = null
    openRunSheet()
  }

  /** Saves a free run session with its place and starts it, with no generation (F18). */
  fun startRun() {
    val draft = runPlaces.value
    val place = draft?.places?.firstOrNull { it.id == draft.selectedId } ?: return
    if (draft.starting || startingRun) return
    startingRun = true
    // A retry is a new attempt: the previous failure must not stay on screen while it runs.
    runPlaces.update { current -> current?.copy(saveFailed = false) }
    viewModelScope.launch {
      try {
        val id = workouts.createRunSession(runSessionPlan(place), place.id, clock.now())
        runPlaces.value = null
        navigation.send(TodayEvent.OpenRun(id))
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        if (workoutInProgress()) {
          // Another start won while the sheet was open. Today under it already says what to do.
          runPlaces.value = null
        } else {
          runPlaces.update { current ->
            current?.copy(saveFailed = true, starting = false)
          }
        }
      } finally {
        startingRun = false
      }
    }
  }

  /** One workout is in progress at a time (F7). A failed read is left to the storage check. */
  private suspend fun workoutInProgress(): Boolean =
    try {
      workouts.observeNext().first()?.status == WorkoutStatus.InProgress
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      false
    }

  /** Repeat the last generation attempt. */
  fun retry() {
    lastRequest?.let(::launchRequest)
  }

  /** Abort an in-flight request: no error, no navigation, and the saved workout stays put. */
  fun cancel() {
    generation.value = GenerationState()
    captionJob?.cancel()
    captionJob = null
    generationJob?.cancel()
    generationJob = null
  }

  /** Leave the failure and return to the normal state. A running generation is not affected. */
  fun dismissError() {
    generation.update { it.copy(error = null) }
  }

  /** Open the next workout as a run when it has started, otherwise as a preview. */
  fun openNext() {
    viewModelScope.launch {
      val next = workouts.observeNext().first() ?: return@launch
      val event =
        if (next.status == WorkoutStatus.InProgress) TodayEvent.OpenRun(next.id)
        else TodayEvent.OpenPreview(next.id)
      navigation.send(event)
    }
  }

  /**
   * Open the next workout in the preview, scrolled to [blockIndex] when it is set. Works while the
   * workout is InProgress too: the plan is shown and the run is entered from the preview's action.
   */
  fun openPreview(blockIndex: Int? = null) {
    viewModelScope.launch {
      val next = workouts.observeNext().first() ?: return@launch
      navigation.send(TodayEvent.OpenPreview(next.id, blockIndex))
    }
  }

  private fun launchRequest(request: suspend () -> Unit) {
    // Two presses in one frame must not abort the first request and leave the spinner running:
    // cancel() is the only place that aborts a request.
    if (generation.value.generating || generationJob?.isActive == true) return
    lastRequest = request
    generationJob = viewModelScope.launch {
      // Today offers no new plan during a workout (F7).
      if (!workoutInProgress()) request()
    }
  }

  /** A failed options read is a generation failure, so retry() repeats the whole request. */
  private suspend fun resolvedPlace(place: Place?, resolvePlace: Boolean): Place? {
    if (!resolvePlace) return place
    val options = generator.checkinOptions()
    val placeId = defaultPlaceId(options, clock.now(), zoneProvider())
    return options.places.firstOrNull { it.id == placeId }
  }

  private suspend fun generate(
    checkin: Checkin?,
    place: Place? = null,
    resolvePlace: Boolean = false,
  ) {
    if (generation.value.generating) return
    generation.value =
      GenerationState(
        generating = true,
        progress = WorkoutStreamProgress(WorkoutStreamStage.Connecting),
        elapsedSeconds = 0,
      )
    // One timer drives both the elapsed seconds and the late caption, so a long request does not
    // look frozen. The screen itself stays stateless and free of repeating effects.
    val caption = viewModelScope.launch {
      while (true) {
        delay(ELAPSED_TICK_MS)
        generation.update { current ->
          if (!current.generating) {
            current
          } else {
            val next = (current.elapsedSeconds ?: 0) + 1
            current.copy(
              elapsedSeconds = next,
              lateCaption = current.lateCaption || next >= LATE_CAPTION_SECONDS,
            )
          }
        }
      }
    }
    captionJob = caption
    try {
      val outcome = runCatching {
        val targetPlace = resolvedPlace(place, resolvePlace)
        generator.generate(
          checkin,
          onProgress = { update ->
            generation.update { current ->
              if (current.generating) current.copy(progress = update) else current
            }
          },
          place = targetPlace,
        )
      }
        .getOrElse { failure ->
          if (failure is CancellationException) throw failure
          // A broken transport must not leave the screen stuck in progress (F4).
          GenerationOutcome.Failed(AiFailureKind.Server, listOf(failure.message.orEmpty()))
        }
      when (outcome) {
        is GenerationOutcome.Generated -> {
          // The plan is already saved, so leaving the tab never loses it. Only jump to preview when
          // Today is the screen the user is looking at; otherwise the ready card appears on return.
          if (isActive) navigation.send(TodayEvent.OpenPreview(outcome.workoutId))
          generation.value = GenerationState()
        }
        GenerationOutcome.NotConfigured ->
          generation.value = GenerationState(error = GenerationErrorKind.NotConfigured)
        is GenerationOutcome.Failed ->
          generation.value = GenerationState(error = outcome.kind.toGenerationErrorKind())
      }
    } finally {
      caption.cancel()
      if (captionJob === caption) captionJob = null
      // A cancellation raised by a closed transport bypasses the outcome branch above. Never leave
      // the spinner running: report it as a server failure that the user can retry.
      if (generation.value.generating) {
        generation.value = GenerationState(error = GenerationErrorKind.Server)
      }
    }
  }

  private companion object {
    const val RETRY_STOP_TIMEOUT_MS = 5_000L
    const val ELAPSED_TICK_MS = 1_000L
    const val LATE_CAPTION_SECONDS = 10
  }
}

/**
 * An error is shown only when there is nothing left to display: a failed first read of settings or
 * of the next workout. Once a workout (or the settings behind it) has been shown, a later read
 * failure keeps the last successful value, as generation errors do (#183); only the "days since
 * last" caption can be dropped.
 */
private fun todayState(
  ai: Read<AiSettings>,
  next: Read<WorkoutRecord?>,
  all: Read<List<WorkoutRecord>>,
  progress: GenerationState,
  runPlaces: RunPlacesUi?,
  now: Instant,
  zone: ZoneId,
): TodayUiState =
  if (ai is Read.Failed || next is Read.Failed) {
    TodayUiState.Error
  } else {
    ai.valueOrNull()?.let { aiSettings ->
      val upcoming = next.valueOrNull()
      val allRecords = all.valueOrNull()
      when {
        aiSettings.baseUrl.isBlank() || aiSettings.model.isBlank() || !aiSettings.hasKey ->
          TodayUiState.NeedsSetup
        upcoming == null && allRecords == null -> TodayUiState.Error
        else ->
          TodayUiState.Ready(
            next = upcoming?.let { toNextWorkout(it, now, zone) },
            daysSinceLast = allRecords?.daysSinceLast(now, zone),
            generating = progress.generating,
            error = progress.error,
            dayPart = DayPart.at(now.toJavaInstant().atZone(zone).hour),
            lateGenerating = progress.lateCaption,
            generationProgress = progress.progress,
            generationElapsedSeconds = progress.elapsedSeconds,
            runPlaces = runPlaces,
            runAvailable = upcoming?.status != WorkoutStatus.InProgress,
          )
      }
    } ?: TodayUiState.Error
  }

private fun toNextWorkout(record: WorkoutRecord, now: Instant, zone: ZoneId): NextWorkoutUi {
  val today = now.toJavaInstant().atZone(zone).toLocalDate()
  val startedOn = record.startedAt?.toJavaInstant()?.atZone(zone)?.toLocalDate()
  // A session that crossed midnight is already a day old, even if it is still running.
  val unfinishedStart = startedOn?.takeIf {
    record.status == WorkoutStatus.InProgress && it < today
  }
  return NextWorkoutUi(
    id = record.id,
    title = record.plan.title,
    estimatedMinutes = record.plan.estimatedMinutes,
    blocks = record.plan.blocks.map { BlockLine(it.kind, it.format, it.items.size) },
    inProgress = record.status == WorkoutStatus.InProgress,
    isRunSession = record.isRunSession(),
    unfinishedStart = unfinishedStart,
  )
}

/** Whole days between the latest completion and today, never negative. */
private fun List<WorkoutRecord>.daysSinceLast(now: Instant, zone: ZoneId): Int? {
  val completed =
    asSequence()
      .filter { it.status == WorkoutStatus.Completed }
      .mapNotNull { it.completedAt }
      .maxOrNull() ?: return null
  val today = now.toJavaInstant().atZone(zone).toLocalDate()
  val lastDay = completed.toJavaInstant().atZone(zone).toLocalDate()
  return maxOf(0, ChronoUnit.DAYS.between(lastDay, today).toInt())
}
