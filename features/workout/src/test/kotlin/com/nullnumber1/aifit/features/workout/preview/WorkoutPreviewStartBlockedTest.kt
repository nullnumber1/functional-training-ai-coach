package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A generated plan is shown during another workout, but it cannot be started (F7, #699). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewStartBlockedTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings())
  private val other =
    PreviewVmFixtures.record.copy(id = "other-workout", status = WorkoutStatus.InProgress)
  private val next = MutableStateFlow<WorkoutRecord?>(other)
  private val workouts =
    object : WorkoutRepository by PreviewVmFixtures.workouts {
      override fun observeNext(): Flow<WorkoutRecord?> = next
    }
  private var opened = 0

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun enFont1Light() = capture(ThemeMode.Light, "workout_preview_start_blocked_en_font_1_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun enFont1Dark() = capture(ThemeMode.Dark, "workout_preview_start_blocked_en_font_1_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun ruFont1Light() = capture(ThemeMode.Light, "workout_preview_start_blocked_ru_font_1_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun ruFont2Light() = capture(ThemeMode.Light, "workout_preview_start_blocked_ru_font_2_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun ruFont2Dark() = capture(ThemeMode.Dark, "workout_preview_start_blocked_ru_font_2_dark")

  @Test
  fun `start is disabled with a reason and opens after the other workout ends`() {
    open()
    val notice = compose.onNodeWithText(label(CoreUiR.string.workout_in_progress_first))
    val start = compose.onNodeWithText(label(R.string.preview_start_workout))

    notice.assertIsDisplayed()
    start.assertIsNotEnabled().performClick()
    compose.waitForIdle()
    assertEquals(0, opened)

    next.value = null
    compose.waitForIdle()
    notice.assertDoesNotExist()
    start.assertIsEnabled().performClick()
    compose.waitForIdle()
    assertEquals(1, opened)
  }

  @Test
  fun `a start that reaches the view model during another workout opens nothing`() {
    val vm = open()

    vm.start()
    compose.waitForIdle()

    assertEquals(0, opened)
  }

  @Test
  fun `two quick starts open the run once`() {
    next.value = null
    val vm = open()

    compose.runOnUiThread {
      vm.start()
      vm.start()
    }
    compose.waitForIdle()

    assertEquals(1, opened)
  }

  @Test
  fun `a workout that waits for its start does not block another one`() {
    next.value = other.copy(status = WorkoutStatus.Generated)
    open()

    compose.onNodeWithText(label(R.string.preview_start_workout)).assertIsEnabled()
    compose.onNodeWithText(label(CoreUiR.string.workout_in_progress_first)).assertDoesNotExist()
  }

  private fun capture(mode: ThemeMode, name: String) {
    open(mode)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun open(mode: ThemeMode = ThemeMode.Light): WorkoutPreviewViewModel {
    theme.value = ThemeSettings(mode = mode)
    val vm = PreviewVmFixtures.viewModel(workouts = workouts)
    compose.setContent {
      AppTheme(theme.value) {
        Surface { WorkoutPreviewRoute(vm, onBack = {}, onOpenRun = { opened++ }) }
      }
    }
    compose.waitForIdle()
    return vm
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}
