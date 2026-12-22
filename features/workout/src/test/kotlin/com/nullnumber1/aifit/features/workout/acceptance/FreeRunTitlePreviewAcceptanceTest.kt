package com.nullnumber1.aifit.features.workout.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.FakeDictation
import com.nullnumber1.aifit.features.workout.preview.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val STORED_RUN = "Run"
private const val RUSSIAN_RUN = "Бег"
private const val COACH_RUN = "Лёгкий кросс у реки"

private fun unfinishedRun(title: String): WorkoutRecord {
  val run = Item("outdoor_run", null, 1, null, null, null, null, null, null, null)
  val timer = TimerSpec(null, null, null, null, null, null)
  val block = Block(BlockKind.Metcon, BlockFormat.ForTime, timer, listOf(run), null)
  return PreviewVmFixtures.record.copy(
    status = WorkoutStatus.InProgress,
    plan = WorkoutPlan(title, "", 60, listOf(block)),
  )
}

/** Acceptance tests of #635 on the workout preview. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class FreeRunTitlePreviewAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @AfterTest
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `the preview shows the localized title of a free run`() {
    show(unfinishedRun(STORED_RUN))

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `the preview keeps the title of a run from the coach`() {
    show(unfinishedRun(COACH_RUN))

    assertTitle(COACH_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `the preview in English shows the same title as before`() {
    show(unfinishedRun(STORED_RUN))

    assertTitle(STORED_RUN, absent = RUSSIAN_RUN)
  }

  @Test
  fun `the preview opened again after Back has the localized title`() {
    var viewModel = previewOf(unfinishedRun(STORED_RUN))
    var open by mutableStateOf(true)
    compose.setContent {
      AppTheme {
        Surface {
          if (open) WorkoutPreviewRoute(viewModel, onBack = { open = false }, onOpenRun = {})
          else Text("Synthetic Today")
        }
      }
    }
    compose.waitForIdle()
    compose.runOnIdle { open = false }
    compose.waitForIdle()
    assertEquals(1, nodesWith("Synthetic Today"), "setup: the preview is left")

    compose.runOnIdle {
      viewModel = previewOf(unfinishedRun(STORED_RUN))
      open = true
    }

    assertTitle(RUSSIAN_RUN, absent = STORED_RUN)
  }

  @Test
  fun `the preview of a deleted run shows the missing state without a title`() {
    show(null)
    compose.waitForIdle()

    assertTrue(
      nodesWith(context.getString(R.string.preview_not_found_title)) > 0,
      "the missing state",
    )
    assertEquals(0, nodesWith(STORED_RUN))
    assertEquals(0, nodesWith(RUSSIAN_RUN))
  }

  private fun show(record: WorkoutRecord?) {
    val viewModel = previewOf(record)
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(viewModel, onBack = {}, onOpenRun = {}) } }
    }
  }

  private fun previewOf(record: WorkoutRecord?): WorkoutPreviewViewModel {
    val stored =
      object : WorkoutRepository by PreviewVmFixtures.workouts {
        override fun observe(id: String): Flow<WorkoutRecord?> =
          flowOf(record?.takeIf { it.id == id })

        override suspend fun get(id: String): WorkoutRecord? = record?.takeIf { it.id == id }
      }
    return WorkoutPreviewViewModel(
      workoutId = PreviewVmFixtures.record.id,
      workouts = stored,
      catalog = PreviewVmFixtures.catalog,
      reworker = PreviewVmFixtures.reworker,
      confirmer = PreviewVmFixtures.confirmer,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
    )
  }

  private fun assertTitle(title: String, absent: String) {
    compose.waitForIdle()
    assertTrue(nodesWith(title) > 0, "no title '$title'; '$absent': ${nodesWith(absent)}")
    assertEquals(0, nodesWith(absent), "views with the text '$absent'")
  }

  private fun nodesWith(text: String): Int =
    compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size
}
