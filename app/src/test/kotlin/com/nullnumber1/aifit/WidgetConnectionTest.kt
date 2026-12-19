package com.nullnumber1.aifit

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.PaletteSetting
import com.nullnumber1.aifit.core.data.settings.ThemeModeSetting
import com.nullnumber1.aifit.core.data.workout.WorkoutQueries
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.widget.NextWorkoutWidgetReceiver
import com.nullnumber1.aifit.widget.R as WidgetR
import com.nullnumber1.aifit.widget.WidgetDataSourceOwner
import com.nullnumber1.aifit.widget.WidgetState
import com.nullnumber1.aifit.widget.WidgetTheme
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WidgetConnectionTest {
  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  @Test
  fun `manifest registers widget receiver date receiver and singleTop main activity`() {
    val pm = app.packageManager

    val widgetComponent = ComponentName(app, NextWorkoutWidgetReceiver::class.java)
    val widgetInfo = pm.getReceiverInfo(widgetComponent, PackageManager.GET_META_DATA)
    assertTrue(widgetInfo.exported, "NextWorkoutWidgetReceiver must be exported")
    assertEquals(
      WidgetR.xml.next_workout_widget_info,
      widgetInfo.metaData?.getInt(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER),
    )
    val widgetResolved =
      pm.queryBroadcastReceivers(
        Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(app.packageName),
        0,
      )
    assertTrue(
      widgetResolved.any { it.activityInfo.name == NextWorkoutWidgetReceiver::class.java.name },
      "APPWIDGET_UPDATE must resolve NextWorkoutWidgetReceiver",
    )

    val dateComponent = ComponentName(app, WidgetDateChangeReceiver::class.java)
    val dateInfo = pm.getReceiverInfo(dateComponent, 0)
    assertFalse(dateInfo.exported, "WidgetDateChangeReceiver should stay non-exported")
    for (action in WidgetDateChangeReceiver.HANDLED_ACTIONS) {
      val resolved = pm.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
      assertTrue(
        resolved.any { it.activityInfo.name == WidgetDateChangeReceiver::class.java.name },
        "$action must resolve WidgetDateChangeReceiver",
      )
    }

    val mainInfo = pm.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
    assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, mainInfo.launchMode)
    val launchIntent = pm.getLaunchIntentForPackage(app.packageName)
    assertNotNull(launchIntent)
    assertEquals(ComponentName(app, MainActivity::class.java), launchIntent.component)
  }

  @Test
  fun `AifitApp implements WidgetDataSourceOwner`() {
    val owner: WidgetDataSourceOwner = app
    assertNotNull(owner.widgetDataSource)
  }

  @Test
  fun `widget data source maps next and recent workouts with the active zone`() = runTest {
    val workouts = FakeWorkoutQueries()
    var activeZone = ZoneId.of("UTC")
    val clock = FixedClock(Instant.parse("2026-12-07T00:30:00Z"))
    val source =
      createWidgetDataSource(
        workouts = workouts,
        clock = clock,
        zone = { activeZone },
        appearance = { AppearanceSettings() },
        systemDark = { false },
      )

    assertEquals(WidgetState.NoNext(null), source.load().state)

    val completed =
      sampleWorkout(
        id = "done-1",
        status = WorkoutStatus.Completed,
        completedAt = "2026-12-06T23:30:00Z",
      )
    workouts.records.value = listOf(completed)
    assertEquals(WidgetState.NoNext(1), source.load().state)

    // In UTC+3 (Europe/Moscow), 2026-12-06T23:30Z is already 2026-12-07.
    activeZone = ZoneId.of("Europe/Moscow")
    assertEquals(WidgetState.NoNext(0), source.load().state)

    val generated =
      sampleWorkout(
        id = "gen-1",
        title = "Upper strength",
        status = WorkoutStatus.Generated,
        kinds = listOf(BlockKind.Warmup, BlockKind.Strength),
      )
    workouts.records.value = listOf(generated, completed)
    assertEquals(
      WidgetState.Next(
        workoutId = "gen-1",
        title = "Upper strength",
        blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength),
        inProgress = false,
        estimatedMinutes = 35,
        exerciseCount = 0,
      ),
      source.load().state,
    )

    val running = generated.copy(status = WorkoutStatus.InProgress)
    workouts.records.value = listOf(running, completed)
    assertEquals(
      WidgetState.Next(
        workoutId = "gen-1",
        title = "Upper strength",
        blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength),
        inProgress = true,
        estimatedMinutes = 35,
        exerciseCount = 0,
      ),
      source.load().state,
    )
  }

  @Test
  fun `widget data source carries the app palette and the resolved dark mode`() = runTest {
    val workouts = FakeWorkoutQueries()
    val clock = FixedClock(Instant.parse("2026-12-07T00:30:00Z"))
    var appearance =
      AppearanceSettings(
        mode = ThemeModeSetting.Dark,
        pureBlack = true,
        palette = PaletteSetting.Ember,
      )
    var systemDark = false
    val source =
      createWidgetDataSource(
        workouts = workouts,
        clock = clock,
        zone = { ZoneId.of("UTC") },
        appearance = { appearance },
        systemDark = { systemDark },
      )

    assertEquals(
      WidgetTheme(AppPalette.Ember, dark = true, pureBlack = true),
      source.load().theme,
    )

    appearance = AppearanceSettings()
    systemDark = true
    assertEquals(WidgetTheme(AppPalette.Classic, dark = true), source.load().theme)
  }

  @Test
  fun `appearance changes trigger widget updates once per distinct value`() = runTest {
    val appearance = MutableStateFlow(AppearanceSettings())
    var updates = 0
    val job =
      observeAppearanceForWidget(
        appearance = appearance,
        scope = this,
        updater = { updates++ },
      )

    advanceUntilIdle()
    assertEquals(1, updates)

    appearance.value = AppearanceSettings(palette = PaletteSetting.Ember)
    advanceUntilIdle()
    assertEquals(2, updates)

    appearance.value = AppearanceSettings(palette = PaletteSetting.Ember)
    advanceUntilIdle()
    assertEquals(2, updates)

    job.cancel()
  }

  @Test
  fun `workout changes trigger widget updates with distinctUntilChanged and fault isolation`() =
    runTest {
      val workouts = FakeWorkoutQueries()
      var updates = 0
      var failNext = false
      val job =
        observeWorkoutsForWidget(
          workouts = workouts,
          scope = this,
          updater = {
            if (failNext) {
              failNext = false
              error("transient widget failure")
            }
            updates++
          },
        )

      advanceUntilIdle()
      assertEquals(1, updates)

      val first = sampleWorkout(id = "w-1", status = WorkoutStatus.Generated)
      workouts.records.value = listOf(first)
      advanceUntilIdle()
      assertEquals(2, updates)

      // Equal snapshot must not trigger a redundant update.
      workouts.records.value = listOf(first.copy())
      advanceUntilIdle()
      assertEquals(2, updates)

      // Failure on one update must not cancel observation of subsequent changes.
      failNext = true
      workouts.records.value = listOf(first.copy(status = WorkoutStatus.InProgress))
      advanceUntilIdle()
      assertEquals(2, updates)

      workouts.records.value = emptyList()
      advanceUntilIdle()
      assertEquals(3, updates)

      job.cancel()
    }

  @Test
  fun `date change receiver refreshes on supported actions and ignores others`() = runTest {
    var updates = 0
    val job =
      WidgetDateChangeReceiver.triggerRefresh(
        scope = this,
        updater = { updates++ },
        pendingResult = null,
      )
    advanceUntilIdle()
    job.join()
    assertEquals(1, updates)

    // Use a fresh, unattached AifitApp: onCreate() never runs for it, so there is no legacy seed
    // and no widget observer competing for the live override of ApplicationProvider's app. Counting
    // applicationContext access proves whether onReceive reached the refresh path at all, without
    // waiting on a coroutine launched in the application scope.
    val isolatedApp = AifitApp()
    isolatedApp.widgetUpdaterOverride = WidgetUpdater {}
    var appAccesses = 0
    val context =
      object : ContextWrapper(app) {
        override fun getApplicationContext(): Context {
          appAccesses++
          return isolatedApp
        }
      }
    WidgetDateChangeReceiver().onReceive(context, Intent(Intent.ACTION_BATTERY_LOW))
    assertEquals(0, appAccesses, "Unsupported action must not start a widget refresh")
    WidgetDateChangeReceiver().onReceive(context, Intent(Intent.ACTION_DATE_CHANGED))
    assertEquals(1, appAccesses, "Supported action must start a widget refresh")
  }
}

private class FixedClock(private val instant: Instant) : Clock {
  override fun now(): Instant = instant
}

internal class FakeWorkoutQueries(initial: List<WorkoutRecord> = emptyList()) : WorkoutQueries {
  val records = MutableStateFlow(initial)

  override fun observeAll(): Flow<List<WorkoutRecord>> = records

  override fun observe(id: String): Flow<WorkoutRecord?> = records.map { list ->
    list.firstOrNull { it.id == id }
  }

  override suspend fun get(id: String): WorkoutRecord? = records.value.firstOrNull { it.id == id }

  override fun observeNext(): Flow<WorkoutRecord?> = records.map { list ->
    list.firstOrNull { it.status == WorkoutStatus.InProgress }
      ?: list.firstOrNull { it.status == WorkoutStatus.Generated }
  }

  override suspend fun recent(limit: Int): List<WorkoutRecord> =
    records.value
      .filter { it.status == WorkoutStatus.Completed }
      .sortedByDescending { it.completedAt }
      .take(limit)

  override suspend fun completedCount(): Int =
    records.value.count { it.status == WorkoutStatus.Completed }

  override suspend fun all(): List<WorkoutRecord> = records.value
}

internal fun sampleWorkout(
  id: String = "workout-1",
  title: String = "Morning strength",
  status: WorkoutStatus = WorkoutStatus.Generated,
  completedAt: String? = null,
  kinds: List<BlockKind> = listOf(BlockKind.Strength),
): WorkoutRecord =
  WorkoutRecord(
    id = id,
    createdAt = Instant.parse("2026-12-01T08:00:00Z"),
    status = status,
    checkin = null,
    plan =
      WorkoutPlan(
        title = title,
        rationale = "Synthetic widget connection fixture",
        estimatedMinutes = 35,
        blocks =
          kinds.map { kind ->
            Block(
              kind = kind,
              format = BlockFormat.Sets,
              timer = TimerSpec(null, null, null, null, null, null),
              items = emptyList(),
              note = null,
            )
          },
      ),
    promptVersion = 1,
    edits = emptyList(),
    setLogs = emptyList(),
    metconResults = emptyList(),
    feedback =
      if (status == WorkoutStatus.Completed) {
        Feedback(effort = 6, howItWent = null, blockRatings = emptyMap())
      } else {
        null
      },
    completedAt = completedAt?.let(Instant::parse),
  )
