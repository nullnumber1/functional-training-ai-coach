package com.nullnumber1.aifit.acceptance

import android.app.Application
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.AppGraph
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import dev.zacsweers.metro.createGraphFactory
import java.time.ZoneId
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowPausedLooper

/** A synthetic note that no other row of the database contains. */
internal const val DRAFT_NOTE = "Synthetic draft note about squats"

internal const val DRAFT_DB = "aifit.db"

private const val DRAFT_WAIT_MS = 5_000L
private const val DRAFT_SETTLE_MS = 300L
private const val DRAFT_POLL_MS = 10L

internal val draftOffline: DebriefExtraction = DebriefExtraction.Failed(AiFailureKind.Offline)

internal val draftReview: DebriefExtraction =
  DebriefExtraction.Extracted(DebriefFacts(), null, emptyList())

internal val draftQuestion: DebriefExtraction =
  DebriefExtraction.Extracted(DebriefFacts(), "Synthetic question?", emptyList())

/** Effort, note and block marks as the summary shows them. */
internal data class DraftForm(
  val effort: Int?,
  val note: String,
  val ratings: List<BlockRating?>,
)

internal val draftForm = DraftForm(7, DRAFT_NOTE, listOf(BlockRating.Hard, null))

internal val emptyForm = DraftForm(null, "", listOf(null, null))

private fun draftBlock(kind: BlockKind, format: BlockFormat, exerciseId: String) =
  Block(
    kind = kind,
    format = format,
    timer = TimerSpec(null, null, null, null, null, null),
    items = listOf(Item(exerciseId, null, 3, 8, null, null, null, null, 90, null)),
    note = null,
  )

/** A plan with a strength block and a timed block. */
internal val draftPlan: WorkoutPlan =
  WorkoutPlan(
    title = "Synthetic session",
    rationale = "Synthetic plan.",
    estimatedMinutes = 40,
    blocks =
      listOf(
        draftBlock(BlockKind.Strength, BlockFormat.Sets, "Barbell_Squat"),
        draftBlock(BlockKind.Metcon, BlockFormat.ForTime, "Barbell_Squat"),
      ),
  )

internal fun draftGraph(): AppGraph =
  createGraphFactory<AppGraph.Factory>()
    .create(ApplicationProvider.getApplicationContext<Application>())

/** A workout in progress as an older version of the app stored it. */
internal fun draftRecord(id: String, createdMs: Long): WorkoutRecord =
  WorkoutRecord(
    id = id,
    createdAt = Instant.fromEpochMilliseconds(createdMs),
    status = WorkoutStatus.InProgress,
    checkin = null,
    plan = draftPlan,
    promptVersion = 1,
    edits = emptyList(),
    setLogs = emptyList(),
    metconResults = emptyList(),
    feedback = null,
    completedAt = null,
    startedAt = Instant.fromEpochMilliseconds(createdMs),
  )

/**
 * One opening of the connected summary, as one navigation entry: [leave] ends it as Back does. The
 * storage is the real one of [graph]; only the provider, the journal and the speech are synthetic.
 */
internal class DraftSummary(
  graph: AppGraph,
  workoutId: String,
  vararg answers: DebriefExtraction,
  savedState: SavedStateHandle = SavedStateHandle(),
) {
  private val script = DraftScript(answers.toList())
  private val entry = ViewModelStore()
  private val viewModel =
    SummaryViewModel(
      workoutId = workoutId,
      workouts = graph.workouts,
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = graph.applicationScope,
      dictation = DraftDictation,
      speechModels = DraftSpeechModels,
      debriefRunnerFactory = script,
    )

  init {
    entry.put("summary", viewModel)
    assertTrue(draftEventually { ready() != null }, "setup: the summary did not open")
  }

  /** While set, a request stays in flight until the gate is completed. */
  var gate: CompletableDeferred<Unit>?
    get() = script.gate
    set(value) {
      script.gate = value
    }

  val cancelledRequests: Int
    get() = script.cancelled

  val phase: DebriefUiState?
    get() = ready()?.summary?.debrief

  val form: DraftForm
    get() {
      val summary = checkNotNull(ready()) { "setup: the summary is not ready" }.summary
      return DraftForm(summary.effort, summary.howItWent, summary.blocks.map { it.rating })
    }

  fun send(event: Event) = viewModel.onEvent(event)

  fun fill(note: String = DRAFT_NOTE) {
    send(Event.EffortChanged(7))
    send(Event.BlockRatingChanged(0, BlockRating.Hard))
    send(Event.HowItWentChanged(note))
  }

  /** Back removes the navigation entry, and the entry clears its ViewModel. */
  fun leave() = entry.clear()

  private fun ready() = viewModel.state.value as? SummaryVmUiState.Ready
}

/** Request number n gets answer number n; a missing one is an offline failure. */
private class DraftScript(private val answers: List<DebriefExtraction>) : DebriefRunnerFactory {
  @Volatile var gate: CompletableDeferred<Unit>? = null

  @Volatile
  var cancelled = 0
    private set

  private var sent = 0

  override fun create(
    plan: WorkoutPlan,
    metconDrafts: List<MetconResult>,
    runElapsedSec: Int?,
    language: TextLanguage,
    exerciseNames: Map<String, String>,
  ): DebriefRunner = DebriefRunner {
    val answer = answers.getOrNull(sent) ?: draftOffline
    sent++
    var arrived = false
    try {
      gate?.await()
      arrived = true
    } finally {
      if (!arrived) cancelled++
    }
    answer
  }
}

private object DraftDictation : Dictation {
  override val state: StateFlow<DictationState> = MutableStateFlow(DictationState.Idle)

  override fun start() = Unit

  override fun stop() = Unit

  override fun cancel() = Unit

  override fun reset() = Unit
}

private object DraftSpeechModels : SpeechModelManager {
  override val state: StateFlow<SpeechModelState> =
    MutableStateFlow(SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes))

  override suspend fun download() = Unit

  override suspend fun delete() = Unit
}

/** Its poll waits for the next message, for example an answer of Room, and not longer. */
private fun draftMainLooper(): ShadowPausedLooper = Shadow.extract(Looper.getMainLooper())

/** Runs the main looper until [condition] holds; Room answers on threads of its own. */
internal fun draftEventually(condition: () -> Boolean): Boolean {
  val deadline = System.currentTimeMillis() + DRAFT_WAIT_MS
  while (System.currentTimeMillis() < deadline) {
    draftMainLooper().idle()
    if (condition()) return true
    draftMainLooper().poll(DRAFT_POLL_MS)
  }
  return false
}

/** Gives a late write the time to arrive. */
internal fun draftSettle() {
  val deadline = System.currentTimeMillis() + DRAFT_SETTLE_MS
  while (System.currentTimeMillis() < deadline) {
    draftMainLooper().idle()
    draftMainLooper().poll(DRAFT_POLL_MS)
  }
}

/** Names of all tables with [text] in any column, read from the database file itself. */
internal fun draftTablesWith(text: String): Set<String> {
  val file = ApplicationProvider.getApplicationContext<Application>().getDatabasePath(DRAFT_DB)
  return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
    val tables =
      db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
      }
    tables
      .filter { table ->
        db.rawQuery("SELECT * FROM `$table`", null).use { it.hasText(text) }
      }
      .toSet()
  }
}

private fun Cursor.hasText(text: String): Boolean {
  while (moveToNext()) {
    val found =
      (0 until columnCount).any { column ->
        getType(column) == Cursor.FIELD_TYPE_STRING && getString(column).contains(text)
      }
    if (found) return true
  }
  return false
}
