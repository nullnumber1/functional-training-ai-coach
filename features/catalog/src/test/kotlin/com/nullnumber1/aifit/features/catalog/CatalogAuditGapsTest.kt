package com.nullnumber1.aifit.features.catalog

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailScreen
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailUiState
import com.nullnumber1.aifit.features.catalog.detail.sampleDetailContent
import com.nullnumber1.aifit.features.catalog.list.CatalogContent
import com.nullnumber1.aifit.features.catalog.list.CatalogFilter
import com.nullnumber1.aifit.features.catalog.list.CatalogUiState
import com.nullnumber1.aifit.features.catalog.list.FilterSheetContent
import com.nullnumber1.aifit.features.catalog.list.SUGGESTIONS_TAG
import com.nullnumber1.aifit.features.catalog.list.SuggestionUi
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

internal const val LONG_RU_SUGGESTION =
  "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
internal const val LONG_EN_SUGGESTION =
  "Lying prone stretch with the bent leg pulled towards the opposite shoulder"
internal const val LONG_RU_SOURCE = "Википедия: Сгибания рук"
internal const val LONG_EN_SOURCE = "Wikipedia: Biceps curl"
internal const val LONG_RU_STEP =
  "Встаньте прямо, ноги на ширине плеч и чуть согнуты в коленях, поясница слегка прогнута; " +
    "держите штангу на прямых руках хватом снизу чуть шире бёдер, локти вертикально по сторонам туловища."

/** Node-bounds checks for the Catalog UI audit of 11 December. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogAuditGapsTest {

  @get:Rule val compose = createComposeRule()

  // Item 1: the CC BY-SA license sits below the source row, not on top of it in the island Box.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 1 English normal font license below source`() = checkLicenseBelowSource()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 English double font license below source`() = checkLicenseBelowSource()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 1 Russian normal font license below source`() = checkLicenseBelowSource()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 Russian double font license below source`() = checkLicenseBelowSource()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 1 narrow screen license below source`() = checkLicenseBelowSource()

  // Item 2: wrapped filter chip rows keep the xs gap in both FlowRows.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 2 English normal font chip rows`() = checkChipRows()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 English double font chip rows`() = checkChipRows()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 2 Russian normal font chip rows`() = checkChipRows()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 Russian double font chip rows`() = checkChipRows()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 2 narrow screen chip rows`() = checkChipRows()

  // Item 3: the suggestion action goes below the text, aligned to the trailing edge.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 3 English normal font suggestion action`() = checkSuggestionAction()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 English double font suggestion action`() = checkSuggestionAction()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 3 Russian normal font suggestion action`() = checkSuggestionAction()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font suggestion action`() = checkSuggestionAction()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 3 narrow screen suggestion action`() = checkSuggestionAction()

  // Item 4: buttons grow with their glyphs instead of clipping them at a fixed height. The tall
  // viewport keeps the error columns measurable when every glyph is tripled.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 English triple font catalog error button grows`() = checkCatalogErrorButton(true)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 English triple font catalog empty button grows`() = checkCatalogEmptyButton(true)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 English triple font filter button grows`() = checkFilterButton(true)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 English triple font detail button grows`() = checkDetailButton(true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 Russian triple font catalog error button grows`() = checkCatalogErrorButton(true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 Russian triple font catalog empty button grows`() = checkCatalogEmptyButton(true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 Russian triple font filter button grows`() = checkFilterButton(true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 4 Russian triple font detail button grows`() = checkDetailButton(true)

  private fun checkLicenseBelowSource() {
    val state =
      sampleDetailContent.copy(
        exercise =
          sampleDetailContent.exercise.copy(
            name = if (russian()) "Сгибания рук со штангой" else "Barbell curl",
            instructions = listOf(if (russian()) LONG_RU_STEP else LONG_EN_STEP),
            source =
              Source(
                title = sourceTitle(),
                url =
                  "https://ru.wikipedia.org/wiki/%D0%A1%D0%B3%D0%B8%D0%B1%D0%B0%D0%BD%D0%B8%D1%8F_%D1%80%D1%83%D0%BA",
                license = "CC BY-SA 4.0",
                mode = TextMode.CC_BY_SA,
              ),
          ),
      )
    compose.setContent { AppTheme { ExerciseDetailScreen(state, {}, {}) } }
    // Scroll to the lower line first so both nodes are measured in the same viewport position.
    val licenseNode =
      compose.onNodeWithText(
        label(R.string.catalog_detail_license_cc_by_sa),
        useUnmergedTree = true,
      )
    licenseNode.performScrollTo()
    val license = licenseNode.fetchSemanticsNode()
    val source = text(sourceTitle())
    assertFalse(
      source.boundsInRoot.overlaps(license.boundsInRoot),
      "source row and license overlap: ${source.boundsInRoot}, ${license.boundsInRoot}",
    )
    assertTrue(
      license.boundsInRoot.top - source.boundsInRoot.bottom >= px(AppTheme.spacing.xs) - 1f,
      "license must sit below the source row with a gap: " +
        "${source.boundsInRoot}, ${license.boundsInRoot}",
    )
    assertGap(
      text(label(R.string.catalog_detail_license)).boundsInRoot,
      license.boundsInRoot,
      "license label and value",
    )
  }

  private fun checkChipRows() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          FilterSheetContent(CatalogFilter(), emptyMap(), emptyMap(), {}, {}, {})
        }
      }
    }
    val chips =
      compose
        .onAllNodes(
          SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .filter { it.boundsInRoot.height > 0f }
    assertTrue(chips.size >= MovementPattern.entries.size, "expected every pattern chip")
    val rows = chips.groupBy { it.boundsInRoot.top.toInt() }.toSortedMap().values.toList()
    assertTrue(rows.size >= 2, "expected wrapped chip rows, got ${rows.size}")
    for (index in 1 until rows.size) {
      val upper = rows[index - 1].maxOf { it.boundsInRoot.bottom }
      val lower = rows[index].minOf { it.boundsInRoot.top }
      assertTrue(
        lower - upper >= px(AppTheme.spacing.xs) - 1f,
        "chip row $index gap ${lower - upper} is below ${AppTheme.spacing.xs}",
      )
      rows[index - 1].forEach { first ->
        rows[index].forEach { second ->
          assertFalse(
            first.boundsInRoot.overlaps(second.boundsInRoot),
            "chip rows $index overlap: ${first.boundsInRoot}, ${second.boundsInRoot}",
          )
        }
      }
    }
  }

  private fun checkSuggestionAction() {
    val name = if (russian()) LONG_RU_SUGGESTION else LONG_EN_SUGGESTION
    val description =
      if (russian()) "Медленно и под контролем, без рывков и задержки в крайней точке."
      else "Slow and controlled, without sudden moves or a pause at the end point."
    val state =
      sampleCatalogContent()
        .copy(
          suggestions =
            listOf(
              SuggestionUi(
                "workout-1",
                1,
                0,
                name,
                MovementPattern.Mobility,
                listOf(Equipment.Bodyweight),
                description,
              ),
            ),
        )
    compose.setContent { AppTheme { CatalogContent(state, {}, {}, {}, {}, {}, {}, {}) } }
    assertWordsWhole(name)
    val action =
      compose.onNode(
        hasText(label(R.string.catalog_add_to_catalog)) and
          SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
      )
    action.performScrollTo()
    val button = action.fetchSemanticsNode()
    val title = text(name)
    val body = text(description)
    val island = compose.onNodeWithTag(SUGGESTIONS_TAG).fetchSemanticsNode().boundsInRoot
    assertTrue(
      button.boundsInRoot.top >= body.boundsInRoot.bottom - 1f,
      "action must sit below the suggestion text: ${body.boundsInRoot}, ${button.boundsInRoot}",
    )
    assertGap(title.boundsInRoot, button.boundsInRoot, "suggestion title and action")
    assertTrue(
      abs(button.boundsInRoot.right - (island.right - px(AppTheme.spacing.l))) <= px(oneDp),
      "action is not aligned to the island end: ${button.boundsInRoot}, $island",
    )
  }

  private fun checkCatalogErrorButton(grows: Boolean = false) {
    compose.setContent {
      AppTheme { CatalogContent(CatalogUiState.Error, {}, {}, {}, {}, {}, {}, {}) }
    }
    assertGrows(label(R.string.catalog_retry), "catalog error retry", grows)
  }

  private fun checkCatalogEmptyButton(grows: Boolean = false) {
    compose.setContent {
      AppTheme {
        CatalogContent(
          CatalogUiState.Content(
            CatalogFilter(),
            emptyList(),
            emptyList(),
            emptySet(),
            emptyMap(),
            emptyMap(),
          ),
          {},
          {},
          {},
          {},
          {},
          {},
          {},
        )
      }
    }
    assertGrows(label(R.string.catalog_clear_filters), "catalog empty clear", grows)
  }

  private fun checkFilterButton(grows: Boolean = false) {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          FilterSheetContent(CatalogFilter(), emptyMap(), emptyMap(), {}, {}, {})
        }
      }
    }
    assertGrows(label(R.string.catalog_clear_filters), "filter clear", grows)
  }

  private fun checkDetailButton(grows: Boolean = false) {
    compose.setContent {
      AppTheme { ExerciseDetailScreen(ExerciseDetailUiState.Error, {}, {}) }
    }
    assertGrows(label(R.string.catalog_retry), "detail retry", grows)
  }

  private fun assertGrows(value: String, name: String, grows: Boolean) {
    val node =
      compose.onNode(
        hasText(value) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
      )
    // The measured layout size does not depend on clipping by the viewport.
    val height = node.fetchSemanticsNode().size.height.toFloat()
    val min = px(AppTheme.sizes.primaryAction)
    assertTrue(height >= min - 1f, "$name is shorter than the minimum: $height px")
    if (grows) {
      assertTrue(height > min, "$name does not grow with its glyphs: $height px")
    }
  }

  private fun assertGap(first: Rect, second: Rect, name: String) {
    assertFalse(first.overlaps(second), "$name overlap: $first, $second")
    val horizontal =
      if (first.right <= second.left) second.left - first.right
      else if (second.right <= first.left) first.left - second.right else 0f
    val vertical =
      if (first.bottom <= second.top) second.top - first.bottom
      else if (second.bottom <= first.top) first.top - second.bottom else 0f
    assertTrue(
      max(horizontal, vertical) >= px(AppTheme.spacing.xs) - 1f,
      "$name gap ${max(horizontal, vertical)} is below ${AppTheme.spacing.xs}",
    )
  }

  private fun assertWordsWhole(value: String) {
    val result = compose.layoutOf(value)
    for (line in 0 until result.lineCount) {
      val end = result.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == value.length || value[end].isWhitespace(),
        "$value breaks inside a word at $end",
      )
    }
  }

  private fun ComposeTestRule.layoutOf(value: String): TextLayoutResult {
    val node = onAllNodesWithText(value, useUnmergedTree = true)[0].fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $value",
    )
    return layouts.single()
  }

  private fun text(value: String): SemanticsNode {
    val node = compose.onNodeWithText(value).fetchSemanticsNode()
    assertTrue(node.boundsInRoot.height > 0f, "text '$value' is outside the viewport")
    return node
  }

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

  private fun russian(): Boolean = Locale.getDefault().language == "ru"

  private fun sourceTitle() = if (russian()) LONG_RU_SOURCE else LONG_EN_SOURCE

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private val oneDp = 1.dp

  internal companion object {
    const val LONG_EN_STEP =
      "Stand upright with the feet shoulder width apart and the knees slightly bent; keep the " +
        "bar on straight arms and the elbows close to the torso."
  }
}
