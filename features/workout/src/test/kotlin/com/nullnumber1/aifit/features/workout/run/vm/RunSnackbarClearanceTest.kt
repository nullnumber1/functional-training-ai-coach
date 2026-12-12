package com.nullnumber1.aifit.features.workout.run.vm

import android.app.Activity
import android.app.Application
import android.content.Context
import android.view.View
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TOOLBAR_TAG
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The dictation snackbar must stay above the run toolbar, which stays clickable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunSnackbarClearanceTest {
  @get:Rule val compose = createComposeRule()

  private var hostView: View? = null
  private val app: Application = ApplicationProvider.getApplicationContext()

  @Test fun snackbarAboveToolbarEnFont1() = checkClearance(longPlan = false)

  @Test
  fun snackbarAdjacentWithSystemInsetsEnFont1() {
    render(longPlan = false, withInsets = true)
    val toolbar = compose.onNodeWithTag(RUN_TOOLBAR_TAG).getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.preview_no_microphone)).getBoundsInRoot()
    assertGap(toolbar, snackbar)
    compose.onNodeWithText(label(R.string.run_next_block)).assertHasClickAction().performClick()
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveToolbarEnFont2() = checkClearance(longPlan = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveToolbarRuFont1() = checkClearance(longPlan = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveToolbarRuFont2() = checkClearance(longPlan = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("workout_run_snackbar_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("workout_run_snackbar_ru_font_2")

  private fun checkClearance(longPlan: Boolean) {
    render(longPlan)
    val toolbar = compose.onNodeWithTag(RUN_TOOLBAR_TAG).getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.preview_no_microphone)).getBoundsInRoot()
    assertGap(toolbar, snackbar)
    compose.onNodeWithText(label(R.string.run_next_block)).assertHasClickAction().performClick()
  }

  private fun render(longPlan: Boolean, withInsets: Boolean = false): WorkoutRunViewModel {
    val base =
      RunVmFixtures.record(
        completedBlocks = setOf(RunVmFixtures.WARMUP),
        setLogs = listOf(SetLog(RunVmFixtures.STRENGTH, 0, 0, 60.0, 5, null, true)),
      )
    val record =
      if (longPlan) {
        base.copy(
          plan =
            base.plan.copy(
              title = "Силовая тренировка на все группы мышц с длинным названием",
              rationale = LONG_RUSSIAN_RATIONALE,
            ),
        )
      } else {
        base
      }
    val vm =
      WorkoutRunViewModel(
        RunVmFixtures.ID,
        FakeRunWorkouts(record),
        PreviewVmFixtures.catalog,
        FakeTimer(),
        SavedStateHandle(),
        app::getString,
        appScope = noOpAppScope,
      )
    compose.setContent {
      hostView = LocalView.current
      AppTheme { Surface { WorkoutRunRoute(vm, onOpenSummary = {}, onBack = {}) } }
    }
    compose.waitForIdle()
    if (withInsets) dispatchSystemInsets()
    compose.runOnIdle {
      vm.onAdjustEvent(RunAdjustEvent.Dictation.PermissionDenied)
    }
    compose.waitForIdle()
    return vm
  }

  private fun dispatchSystemInsets() {
    compose.runOnIdle {
      val view = hostView!!
      WindowCompat.setDecorFitsSystemWindows((view.context as Activity).window, false)
      ViewCompat.dispatchApplyWindowInsets(
        view.rootView,
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 144))
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 600))
          .setVisible(WindowInsetsCompat.Type.ime(), true)
          .build(),
      )
    }
    compose.waitForIdle()
  }

  private fun capture(name: String) {
    render(longPlan = true)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun assertGap(
    action: androidx.compose.ui.unit.DpRect,
    snackbar: androidx.compose.ui.unit.DpRect,
  ) {
    val minGap = AppTheme.spacing.xs
    val clear = snackbar.bottom <= action.top || action.bottom <= snackbar.top
    assertTrue("snackbar covers the run toolbar: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
  }

  private companion object {
    const val LONG_RUSSIAN_RATIONALE =
      "После чекина с низкой энергией назначена силовая тренировка: приседания со штангой, " +
        "жим лёжа и тяга на параллельных брусьях, между подходами достаточно времени на отдых."
  }
}
