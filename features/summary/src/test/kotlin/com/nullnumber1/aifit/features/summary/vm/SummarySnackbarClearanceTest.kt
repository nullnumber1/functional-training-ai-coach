package com.nullnumber1.aifit.features.summary.vm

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
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The save-failure snackbar must leave the Save button visible, separated and clickable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummarySnackbarClearanceTest {
  @get:Rule val compose = createComposeRule()

  private var hostView: View? = null
  private val appScope = CoroutineScope(Job())

  @After fun tearDown() = appScope.cancel()

  @Test fun snackbarAboveSaveEnFont1() = checkClearance()

  @Test
  fun snackbarAdjacentWithSystemInsetsEnFont1() {
    render(withInsets = true)
    val save = compose.onNodeWithText(label(R.string.summary_save))
    val saveBounds = save.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.summary_save_error)).getBoundsInRoot()
    assertGap(saveBounds, snackbar)
    save.assertHasClickAction().performClick()
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveSaveEnFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveSaveRuFont1() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveSaveRuFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("summary_snackbar_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("summary_snackbar_ru_font_2")

  private fun checkClearance() {
    render()
    val save = compose.onNodeWithText(label(R.string.summary_save))
    val saveBounds = save.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.summary_save_error)).getBoundsInRoot()
    assertGap(saveBounds, snackbar)
    save.assertHasClickAction().performClick()
  }

  private fun render(withInsets: Boolean = false) {
    val vm =
      SummaryViewModel(
        workoutId = SummaryPreviewFixtures.record.id,
        workouts = SummaryPreviewFixtures.failingWorkouts,
        journal = SummaryPreviewFixtures.journal,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = androidx.lifecycle.SavedStateHandle(),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
      )
    compose.setContent {
      hostView = LocalView.current
      AppTheme { Surface { SummaryRoute(vm, onDone = {}) } }
    }
    compose.waitForIdle()
    if (withInsets) dispatchSystemInsets()
    compose.runOnIdle {
      vm.onEvent(Event.EffortChanged(7))
      vm.onEvent(Event.Save)
    }
    compose.waitForIdle()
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
    val record =
      SummaryPreviewFixtures.record.copy(
        plan =
          SummaryPreviewFixtures.record.plan.copy(
            title = "Силовая тренировка на все группы мышц",
            rationale = RUSSIAN_RATIONALE,
          ),
      )
    val workouts =
      object : WorkoutRepository by SummaryPreviewFixtures.failingWorkouts {
        override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }
      }
    val vm =
      SummaryViewModel(
        workoutId = record.id,
        workouts = workouts,
        journal = SummaryPreviewFixtures.journal,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = androidx.lifecycle.SavedStateHandle(),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
      )
    compose.setContent {
      AppTheme { Surface { SummaryRoute(vm, onDone = {}) } }
    }
    compose.waitForIdle()
    compose.runOnIdle {
      vm.onEvent(Event.EffortChanged(7))
      vm.onEvent(Event.HowItWentChanged(LONG_RUSSIAN_FEEDBACK))
      vm.onEvent(Event.Save)
    }
    compose.waitForIdle()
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
    assertTrue("snackbar covers the Save button: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
  }

  private companion object {
    const val LONG_RUSSIAN_FEEDBACK =
      "Тренировка прошла тяжело: в последних подходах на приседаниях появилась сильная " +
        "одышка, поэтому вес снижен, а отдых между подходами увеличен."
    const val RUSSIAN_RATIONALE =
      "Силовая тренировка на приседания и тягу с длинным обоснованием: сначала суставная " +
        "разминка, затем основные подходы и интервальная работа в конце."
  }
}
