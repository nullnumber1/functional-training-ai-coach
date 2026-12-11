package com.nullnumber1.aifit.features.workout.run.vm

import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.log.RUN_LOG_ROW_TAG
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import kotlin.test.AfterTest
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** End-to-end entry of an actual run through the log table and its long-press sheet (F18). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunLogUiTest {

  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @AfterTest
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `tapping a run line logs the planned distance and time`() {
    val workouts = renderRun()

    compose.onAllNodesWithTag(RUN_LOG_ROW_TAG)[0].performClick()
    compose.waitForIdle()

    val log = workouts.setWrites.single()
    assertEquals(2_100.0, checkNotNull(log.distanceM), 0.0001)
    assertEquals(720, log.timeSec)
    assertTrue(log.done)
  }

  @Test
  fun `tapping a distance-only run opens the editor and saves the entered time`() {
    val workouts = renderRun(runRecord(timeSec = null))

    compose.onAllNodesWithTag(RUN_LOG_ROW_TAG)[0].performClick()
    compose.waitForIdle()

    compose.onNodeWithText(app.getString(R.string.log_run_result)).assertIsDisplayed()
    compose.onNodeWithText(app.getString(R.string.log_time_clock)).performTextReplacement("11:30")
    compose.onNodeWithText(app.getString(R.string.log_save)).performClick()
    compose.waitForIdle()

    val log = workouts.setWrites.single()
    assertEquals(2_100.0, checkNotNull(log.distanceM), 0.0001)
    assertEquals(690, log.timeSec)
  }

  @Test
  fun `tapping a time-only locomotion run opens the editor`() {
    renderRun(runRecord(distanceM = null))

    compose.onAllNodesWithTag(RUN_LOG_ROW_TAG)[0].performClick()
    compose.waitForIdle()

    compose.onNodeWithText(app.getString(R.string.log_run_result)).assertIsDisplayed()
  }

  @Test
  fun `long pressing a run line accepts kilometres and a clock and shows the pace`() {
    val workouts = renderRun()

    compose
      .onAllNodesWithTag(RUN_LOG_ROW_TAG)[0]
      .performSemanticsAction(SemanticsActions.OnLongClick)
    compose.waitForIdle()

    compose.onNodeWithText(app.getString(R.string.log_distance_km)).performTextReplacement("2.1")
    compose.onNodeWithText(app.getString(R.string.log_time_clock)).performTextReplacement("11:30")
    compose.onNodeWithContentDescription("5 min 28 s per km", substring = true).assertIsDisplayed()
    compose.onNodeWithText(app.getString(R.string.log_save)).performClick()
    compose.waitForIdle()

    val log = workouts.setWrites.single()
    assertEquals(2_100.0, checkNotNull(log.distanceM), 0.0001)
    assertEquals(690, log.timeSec)
  }

  private fun renderRun(record: WorkoutRecord = runRecord()): FakeRunWorkouts {
    val workouts = FakeRunWorkouts(record)
    val vm =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        workouts,
        runCatalog(),
        FakeTimer(),
        SavedStateHandle(),
        app::getString,
        appScope = appScope,
      )
    compose.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides NoPermissionsOwner()) {
        AppTheme { Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) } }
      }
    }
    compose.waitForIdle()
    return workouts
  }

  private fun runRecord(distanceM: Int? = 2_100, timeSec: Int? = 720): WorkoutRecord {
    val run =
      Item(
        exerciseId = "outdoor-run",
        newExercise = null,
        sets = null,
        reps = null,
        timeSec = timeSec,
        distanceM = distanceM,
        calories = null,
        load = null,
        restSec = null,
        note = null,
      )
    return WorkoutRecord(
      id = RunVmFixtures.ID,
      createdAt = Instant.fromEpochMilliseconds(1_796_000_000_000L),
      status = WorkoutStatus.InProgress,
      checkin = null,
      plan =
        WorkoutPlan(
          title = "Synthetic run",
          rationale = "Synthetic rationale.",
          estimatedMinutes = 12,
          blocks =
            listOf(
              Block(
                BlockKind.Metcon,
                BlockFormat.Flow,
                TimerSpec(null, null, null, null, null, null),
                listOf(run),
                null,
              ),
            ),
        ),
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = null,
      completedAt = null,
      completedBlocks = emptySet(),
    )
  }

  private fun runCatalog(): CatalogRepository {
    val run =
      Exercise(ExerciseId("outdoor-run"), "Outdoor run", MovementPattern.Locomotion, emptyList())
    return object : CatalogRepository by PreviewVmFixtures.catalog {
      override fun observeAll(): Flow<List<Exercise>> = flowOf(listOf(run))

      override suspend fun all(): List<Exercise> = listOf(run)
    }
  }
}

/** No permission is asked in this test: the run never starts its timer. */
private class NoPermissionsOwner : ActivityResultRegistryOwner {
  override val activityResultRegistry: ActivityResultRegistry =
    object : ActivityResultRegistry() {
      override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
      ) = Unit
    }
}
