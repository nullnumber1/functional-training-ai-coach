package com.nullnumber1.aifit.features.workout.preview.vm

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The dictation snackbar must leave the Start workout button visible, separated and clickable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PreviewSnackbarClearanceTest {
  @get:Rule val compose = createComposeRule()

  private var hostView: View? = null
  private val appScope = CoroutineScope(Dispatchers.Main.immediate + Job())

  @After fun tearDown() = appScope.cancel()

  @Test fun snackbarAboveStartEnFont1() = checkClearance(longRationale = false)

  @Test
  fun snackbarAdjacentWithSystemInsetsEnFont1() {
    render(longRationale = false, withInsets = true)
    val start = compose.onNodeWithText(label(R.string.preview_start_workout))
    val startBounds = start.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.preview_no_microphone)).getBoundsInRoot()
    assertGap(startBounds, snackbar)
    start.assertHasClickAction().performClick()
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveStartEnFont2() = checkClearance(longRationale = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveStartRuFont1() = checkClearance(longRationale = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveStartRuFont2() = checkClearance(longRationale = false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("workout_preview_snackbar_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("workout_preview_snackbar_ru_font_2")

  private fun checkClearance(longRationale: Boolean) {
    val vm = render(longRationale)
    val start = compose.onNodeWithText(label(R.string.preview_start_workout))
    val startBounds = start.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.preview_no_microphone)).getBoundsInRoot()
    assertGap(startBounds, snackbar)
    start.assertHasClickAction().performClick()
  }

  private fun render(
    longRationale: Boolean,
    withInsets: Boolean = false,
  ): WorkoutPreviewViewModel {
    val workouts: WorkoutRepository =
      if (longRationale) {
        val record =
          PreviewVmFixtures.record.copy(
            plan =
              PreviewVmFixtures.record.plan.copy(
                title = "Силовая тренировка на все группы мышц",
                rationale = LONG_RUSSIAN_RATIONALE,
              ),
          )
        object : WorkoutRepository by PreviewVmFixtures.workouts {
          override fun observe(id: String): Flow<WorkoutRecord?> =
            flowOf(record.takeIf { it.id == id })
        }
      } else {
        PreviewVmFixtures.workouts
      }
    val vm =
      WorkoutPreviewViewModel(
        workoutId = PreviewVmFixtures.record.id,
        workouts = workouts,
        catalog = PreviewVmFixtures.catalog,
        reworker = PreviewVmFixtures.reworker,
        confirmer = PreviewVmFixtures.confirmer,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
      )
    compose.setContent {
      hostView = LocalView.current
      AppTheme { Surface { WorkoutPreviewRoute(vm, {}, {}) } }
    }
    compose.waitForIdle()
    if (withInsets) dispatchSystemInsets()
    compose.runOnIdle {
      vm.onSheetEvent(PreviewSheetEvent.Dictation.PermissionDenied)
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
    render(longRationale = true)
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
    assertTrue("snackbar covers the Start workout button: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
  }

  private companion object {
    const val LONG_RUSSIAN_RATIONALE =
      "Силовая тренировка построена вокруг приседаний и тяги: сначала суставная разминка, " +
        "затем основные движения с весом и в завершение интервальная работа на велотренажёре."
  }
}
