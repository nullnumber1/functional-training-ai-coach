package com.nullnumber1.aifit.features.catalog.list

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Another sheet on the shared wrapper: Back after its body was scrolled must close it in one press.
 * A short screen keeps the partial and expanded stops apart for the filter body.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h640dp-xxhdpi")
class FilterSheetBackTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `one back closes the filter sheet after it was expanded`() {
    val sheetState = sheetState()
    var open by mutableStateOf(true)
    var dismissals by mutableIntStateOf(0)
    val sample = sampleCatalogContent()
    compose.setContent {
      AppTheme {
        if (open) {
          FilterSheet(
            filter = CatalogFilter(),
            patternCounts = sample.patternCounts,
            equipmentCounts = sample.equipmentCounts,
            onTogglePattern = {},
            onToggleEquipment = {},
            onClear = {},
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

    compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
    compose.waitForIdle()
    // The precondition: on main the sheet is Expanded here and Back only collapses it.
    assertEquals(SheetValue.Expanded, sheetState.currentValue)

    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "the sheet dialog is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "the sheet dialog has no back dispatcher"
      }
    owner.onBackPressedDispatcher.onBackPressed()
    compose.waitForIdle()

    compose.onNode(hasScrollAction()).assertDoesNotExist()
    assertEquals(1, dismissals)
  }

  private fun sheetState(): SheetState =
    SheetState(
      enabledValues = setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded),
      positionalThreshold = { with(compose.density) { 56.dp.toPx() } },
      velocityThreshold = { with(compose.density) { 125.dp.toPx() } },
      initialValue = SheetValue.Hidden,
    )
}
