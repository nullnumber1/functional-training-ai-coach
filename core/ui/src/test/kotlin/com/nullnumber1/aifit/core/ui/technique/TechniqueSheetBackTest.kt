package com.nullnumber1.aifit.core.ui.technique

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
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
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Back after the technique body was scrolled must close the sheet, not collapse it to the partial
 * stop: one press, one dismiss. Both the key path and the predictive gesture path are covered.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueSheetBackTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `one back closes the sheet after the body expanded it`() {
    val sheet = startSheet()
    expand(sheet.state)

    pressBack()
    compose.waitForIdle()

    assertClosedOnce(sheet)
  }

  @Test
  fun `one back closes a sheet that is still partial`() {
    val sheet = startSheet()
    assertEquals(SheetValue.PartiallyExpanded, sheet.state.currentValue)

    pressBack()
    compose.waitForIdle()

    assertClosedOnce(sheet)
  }

  @Test
  fun `a completed back gesture closes the sheet`() {
    val sheet = startSheet()
    expand(sheet.state)

    val dispatcher = backDispatcher()
    dispatcher.dispatchOnBackStarted(backEvent(0f))
    dispatcher.dispatchOnBackProgressed(backEvent(0.5f))
    dispatcher.onBackPressed()
    compose.waitForIdle()

    assertClosedOnce(sheet)
  }

  @Test
  fun `a cancelled back gesture leaves the sheet in place`() {
    val sheet = startSheet()
    expand(sheet.state)

    val dispatcher = backDispatcher()
    dispatcher.dispatchOnBackStarted(backEvent(0f))
    dispatcher.dispatchOnBackProgressed(backEvent(0.5f))
    dispatcher.dispatchOnBackCancelled()
    compose.waitForIdle()

    assertEquals(SheetValue.Expanded, sheet.state.currentValue)
    assertEquals(0, sheet.dismissals())
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertExists()
  }

  @Test
  fun `a second back during the hide animation does not start a second hide`() {
    var hideRequests by mutableIntStateOf(0)
    val sheet = startSheet(onHidden = { hideRequests++ })
    expand(sheet.state)

    // Freeze the clock so the second press lands while the first hide is still running.
    compose.mainClock.autoAdvance = false
    pressBack()
    // Let the collector run and start the hide, but not finish it.
    var frames = 0
    while (sheet.state.targetValue != SheetValue.Hidden && frames < MAX_HIDE_FRAMES) {
      compose.mainClock.advanceTimeByFrame()
      frames++
    }
    assertEquals(SheetValue.Hidden, sheet.state.targetValue)
    val requestsAfterFirstBack = hideRequests

    pressBack()
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertEquals(requestsAfterFirstBack, hideRequests)
    assertEquals(1, sheet.dismissals())
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertDoesNotExist()
  }

  private fun startSheet(onHidden: () -> Unit = {}): SheetRun {
    val sheetState = sheetState(onHidden)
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
    return SheetRun(sheetState, dismissals = { dismissals }, isOpen = { open })
  }

  private fun expand(state: SheetState) {
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()
    // The precondition: on main the sheet is Expanded here and Back only collapses it.
    assertEquals(SheetValue.Expanded, state.currentValue)
  }

  private fun assertClosedOnce(sheet: SheetRun) {
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertDoesNotExist()
    assertFalse(sheet.isOpen())
    assertEquals(1, sheet.dismissals())
  }

  private fun sheetState(onHidden: () -> Unit = {}): SheetState =
    SheetState(
      enabledValues = setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded),
      positionalThreshold = { with(compose.density) { 56.dp.toPx() } },
      velocityThreshold = { with(compose.density) { 125.dp.toPx() } },
      initialValue = SheetValue.Hidden,
      confirmValueChange = { value ->
        if (value == SheetValue.Hidden) onHidden()
        true
      },
    )

  /** The sheet's own dialog window owns its back dispatcher. */
  private fun backDispatcher(): OnBackPressedDispatcher {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "the sheet dialog is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "the sheet dialog has no back dispatcher"
      }
    return owner.onBackPressedDispatcher
  }

  private fun pressBack() {
    backDispatcher().onBackPressed()
  }

  private fun backEvent(progress: Float): BackEventCompat =
    BackEventCompat(
      touchX = 0f,
      touchY = 0f,
      progress = progress,
      swipeEdge = BackEventCompat.EDGE_LEFT,
    )

  private class SheetRun(
    val state: SheetState,
    val dismissals: () -> Int,
    val isOpen: () -> Boolean,
  )

  private companion object {
    const val MAX_HIDE_FRAMES = 30

    // Taller than half the screen, so the partial stop is a real anchor above Expanded.
    val STEPS = List(10) { index -> "Step ${index + 1}: brace your core and control the descent." }
  }
}
