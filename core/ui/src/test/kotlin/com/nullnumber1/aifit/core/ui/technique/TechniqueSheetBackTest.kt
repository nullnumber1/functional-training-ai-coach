package com.nullnumber1.aifit.core.ui.technique

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Back after the technique body was scrolled must close the sheet, not collapse it to the partial
 * stop: one press, one dismiss.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueSheetBackTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `one back closes the sheet after the body expanded it`() {
    val sheetState = sheetState()
    var open by mutableStateOf(true)
    var dismissals by mutableIntStateOf(0)
    compose.setContent {
      AppTheme {
        if (open) {
          TechniqueSheet(
            name = "Back squat",
            images = emptyList(),
            instructions = STEPS,
            onDismiss = {
              dismissals++
              open = false
            },
            sheetState = sheetState,
          )
        }
      }
    }
    compose.waitForIdle()
    assertEquals(SheetValue.PartiallyExpanded, sheetState.currentValue)

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()
    // The precondition: on main the sheet is Expanded here and Back only collapses it.
    assertEquals(SheetValue.Expanded, sheetState.currentValue)

    pressBack()
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertDoesNotExist()
    assertEquals(1, dismissals)
  }

  @Test
  fun `one back closes a sheet that is still partial`() {
    val sheetState = sheetState()
    var open by mutableStateOf(true)
    var dismissals by mutableIntStateOf(0)
    compose.setContent {
      AppTheme {
        if (open) {
          TechniqueSheet(
            name = "Back squat",
            images = emptyList(),
            instructions = STEPS,
            onDismiss = {
              dismissals++
              open = false
            },
            sheetState = sheetState,
          )
        }
      }
    }
    compose.waitForIdle()
    assertEquals(SheetValue.PartiallyExpanded, sheetState.currentValue)

    pressBack()
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertDoesNotExist()
    assertEquals(1, dismissals)
  }

  @Test
  fun `a second back during the hide animation does not dismiss twice`() {
    val sheetState = sheetState()
    var open by mutableStateOf(true)
    var dismissals by mutableIntStateOf(0)
    compose.setContent {
      AppTheme {
        if (open) {
          TechniqueSheet(
            name = "Back squat",
            images = emptyList(),
            instructions = STEPS,
            onDismiss = {
              dismissals++
              open = false
            },
            sheetState = sheetState,
          )
        }
      }
    }
    compose.waitForIdle()
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()
    assertEquals(SheetValue.Expanded, sheetState.currentValue)

    // Freeze the clock so the second press lands while the hide animation is still running.
    compose.mainClock.autoAdvance = false
    pressBack()
    pressBack()
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertEquals(1, dismissals)
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertDoesNotExist()
  }

  private fun sheetState(): SheetState =
    SheetState(
      enabledValues = setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded),
      positionalThreshold = { with(compose.density) { 56.dp.toPx() } },
      velocityThreshold = { with(compose.density) { 125.dp.toPx() } },
      initialValue = SheetValue.Hidden,
    )

  /** Sends Back to the sheet's own dialog window, which owns its back dispatcher. */
  private fun pressBack() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "the sheet dialog is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "the sheet dialog has no back dispatcher"
      }
    owner.onBackPressedDispatcher.onBackPressed()
  }

  private companion object {
    // Taller than half the screen, so the partial stop is a real anchor above Expanded.
    val STEPS = List(10) { index -> "Step ${index + 1}: brace your core and control the descent." }
  }
}
