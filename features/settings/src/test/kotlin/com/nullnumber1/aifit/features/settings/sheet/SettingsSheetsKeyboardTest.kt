package com.nullnumber1.aifit.features.settings.sheet

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.EquipmentItemUi
import com.nullnumber1.aifit.features.settings.vm.PlaceDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Input sheets open expanded and keep their field and action reachable above the keyboard. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsSheetsKeyboardTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `place sheet opens expanded with the name field`() {
    lateinit var sheetState: SheetState
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        sheetState = rememberPlaceSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          PlaceSheetContent(draft, canDelete = true, onEvent = {})
        }
      }
    }
    settleSheet()

    assertEquals(SheetValue.Expanded, sheetState.currentValue)
    compose.onNodeWithTag(PlaceSheetTags.NAME).assertIsDisplayed()
  }

  @Test
  fun `place sheet keeps name field and save action above the keyboard`() {
    compose.mainClock.autoAdvance = false
    lateinit var sheetState: SheetState
    compose.setContent {
      AppTheme {
        sheetState = rememberPlaceSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          PlaceSheetContent(draft, canDelete = true, onEvent = {})
        }
      }
    }
    settleSheet()
    assertEquals(SheetValue.Expanded, sheetState.currentValue)

    val name = compose.onNodeWithTag(PlaceSheetTags.NAME)
    name.performScrollTo().assertIsDisplayed().performClick()
    name.assertIsFocused()
    compose
      .onNodeWithText(label(R.string.settings_sheet_save))
      .performScrollToWithFrames()
      .assertIsDisplayed()
    assertEquals(SheetValue.Expanded, sheetState.currentValue)
    name.assertIsFocused()
  }

  @Test
  fun `place sheet keeps location search and save above the keyboard`() {
    compose.mainClock.autoAdvance = false
    lateinit var hostView: View
    compose.setContent {
      hostView = LocalView.current
      AppTheme { PlaceSheetContent(draft, canDelete = true, onEvent = {}) }
    }
    settleSheet()
    compose.runOnIdle {
      WindowCompat.setDecorFitsSystemWindows((hostView.context as Activity).window, false)
      ViewCompat.dispatchApplyWindowInsets(
        hostView.rootView,
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 600))
          .setVisible(WindowInsetsCompat.Type.ime(), true)
          .build(),
      )
    }
    compose.waitForIdle()

    val search = compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH)
    search.performScrollTo().performClick()
    search.assertIsFocused()
    val keyboardTop =
      compose.onRoot().getBoundsInRoot().bottom - with(compose.density) { 600.toDp() }
    val searchBounds = search.getBoundsInRoot()
    val saveBounds = compose.onNodeWithText(label(R.string.settings_sheet_save)).getBoundsInRoot()
    assertTrue(
      "location field is covered by the keyboard: $searchBounds",
      searchBounds.bottom <= keyboardTop,
    )
    assertTrue("save is covered by the keyboard: $saveBounds", saveBounds.bottom <= keyboardTop)
  }

  @Test
  fun `place sheet keeps the inventory note above the keyboard`() {
    compose.mainClock.autoAdvance = false
    lateinit var hostView: View
    compose.setContent {
      hostView = LocalView.current
      AppTheme { PlaceSheetContent(draft, canDelete = true, onEvent = {}) }
    }
    settleSheet()
    compose.runOnIdle {
      WindowCompat.setDecorFitsSystemWindows((hostView.context as Activity).window, false)
      ViewCompat.dispatchApplyWindowInsets(
        hostView.rootView,
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 600))
          .setVisible(WindowInsetsCompat.Type.ime(), true)
          .build(),
      )
    }
    compose.waitForIdle()

    val note = compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE)
    note.performScrollToWithFrames().performClick()
    note.assertIsFocused()
    val keyboardTop =
      compose.onRoot().getBoundsInRoot().bottom - with(compose.density) { 600.toDp() }
    val noteBounds = note.getBoundsInRoot()
    assertTrue(
      "inventory note is covered by the keyboard: $noteBounds, top=$keyboardTop",
      noteBounds.bottom <= keyboardTop,
    )
  }

  @Test
  fun `picker sheet opens expanded with the search field`() {
    lateinit var sheetState: SheetState
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        sheetState = rememberEquipmentPickerSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          EquipmentPickerSheetContent(
            target = com.nullnumber1.aifit.features.settings.vm.PickerTarget.Carried,
            query = "",
            suggestions = suggestions,
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
          )
        }
      }
    }
    settleSheet()

    assertEquals(SheetValue.Expanded, sheetState.currentValue)
    compose.onNode(hasSetTextAction()).assertIsDisplayed()
  }

  @Test
  fun `picker sheet keeps search field and done action above the keyboard`() {
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        val sheetState = rememberEquipmentPickerSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          EquipmentPickerSheetContent(
            target = com.nullnumber1.aifit.features.settings.vm.PickerTarget.Carried,
            query = "",
            suggestions = suggestions,
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
          )
        }
      }
    }
    settleSheet()

    val search = compose.onNode(hasSetTextAction())
    search.performScrollTo().assertIsDisplayed().performClick()
    search.assertIsFocused()
    compose
      .onNodeWithText(label(R.string.settings_picker_done))
      .performScrollTo()
      .assertIsDisplayed()
    search.assertIsFocused()
  }

  private fun settleSheet() {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(OPEN_ANIMATION_MS)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
  }

  /**
   * Scroll actions run frame-driven animations. The test keeps the clock manual to hold the sheet
   * still, so frames are enabled only for the scroll and turned off again afterwards.
   */
  private fun SemanticsNodeInteraction.performScrollToWithFrames(): SemanticsNodeInteraction {
    compose.mainClock.autoAdvance = true
    try {
      return performScrollTo()
    } finally {
      compose.mainClock.autoAdvance = false
    }
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private companion object {
    const val OPEN_ANIMATION_MS = 2_000L

    val draft =
      PlaceDraft(
        id = "gym",
        name = "Gym",
        type = PlaceType.Gym,
        weatherMatters = false,
        inventory = mapOf(EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available),
      )

    val suggestions =
      listOf(
        EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
        EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Dumbbell)),
      )
  }
}
