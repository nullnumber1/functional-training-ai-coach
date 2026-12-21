package com.nullnumber1.aifit.features.catalog.list

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.R as coreR
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.LONG_RU_SUGGESTION
import com.nullnumber1.aifit.features.catalog.R
import com.nullnumber1.aifit.features.catalog.assertTextWithinBounds
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogContentScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun contentLight() = capture(ThemeMode.Light, sampleCatalogContent(), "catalog_content_light")

  @Test fun contentDark() = capture(ThemeMode.Dark, sampleCatalogContent(), "catalog_content_dark")

  @Test
  fun loadingLight() = capture(ThemeMode.Light, CatalogUiState.Loading, "catalog_loading_light")

  @Test fun noResultsLight() = capture(ThemeMode.Light, empty(), "catalog_no_results_light")

  @Test fun noResultsDark() = capture(ThemeMode.Dark, empty(), "catalog_no_results_dark")

  @Test fun errorLight() = capture(ThemeMode.Light, CatalogUiState.Error, "catalog_error_light")

  @Test fun errorDark() = capture(ThemeMode.Dark, CatalogUiState.Error, "catalog_error_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontLight() =
    capture(ThemeMode.Light, sampleCatalogContent(), "catalog_large_font_light")

  @Test fun filterSheetLight() = sheetCapture(ThemeMode.Light, "catalog_filter_sheet_light")

  @Test fun filterSheetDark() = sheetCapture(ThemeMode.Dark, "catalog_filter_sheet_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = captureRussian(ThemeMode.Light, "catalog_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFontLight() = captureRussian(ThemeMode.Light, "catalog_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `exercises title starts at the first card edge`() {
    setContent(sampleCatalogContent().copy(suggestions = emptyList()))
    val title =
      compose
        .onNode(
          hasText(label(R.string.catalog_all_exercises)) and
            hasParent(hasTestTag(EXERCISES_HEADER_TAG)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNode()
        .boundsInRoot
    val card = compose.onAllNodesWithTag(EXERCISE_ROW_TAG)[0].fetchSemanticsNode().boundsInRoot
    assertSameStartEdge("Exercises title", title, card)
  }

  private fun captureRussian(mode: ThemeMode, name: String) {
    capture(mode, sampleCatalogContent(), name)
    assertTextWithinBounds(compose)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianSuggestionLight() =
    captureRussianSuggestion(ThemeMode.Light, "catalog_ru_suggestion_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianSuggestionDoubleFontLight() =
    captureRussianSuggestion(ThemeMode.Light, "catalog_ru_suggestion_large_font_light")

  private fun captureRussianSuggestion(mode: ThemeMode, name: String) {
    val state =
      sampleCatalogContent()
        .copy(
          suggestions =
            listOf(
              SuggestionUi(
                "workout-1",
                1,
                0,
                LONG_RU_SUGGESTION,
                MovementPattern.Mobility,
                listOf(Equipment.Bodyweight),
                "Медленно и под контролем, без рывков и задержки в крайней точке.",
              ),
            ),
        )
    capture(mode, state, name)
    assertTextWithinBounds(compose)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun filterSheetRussianLight() =
    russianSheetCapture(ThemeMode.Light, "catalog_filter_sheet_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun filterSheetRussianDoubleFontLight() =
    russianSheetCapture(ThemeMode.Light, "catalog_filter_sheet_ru_large_font_light")

  private fun russianSheetCapture(mode: ThemeMode, name: String) {
    sheetCapture(mode, name)
    assertTextWithinBounds(compose)
  }

  @Test
  fun `search reports typed text`() {
    val queries = mutableListOf<String>()
    setContent(sampleCatalogContent(), onQuery = { queries += it })

    compose.onNode(hasSetTextAction()).performTextInput("squat")

    assertEquals(listOf("squat"), queries)
  }

  @Test
  fun `no filters shows a plain label with no digits and no badge`() {
    setContent(sampleCatalogContent())

    assertEquals(listOf(label(R.string.catalog_filters)), textsOf(FILTERS_BUTTON_TAG))
    compose.onNodeWithTag(FILTERS_BADGE_TAG, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `two filters show a badge of two and a plural content description`() {
    setContent(
      sampleCatalogContent()
        .copy(
          filter =
            CatalogFilter(
              patterns = setOf(MovementPattern.Squat),
              equipment = setOf(Equipment.Barbell),
            ),
        ),
    )

    assertEquals(listOf("2"), textsOf(FILTERS_BADGE_TAG))
    assertEquals(
      listOf(label(R.string.catalog_filters), "2"),
      textsOf(FILTERS_BUTTON_TAG),
    )
    compose
      .onNodeWithContentDescription(pluralLabel(R.plurals.catalog_filters_count, 2, 2))
      .assertIsDisplayed()
  }

  @Test
  fun `section title is All exercises without search or filters`() {
    val state = sampleCatalogContent()
    setContent(state)

    assertEquals(
      listOf(label(R.string.catalog_all_exercises), state.rows.size.toString()),
      textsOf(EXERCISES_HEADER_TAG),
    )
  }

  @Test
  fun `section title is Results when search is active`() {
    val state = sampleCatalogContent().copy(filter = CatalogFilter(query = "squat"))
    setContent(state)

    assertEquals(
      listOf(label(R.string.catalog_results), state.rows.size.toString()),
      textsOf(EXERCISES_HEADER_TAG),
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `section title is All exercises in Russian without search or filters`() {
    val state = sampleCatalogContent()
    setContent(state)

    assertEquals(
      listOf(label(R.string.catalog_all_exercises), state.rows.size.toString()),
      textsOf(EXERCISES_HEADER_TAG),
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `section title is Results in Russian when a filter is active`() {
    val state =
      sampleCatalogContent().copy(filter = CatalogFilter(patterns = setOf(MovementPattern.Squat)))
    setContent(state)

    assertEquals(
      listOf(label(R.string.catalog_results), state.rows.size.toString()),
      textsOf(EXERCISES_HEADER_TAG),
    )
  }

  @Test
  fun `sheet chips and clear report toggles`() {
    val events = mutableListOf<String>()
    setContent(
      sampleCatalogContent(),
      onTogglePattern = { events += "pattern:${it.name}" },
      onToggleEquipment = { events += "equipment:${it.name}" },
      onClearFilters = { events += "clear" },
    )

    compose.onNodeWithTag(FILTERS_BUTTON_TAG).performClick()
    compose
      .onNodeWithContentDescription(
        pluralLabel(
          R.plurals.catalog_filter_option_description,
          2,
          label(coreR.string.label_pattern_squat),
          2,
        ),
      )
      .performClick()
    compose
      .onNodeWithContentDescription(
        pluralLabel(
          R.plurals.catalog_filter_option_description,
          1,
          label(coreR.string.label_equipment_barbell),
          1,
        ),
      )
      .performClick()
    compose.onNodeWithText(label(R.string.catalog_clear_filters)).performScrollTo().performClick()

    assertEquals(listOf("pattern:Squat", "equipment:Barbell", "clear"), events)
  }

  @Test
  fun `chip counts come from host maps not filtered rows`() {
    setContent(
      CatalogUiState.Content(
        filter = CatalogFilter(patterns = setOf(MovementPattern.Squat)),
        rows = emptyList(),
        suggestions = emptyList(),
        confirming = emptySet(),
        patternCounts = mapOf(MovementPattern.Hinge to 7),
        equipmentCounts = mapOf(Equipment.Rower to 3),
      ),
    )

    compose.onNodeWithTag(FILTERS_BUTTON_TAG).performClick()
    compose
      .onNodeWithContentDescription(
        pluralLabel(
          R.plurals.catalog_filter_option_description,
          7,
          label(coreR.string.label_pattern_hinge),
          7,
        ),
      )
      .assertIsDisplayed()
    compose.onNodeWithText("7").assertIsDisplayed()
  }

  @Test
  fun `missing count key draws the chip without a number but zero is shown`() {
    val unknown =
      MovementPattern.entries.first { it != MovementPattern.Hinge && it != MovementPattern.Squat }
    setContent(
      CatalogUiState.Content(
        filter = CatalogFilter(),
        rows = emptyList(),
        suggestions = emptyList(),
        confirming = emptySet(),
        patternCounts = mapOf(MovementPattern.Hinge to 7, MovementPattern.Squat to 0),
        equipmentCounts = emptyMap(),
      ),
    )

    compose.onNodeWithTag(FILTERS_BUTTON_TAG).performClick()
    compose.onNodeWithContentDescription(label(unknown.labelRes())).assertIsDisplayed()
    val squat = label(coreR.string.label_pattern_squat)
    compose
      .onNodeWithContentDescription(
        pluralLabel(R.plurals.catalog_filter_option_description, 0, squat, 0),
      )
      .assertIsDisplayed()
    compose.onAllNodesWithText("7").assertCountEquals(1)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `local name and English caption wrap instead of clipping at double font size`() {
    val name = "Растяжка сгибателей бедра стоя на одном колене"
    val caption = "Kneeling hip flexor stretch with a long English description"
    val theme =
      setContent(
        CatalogUiState.Content(
          filter = CatalogFilter(),
          rows =
            listOf(
              ExerciseRowUi(
                id = "stretch",
                name = name,
                pattern = MovementPattern.Mobility,
                equipment = emptyList(),
                custom = false,
                available = true,
                nameEnglish = caption,
              ),
            ),
          suggestions = emptyList(),
          confirming = emptySet(),
          patternCounts = emptyMap(),
          equipmentCounts = emptyMap(),
        ),
      )

    compose.onNodeWithText(name).performScrollTo().assertIsDisplayed()
    compose.onNodeWithText(caption).performScrollTo().assertIsDisplayed()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/catalog_localized_large_font_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test
  fun `rows and suggestions report their callbacks`() {
    val events = mutableListOf<String>()
    setContent(
      sampleCatalogContent(),
      onOpen = { events += "open:$it" },
      onConfirm = { events += "confirm:${it.name}" },
    )

    compose.onNodeWithText("Back squat").performClick()
    compose.onNodeWithText(label(R.string.catalog_add_to_catalog)).performClick()

    assertEquals(listOf("open:back_squat", "confirm:Bird dog"), events)
  }

  @Test
  fun `a suggested exercise opens a sheet with the coach description`() {
    val confirmed = mutableListOf<String>()
    setContent(sampleCatalogContent(), onConfirm = { confirmed += it.name })

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertDoesNotExist()
    compose.onNodeWithText("Bird dog").performClick()
    compose.waitForIdle()

    val sheet = hasAnyAncestor(hasTestTag(TECHNIQUE_SCROLL_TAG))
    compose.onNode(hasText("Bird dog") and sheet).assertExists()
    compose
      .onNode(hasText("Opposite arm and leg reach, slow and controlled.") and sheet)
      .assertExists()
    assertEquals(emptyList<String>(), confirmed)
  }

  @Test
  fun `confirming shows a loading indicator instead of the action`() {
    setContent(sampleCatalogContent().copy(confirming = setOf("workout-1:1:0")))

    compose.onNodeWithText(label(R.string.catalog_add_to_catalog)).assertDoesNotExist()
    compose.onNodeWithContentDescription(label(R.string.catalog_confirming)).assertIsDisplayed()
  }

  @Test
  fun `empty state clears filters`() {
    var cleared = 0
    setContent(empty(), onClearFilters = { cleared++ })

    compose.onNodeWithText(label(R.string.catalog_nothing_matches)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.catalog_clear_filters)).performClick()

    assertEquals(1, cleared)
  }

  @Test
  fun `error shows a resource message and retries through its own callback`() {
    var retries = 0
    setContent(CatalogUiState.Error, onRetry = { retries++ })

    compose.onNodeWithText(label(R.string.catalog_error_title)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.catalog_error_body)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.catalog_retry)).performClick()

    assertEquals(1, retries)
  }

  private fun empty() =
    CatalogUiState.Content(
      filter = CatalogFilter(query = "zzz"),
      rows = emptyList(),
      suggestions = emptyList(),
      confirming = emptySet(),
      patternCounts = emptyMap(),
      equipmentCounts = emptyMap(),
    )

  private fun assertSameStartEdge(name: String, title: Rect, card: Rect) {
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      abs(title.left - card.left) <= tolerance,
      "$name starts at ${title.left} while the first card starts at ${card.left}",
    )
  }

  private fun capture(mode: ThemeMode, state: CatalogUiState, name: String) {
    val theme = setContent(state, mode)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun sheetCapture(mode: ThemeMode, name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
          FilterSheetContent(
            CatalogFilter(patterns = setOf(MovementPattern.Squat)),
            sampleCatalogContent().patternCounts,
            sampleCatalogContent().equipmentCounts,
            {},
            {},
            {},
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun setContent(
    state: CatalogUiState,
    mode: ThemeMode = ThemeMode.Light,
    onQuery: (String) -> Unit = {},
    onTogglePattern: (MovementPattern) -> Unit = {},
    onToggleEquipment: (Equipment) -> Unit = {},
    onClearFilters: () -> Unit = {},
    onOpen: (String) -> Unit = {},
    onConfirm: (SuggestionUi) -> Unit = {},
    onRetry: () -> Unit = {},
  ): MutableState<ThemeSettings> {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) {
        CatalogContent(
          state,
          onQuery,
          onTogglePattern,
          onToggleEquipment,
          onClearFilters,
          onOpen,
          onConfirm,
          onRetry,
        )
      }
    }
    return theme
  }

  /** Texts under a tagged node; the header and the button merge their children into a heading. */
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
