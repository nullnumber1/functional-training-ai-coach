package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.component.island.IslandRowAnchorKey
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheetEvent
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** "Add exercise" of a block has the same anchor as other island rows (#696). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewAddRowTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings())
  private val record = MutableStateFlow(PreviewVmFixtures.record)
  private val workouts =
    object : WorkoutRepository by PreviewVmFixtures.workouts {
      override fun observe(id: String): Flow<WorkoutRecord?> = record.map {
        it.takeIf { current -> current.id == id }
      }
    }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun enFont1Light() = capture(ThemeMode.Light, "workout_preview_add_exercise_en_font_1_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun enFont1Dark() = capture(ThemeMode.Dark, "workout_preview_add_exercise_en_font_1_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun enFont2Light() = capture(ThemeMode.Light, "workout_preview_add_exercise_en_font_2_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun enFont2Dark() = capture(ThemeMode.Dark, "workout_preview_add_exercise_en_font_2_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun ruFont1Light() = capture(ThemeMode.Light, "workout_preview_add_exercise_ru_font_1_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun ruFont1Dark() = capture(ThemeMode.Dark, "workout_preview_add_exercise_ru_font_1_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun ruFont2Light() = capture(ThemeMode.Light, "workout_preview_add_exercise_ru_font_2_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun ruFont2Dark() = capture(ThemeMode.Dark, "workout_preview_add_exercise_ru_font_2_dark")

  @Test
  fun `the row has a shaped plus and starts at the edge of the exercise names`() {
    open()

    compose.onNodeWithText("Cat cow").performScrollTo()
    val name = compose.onNodeWithText("Cat cow", useUnmergedTree = true).bounds()
    addRow().performScrollTo().assertHasClickAction()
    val icon = anchor().assertIsDisplayed().bounds()

    assertEquals(name.left, icon.left, 1f)
  }

  @Test
  fun `back from the picker leaves the row and its icon in place`() {
    val vm = open()
    addRow().performScrollTo()
    val row = addRow().bounds()
    val icon = anchor().bounds()

    addRow().performClick()
    compose.waitForIdle()
    assertIs<PreviewSheet.ExercisePicker>(vm.sheet.value)
    vm.onSheetEvent(PreviewSheetEvent.Dismiss)
    compose.waitForIdle()

    assertEquals(row, addRow().bounds())
    assertEquals(icon, anchor().bounds())
  }

  @Test
  fun `two taps open one picker`() {
    val vm = open()

    addRow().performScrollTo()
    compose.mainClock.autoAdvance = false
    addRow().performClick()
    addRow().performClick()
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertIs<PreviewSheet.ExercisePicker>(vm.sheet.value)
    vm.onSheetEvent(PreviewSheetEvent.Dismiss)
    compose.waitForIdle()
    assertNull(vm.sheet.value)
  }

  @Test
  fun `a block locked while the preview is open refuses the tap`() {
    val vm = open()
    addRow().performScrollTo().assertHasClickAction()

    record.value = record.value.copy(completedBlocks = setOf(0))
    compose.waitForIdle()

    addRow().performScrollTo().assertHasNoClickAction().performClick()
    compose.waitForIdle()
    assertNull(vm.sheet.value)
    anchor().assertIsDisplayed()
  }

  private fun capture(mode: ThemeMode, name: String) {
    open(mode)
    addRow().performScrollTo()
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun open(mode: ThemeMode = ThemeMode.Light): WorkoutPreviewViewModel {
    theme.value = ThemeSettings(mode = mode)
    val vm = PreviewVmFixtures.viewModel(workouts = workouts)
    compose.setContent {
      AppTheme(theme.value) { Surface { WorkoutPreviewRoute(vm, onBack = {}, onOpenRun = {}) } }
    }
    compose.waitForIdle()
    return vm
  }

  private val description: String
    get() =
      ApplicationProvider.getApplicationContext<Context>()
        .getString(R.string.preview_add_exercise_description, 1)

  private fun addRow(): SemanticsNodeInteraction = compose.onNodeWithContentDescription(description)

  private fun anchor(): SemanticsNodeInteraction =
    compose.onNode(
      SemanticsMatcher.keyIsDefined(IslandRowAnchorKey) and
        hasAnyAncestor(hasContentDescription(description)),
      useUnmergedTree = true,
    )

  private fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot
}
