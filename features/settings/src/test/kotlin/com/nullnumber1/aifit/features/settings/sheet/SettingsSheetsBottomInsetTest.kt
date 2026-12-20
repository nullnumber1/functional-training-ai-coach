package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.features.settings.PaletteUi
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.PickerTarget
import com.nullnumber1.aifit.features.settings.vm.SourcesUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.model.MultipleFailureException
import org.robolectric.annotation.Config

/**
 * The last control of every settings sheet must end above the navigation bar, both for the gesture
 * bar and the taller button bar, in both locales and at normal and double font size. The real
 * public sheet is rendered, not only its content, because the inset is captured outside Material3.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class SettingsSheetsBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `sheets clear the gesture navigation bar`() = checkAllSheets(GESTURE_NAV_DP)

  @Test fun `sheets clear the button navigation bar`() = checkAllSheets(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheets clear the gesture navigation bar at double font size`() =
    checkAllSheets(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheets clear the button navigation bar at double font size`() = checkAllSheets(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheets clear the gesture navigation bar`() = checkAllSheets(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheets clear the button navigation bar`() = checkAllSheets(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheets clear the gesture navigation bar at double font size`() =
    checkAllSheets(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheets clear the button navigation bar at double font size`() =
    checkAllSheets(BUTTON_NAV_DP)

  /**
   * Guards the reporting itself: rendered without its bottom inset, every sheet ends under the
   * gesture bar, and the run must name all of them instead of stopping at the first one.
   */
  @Test
  fun `every sheet under the navigation bar is reported`() {
    val cases = sheetCases()
    val failures = sheetFailures(renderedNavBarDp = 0, checkedNavBarDp = GESTURE_NAV_DP)
    assertEquals(cases.map { it.name }, failures.map { it.message?.substringBefore(":") })
  }

  /**
   * Renders every sheet in the same configuration and reports all that fail, so one run names every
   * sheet that ends under the navigation bar instead of only the first.
   */
  private fun checkAllSheets(navBarDp: Int) {
    val failures = sheetFailures(renderedNavBarDp = navBarDp, checkedNavBarDp = navBarDp)
    MultipleFailureException.assertEmpty(failures)
  }

  private fun sheetFailures(renderedNavBarDp: Int, checkedNavBarDp: Int): List<Throwable> {
    val cases = sheetCases()
    val selected = mutableStateOf(0)
    compose.renderSheetWithNavigationBar(renderedNavBarDp) { cases[selected.value].content() }
    return cases.mapIndexedNotNull { index, sheet ->
      runSheetCheck(sheet.name) {
        compose.runOnIdle { selected.value = index }
        compose.assertLastElementClearsNavigationBar(
          sheet.lastElement(),
          checkedNavBarDp,
          sheet.name,
        )
      }
    }
  }

  private fun runSheetCheck(sheetName: String, check: () -> Unit): Throwable? {
    val failure =
      // A sheet can fail outside an assertion too (missing scroll container, timeout); every
      // failure is reported per sheet so the remaining sheets are still checked.
      @Suppress("TooGenericExceptionCaught")
      try {
        check()
        null
      } catch (failure: AssertionError) {
        failure.named(sheetName)
      } catch (failure: Exception) {
        failure.named(sheetName)
      }
    return failure
  }

  private fun Throwable.named(sheetName: String): AssertionError =
    if (this is AssertionError && message.orEmpty().startsWith("$sheetName:")) this
    else AssertionError("$sheetName: ${message.orEmpty()}", this)

  private fun sheetCases(): List<SheetCase> =
    listOf(
      SheetCase(
        name = "PaletteSheet",
        content = { PaletteSheet(PaletteUi.Classic, {}, {}) },
        lastElement = { compose.onNodeWithText(label(R.string.settings_palette_dynamic)) },
      ),
      SheetCase(
        name = "ApiKeySheet",
        content = { ApiKeySheet("synthetic-key", false, {}, {}, {}, {}, {}) },
        lastElement = { compose.onNodeWithTag(SettingsSheetTags.SAVE) },
      ),
      SheetCase(
        name = "SourcesSheet",
        content = { SourcesSheet(SourcesUiState.Ready(sources), {}, {}) },
        lastElement = { compose.onNodeWithText(sources.last().title) },
      ),
      SheetCase(
        name = "TokenBudgetSheet",
        content = { TokenBudgetSheet(16_000, {}, {}, {}) },
        lastElement = { compose.onNodeWithTag(SettingsSheetTags.SAVE) },
      ),
      SheetCase(
        name = "EquipmentPickerSheet",
        content = {
          EquipmentPickerSheet(
            target = PickerTarget.Carried,
            query = "",
            suggestions = equipment,
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
            onDismiss = {},
          )
        },
        lastElement = { compose.onNodeWithText(label(CoreUiR.string.place_editor_done)) },
      ),
      SheetCase(
        name = "SeedSheet",
        content = { SeedSheet(seedText, {}, {}, {}) },
        lastElement = { compose.onNodeWithTag(SettingsSheetTags.SAVE) },
      ),
      SheetCase(
        name = "TextValueSheet",
        content = { TextValueSheet("Model", "gpt-4o-mini", {}, {}, {}) },
        lastElement = { compose.onNodeWithTag(SettingsSheetTags.SAVE) },
      ),
    )

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private data class SheetCase(
    val name: String,
    val content: @Composable () -> Unit,
    val lastElement: () -> SemanticsNodeInteraction,
  )

  private companion object {
    val sources =
      (1..12).map { index ->
        Source(
          title = "Synthetic reference $index with a long title",
          url = "https://example.invalid/source/$index",
          license = "CC BY-SA 4.0",
        )
      }

    val equipment = (1..24).map { EquipmentItemUi(EquipmentRef.Custom("synthetic-$it")) }

    val seedText =
      "I train three times a week and I want the plan to respect my recovery. ".repeat(6)
  }
}

private const val EN_QUALIFIERS = "en-w411dp-h480dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h480dp-xxhdpi"
private const val GESTURE_NAV_DP = 24
private const val BUTTON_NAV_DP = 48
