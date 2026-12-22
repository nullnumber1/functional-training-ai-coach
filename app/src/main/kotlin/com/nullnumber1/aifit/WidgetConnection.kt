package com.nullnumber1.aifit

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.LocaleList
import android.util.Log
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.workout.WorkoutQueries
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.navigation.Destination
import com.nullnumber1.aifit.widget.WidgetDataSource
import com.nullnumber1.aifit.widget.WidgetIntents
import com.nullnumber1.aifit.widget.WidgetSnapshot
import com.nullnumber1.aifit.widget.WidgetStateMapper
import com.nullnumber1.aifit.widget.updateAllNextWorkoutWidgets
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "WidgetConnection"

/** Pushes fresh state to every pinned next-workout widget instance. */
internal fun interface WidgetUpdater {
  suspend fun updateAll()
}

internal fun glanceWidgetUpdater(context: Context): WidgetUpdater = WidgetUpdater {
  updateAllNextWorkoutWidgets(context)
}

/**
 * Builds the [WidgetDataSource] owned by [AifitApp]. Resolves the current time zone on each load so
 * device time zone changes take effect immediately, and reads the stored appearance so the widget
 * follows the app's palette, dark mode and pure black option.
 */
internal fun createWidgetDataSource(
  workouts: WorkoutQueries,
  clock: Clock,
  zone: () -> ZoneId,
  appearance: suspend () -> AppearanceSettings,
): WidgetDataSource = WidgetDataSource {
  val currentZone = zone()
  val today = clock.now().toJavaInstant().atZone(currentZone).toLocalDate()
  WidgetSnapshot(
    state =
      WidgetStateMapper.map(
        next = workouts.observeNext().first(),
        lastCompleted = workouts.recent(1).firstOrNull(),
        today = today,
        zone = currentZone,
      ),
    theme = appearance().toWidgetTheme(),
  )
}

/**
 * Observes workout table changes in the application scope and triggers a widget refresh on each
 * distinct state.
 *
 * Refresh strategy:
 * - Any workout creation, edit, status transition or deletion emits through
 *   [WorkoutQueries.observeAll] with [distinctUntilChanged] and calls [WidgetUpdater.updateAll].
 * - Midnight and clock or time zone changes update "days since last workout" without modifying
 *   Room; [WidgetDateChangeReceiver] handles them. The midnight refresh comes from the alarm of
 *   [WidgetMidnightRefresh], because `ACTION_DATE_CHANGED` does not reach an app in the background.
 */
internal fun observeWorkoutsForWidget(
  workouts: WorkoutQueries,
  scope: CoroutineScope,
  updater: WidgetUpdater,
): Job = scope.launch {
  workouts.observeAll().distinctUntilChanged().collect { updater.updateIsolated() }
}

/**
 * Re-renders pinned widgets when the appearance changes, so a palette, dark mode or pure black
 * switch reaches the home screen without waiting for the next workout change.
 */
internal fun observeAppearanceForWidget(
  appearance: Flow<AppearanceSettings>,
  scope: CoroutineScope,
  updater: WidgetUpdater,
): Job = scope.launch {
  appearance.distinctUntilChanged().collect { updater.updateIsolated() }
}

/** The parts of the device configuration that change the text or the layout of the widget. */
internal data class WidgetConfiguration(val locales: LocaleList, val fontScale: Float)

internal fun Configuration.toWidgetConfiguration(): WidgetConfiguration =
  WidgetConfiguration(locales = locales, fontScale = fontScale)

/**
 * Re-renders pinned widgets when the app language or the font scale changes. The value at the start
 * is skipped: a new process already refreshes the widgets through the other observers, which also
 * covers a change made while the process was not running.
 *
 * The system may hold back a new configuration while the process is cached, and it reports the last
 * one when the process leaves that state. A language change wakes the process for
 * [WidgetDateChangeReceiver]; a font scale change does not, so it can wait for the next wake-up.
 *
 * [refreshed] gets every configuration after its refresh, also after a failed one.
 */
internal fun observeConfigurationForWidget(
  configuration: StateFlow<WidgetConfiguration>,
  scope: CoroutineScope,
  refreshed: MutableStateFlow<WidgetConfiguration> = MutableStateFlow(configuration.value),
  updater: WidgetUpdater,
): Job {
  val initial = configuration.value
  return scope.launch {
    configuration
      .dropWhile { it == initial }
      .collect {
        updater.updateIsolated()
        refreshed.value = it
      }
  }
}

/** Returns when the widgets are [refreshed] for the current [configuration]. */
internal suspend fun awaitWidgetRefresh(
  configuration: StateFlow<WidgetConfiguration>,
  refreshed: StateFlow<WidgetConfiguration>,
) {
  combine(configuration, refreshed) { current, done -> current == done }.first { it }
}

/** One failed update must not cancel observation of later changes. */
private suspend fun WidgetUpdater.updateIsolated() {
  runCatching { updateAll() }
    .onFailure { error ->
      if (error is CancellationException) throw error
      // Timber's lint check arrives transitively with the map SDK; this module has no Timber API.
      @Suppress("LogNotTimber") Log.w(TAG, "Widget update failed", error)
    }
}

/** Navigation target requested by a tap on the next-workout widget. */
sealed interface WidgetLaunch {
  data class OpenWorkout(val workoutId: String) : WidgetLaunch

  data object Generate : WidgetLaunch
}

/** Monotonically numbered [WidgetLaunch] so repeated taps with the same target still dispatch. */
data class WidgetLaunchEvent(val id: Long, val launch: WidgetLaunch)

/** Extracts a [WidgetLaunch] from an activity [Intent], or `null` for ordinary app launches. */
internal fun parseWidgetLaunch(intent: Intent?): WidgetLaunch? {
  val workoutId = intent?.getStringExtra(WidgetIntents.EXTRA_WORKOUT_ID)?.takeIf { it.isNotBlank() }
  return when {
    workoutId != null -> WidgetLaunch.OpenWorkout(workoutId)
    intent?.getBooleanExtra(WidgetIntents.EXTRA_GENERATE, false) == true -> WidgetLaunch.Generate
    else -> null
  }
}

/**
 * Maps a [WidgetLaunch] to its [Destination]. Unknown, completed or cancelled workouts resolve to
 * `null` so a stale widget tap leaves the user safely on Today instead of crashing.
 */
internal suspend fun resolveWidgetDestination(
  launch: WidgetLaunch,
  workouts: WorkoutQueries,
): Destination? =
  when (launch) {
    WidgetLaunch.Generate -> Destination.Checkin
    is WidgetLaunch.OpenWorkout -> {
      val record = workouts.get(launch.workoutId) ?: return null
      when (record.status) {
        WorkoutStatus.Generated -> Destination.WorkoutPreview(record.id)
        WorkoutStatus.InProgress -> Destination.WorkoutRun(record.id)
        WorkoutStatus.Completed,
        WorkoutStatus.Cancelled -> null
      }
    }
  }
