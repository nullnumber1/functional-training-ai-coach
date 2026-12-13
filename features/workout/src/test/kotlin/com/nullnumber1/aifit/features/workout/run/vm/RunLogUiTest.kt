package com.nullnumber1.aifit.features.workout.run.vm

import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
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
import com.nullnumber1.aifit.features.workout.run.ui.RUN_PLAN_SET_TAG
import kotlin.test.AfterTest
import kotlin.test.assertEquals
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

/** The connected run screen shows the plan only: no log row, no editor and no fact writes (F8). */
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
  fun `a run plan has no log row fact column or done column`() {
    renderRun(runRecord())

    compose.onAllNodesWithTag(RUN_LOG_ROW_TAG).assertCountEquals(0)
    compose.onAllNodesWithText(app.getString(R.string.log_column_fact)).assertCountEquals(0)
    compose.onAllNodesWithText(app.getString(R.string.log_column_done)).assertCountEquals(0)
    compose.onAllNodesWithText("Outdoor run")[0].assertIsDisplayed()
  }

  @Test
  fun `tapping a planned set writes no fact and opens no editor`() {
    val workouts = renderPlan()

    compose.onAllNodesWithTag("$RUN_PLAN_SET_TAG:0:0")[0].performClick()
    compose.waitForIdle()

    assertEquals(emptyList(), workouts.setWrites)
    compose.onAllNodesWithText(app.getString(R.string.log_log_set)).assertCountEquals(0)
    compose.onAllNodesWithTag(RUN_LOG_ROW_TAG).assertCountEquals(0)
  }

  private fun renderRun(record: WorkoutRecord): FakeRunWorkouts {
    val workouts = FakeRunWorkouts(record)
    render(workouts, runCatalog())
    return workouts
  }

  private fun renderPlan(): FakeRunWorkouts {
    val workouts =
      FakeRunWorkouts(
        RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP)),
      )
    render(workouts, PreviewVmFixtures.catalog)
    return workouts
  }

  private fun render(workouts: FakeRunWorkouts, catalog: CatalogRepository) {
    val vm =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        workouts,
        catalog,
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
  }

  private fun runRecord(): WorkoutRecord {
    val run =
      Item(
        exerciseId = "outdoor-run",
        newExercise = null,
        sets = null,
        reps = null,
        timeSec = 720,
        distanceM = 2_100,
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
