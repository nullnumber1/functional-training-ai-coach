package com.nullnumber1.aifit.features.catalog.list

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.R
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The filter sheet only shows what carries information: no zero badge, a check only on a selected
 * chip, and a clear action that is disabled while there is nothing to clear.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FilterSheetTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `no filters draw no count badge`() {
    setContent(CatalogFilter())

    assertEquals(listOf(label(R.string.catalog_filters_title)), textsOf(FILTER_SHEET_HEADER_TAG))
  }

  @Test
  fun `two filters draw a count badge of two`() {
    setContent(twoFilters())

    assertEquals(
      listOf(label(R.string.catalog_filters_title), "2"),
      textsOf(FILTER_SHEET_HEADER_TAG),
    )
  }

  @Test
  fun `a chip gets a check icon only when it is selected`() {
    val filter = mutableStateOf(CatalogFilter())
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          FilterSheetContent(filter.value, emptyMap(), emptyMap(), {}, {}, {})
        }
      }
    }
    compose.onAllNodesWithTag(FILTER_CHIP_ICON_TAG, useUnmergedTree = true).assertCountEquals(0)

    filter.value = CatalogFilter(patterns = setOf(MovementPattern.Squat))
    compose.waitForIdle()
    compose.onAllNodesWithTag(FILTER_CHIP_ICON_TAG, useUnmergedTree = true).assertCountEquals(1)

    filter.value = CatalogFilter()
    compose.waitForIdle()
    compose.onAllNodesWithTag(FILTER_CHIP_ICON_TAG, useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  fun `each selected chip has a check icon`() {
    setContent(twoFilters())

    compose.onAllNodesWithTag(FILTER_CHIP_ICON_TAG, useUnmergedTree = true).assertCountEquals(2)
  }

  @Test
  fun `chip spoken description does not depend on selection`() {
    setContent(
      CatalogFilter(patterns = setOf(MovementPattern.Squat)),
      patternCounts = mapOf(MovementPattern.Squat to 2),
      equipmentCounts = mapOf(Equipment.Barbell to 1),
    )

    compose
      .onNodeWithContentDescription(
        pluralLabel(
          R.plurals.catalog_filter_option_description,
          2,
          label(MovementPattern.Squat.labelRes()),
          2,
        ),
      )
      .assertIsDisplayed()
    compose
      .onNodeWithContentDescription(
        pluralLabel(
          R.plurals.catalog_filter_option_description,
          1,
          label(Equipment.Barbell.labelRes()),
          1,
        ),
      )
      .assertIsDisplayed()
  }

  @Test
  fun `clear is disabled and stays in place with no filters`() {
    setContent(CatalogFilter())

    val clear = compose.onNodeWithText(label(R.string.catalog_clear_filters))
    clear.assertIsNotEnabled()
    compose.onNodeWithTag(CLEAR_FILTERS_ICON_TAG, useUnmergedTree = true).assertExists()
    val height = with(compose.density) { clear.fetchSemanticsNode().size.height.toDp() }
    assertTrue(
      height >= AppTheme.sizes.primaryAction,
      "the disabled clear action is shorter than the primary action minimum: $height",
    )
  }

  @Test
  fun `clear has an icon and clears every filter when filters are active`() {
    var cleared = 0
    setContent(twoFilters(), onClear = { cleared++ })

    val clear = compose.onNodeWithText(label(R.string.catalog_clear_filters))
    clear.assertIsEnabled()
    compose.onNodeWithTag(CLEAR_FILTERS_ICON_TAG, useUnmergedTree = true).assertExists()
    clear.performScrollTo().performClick()

    assertEquals(1, cleared)
  }

  @Test
  fun `clear removes the badge and every chip check when the host clears the filter`() {
    val filter = mutableStateOf(twoFilters())
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          FilterSheetContent(
            filter.value,
            emptyMap(),
            emptyMap(),
            {},
            {},
            { filter.value = CatalogFilter() },
          )
        }
      }
    }
    compose.onNodeWithText(label(R.string.catalog_clear_filters)).performScrollTo().performClick()
    compose.waitForIdle()

    assertEquals(listOf(label(R.string.catalog_filters_title)), textsOf(FILTER_SHEET_HEADER_TAG))
    compose.onAllNodesWithTag(FILTER_CHIP_ICON_TAG, useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  fun `clear keeps its height when a filter is selected`() {
    val filter = mutableStateOf(CatalogFilter())
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          FilterSheetContent(filter.value, emptyMap(), emptyMap(), {}, {}, {})
        }
      }
    }
    val before =
      compose.onNodeWithText(label(R.string.catalog_clear_filters)).fetchSemanticsNode().size
    filter.value = twoFilters()
    compose.waitForIdle()
    val after =
      compose.onNodeWithText(label(R.string.catalog_clear_filters)).fetchSemanticsNode().size

    assertEquals(before.height, after.height)
  }

  private fun setContent(
    filter: CatalogFilter,
    patternCounts: Map<MovementPattern, Int> = emptyMap(),
    equipmentCounts: Map<Equipment, Int> = emptyMap(),
    onClear: () -> Unit = {},
  ) {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          FilterSheetContent(
            filter,
            patternCounts,
            equipmentCounts,
            {},
            {},
            onClear,
          )
        }
      }
    }
  }

  private fun twoFilters() =
    CatalogFilter(
      patterns = setOf(MovementPattern.Squat),
      equipment = setOf(Equipment.Barbell),
    )

  /** Texts under a tagged node; the header merges the title and the count badge into a heading. */
  private fun textsOf(tag: String): List<String> {
    fun SemanticsNode.texts(): List<String> =
      (if (SemanticsProperties.Text in config) config[SemanticsProperties.Text] else emptyList())
        .map { it.text } + children.flatMap { it.texts() }
    return compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().texts()
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private fun pluralLabel(resId: Int, count: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(resId, count, *args)
}
