package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.profile.MAX_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.MIN_FREQUENCY
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import com.nullnumber1.aifit.core.ui.component.FrequencyPickerTags
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsContentScreenshotTest {
  @get:Rule val compose = createComposeRule()

  // The sample state (key saved, connection Ok) is captured by SettingsScreenScreenshotTest.
  @Test fun notConfiguredLight() = capture(notConfigured, ThemeMode.Light, "not_configured_light")

  @Test fun notConfiguredDark() = capture(notConfigured, ThemeMode.Dark, "not_configured_dark")

  @Test
  fun previewPureBlack() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Dark, pureBlack = true)) {
        ScreenshotContent(state = previewSettingsUiState)
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/settings_content_preview_pure_black.png")
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2000dp-xxhdpi")
  fun busyWithMessageLight() = captureBusy(ThemeMode.Light, "busy_message_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2000dp-xxhdpi")
  fun busyWithMessageDark() = captureBusy(ThemeMode.Dark, "busy_message_dark")

  /** Every accessibility step gets a reference frame; long values fade instead of ellipsising. */
  @Test
  fun fontScaleSteps() {
    val scale = mutableStateOf(1f)
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale.value)) {
        AppTheme(ThemeSettings(mode = ThemeMode.Light)) { ScreenshotContent(state = longSeed) }
      }
    }
    listOf(1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f).forEach { value ->
      scale.value = value
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      if (value == 2f) compose.assertNoMidWordLineBreaks()
      val name = value.toString().replace('.', '_')
      compose
        .onRoot()
        .captureRoboImage("src/test/screenshots/settings_content_font_scale_$name.png")
    }
  }

  /** Long AI values split at legal break points; overlong segments fade instead of splitting. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h1800dp-xxhdpi")
  fun longValuesEnglish() = captureLongValues("en", 1f)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi")
  fun longValuesRussian() = captureLongValues("ru", 1f)

  /**
   * At double font scale the endpoint and model id fade at the row edge. These frames render
   * differently on Linux (issue #144), so CI on Linux skips them; the macOS gate verifies them.
   */
  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h1800dp-xxhdpi")
  fun longValuesEnglishLargeFont() = captureLongValues("en", 2f)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi")
  fun longValuesRussianLargeFont() = captureLongValues("ru", 2f)

  /** Other selected with an out-of-range entry: the error must stay visible at both scales. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h1800dp-xxhdpi")
  fun frequencyOtherEnglish() = captureFrequencyOther("en", 1f)

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h1800dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherEnglishLargeFont() = captureFrequencyOther("en", 2f)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi")
  fun frequencyOtherRussian() = captureFrequencyOther("ru", 1f)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherRussianLargeFont() = captureFrequencyOther("ru", 2f)

  /** Other selected with an empty field: the neutral range hint must stay visible. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h1800dp-xxhdpi")
  fun frequencyOtherNeutralEnglish() = captureFrequencyNeutral("en", 1f)

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h1800dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherNeutralEnglishLargeFont() = captureFrequencyNeutral("en", 2f)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi")
  fun frequencyOtherNeutralRussian() = captureFrequencyNeutral("ru", 1f)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherNeutralRussianLargeFont() = captureFrequencyNeutral("ru", 2f)

  private fun captureFrequencyOther(locale: String, fontScale: Float) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        AppTheme(theme.value) {
          ScreenshotContent(state = previewSettingsUiState.copy(frequency = 6))
        }
      }
    }
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performScrollTo().performTextReplacement("9")
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    assertSupportingTextFullyVisible(
      coreString(com.nullnumber1.aifit.core.ui.R.string.frequency_error_range),
    )
    assertFieldLabelOnOneLine()
    compose
      .onRoot()
      .captureRoboImage(
        "src/test/screenshots/settings_content_frequency_other_${locale}_font_${fontScale.toInt()}.png",
      )
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun captureFrequencyNeutral(locale: String, fontScale: Float) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        AppTheme(theme.value) {
          ScreenshotContent(state = previewSettingsUiState.copy(frequency = 2))
        }
      }
    }
    compose
      .onNodeWithText(coreString(com.nullnumber1.aifit.core.ui.R.string.frequency_other))
      .performScrollTo()
      // A semantics click leaves no press ripple in the capture, so the golden is stable.
      .performSemanticsAction(SemanticsActions.OnClick)
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performScrollTo()
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose
      .onNodeWithText(coreString(com.nullnumber1.aifit.core.ui.R.string.frequency_error_range))
      .assertDoesNotExist()
    assertSupportingTextFullyVisible(
      coreString(
        com.nullnumber1.aifit.core.ui.R.string.frequency_range_hint,
        MIN_FREQUENCY,
        MAX_FREQUENCY,
      ),
    )
    assertFieldLabelOnOneLine()
    compose
      .onRoot()
      .captureRoboImage(
        "src/test/screenshots/settings_content_frequency_neutral_${locale}_font_${fontScale.toInt()}.png",
      )
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun coreString(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  /** The supporting text is a separate node: check its layout and every clipping ancestor. */
  private fun assertSupportingTextFullyVisible(text: String) {
    val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    val bounds = node.boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val container = checkNotNull(node.parent) { "$text has no container" }.boundsInRoot
    listOf("screen" to screen, "container" to container).forEach { (name, area) ->
      assertTrue(
        "$text is clipped by the $name: $bounds vs $area",
        bounds.left >= area.left - BOUNDS_TOLERANCE &&
          bounds.right <= area.right + BOUNDS_TOLERANCE &&
          bounds.top >= area.top - BOUNDS_TOLERANCE &&
          bounds.bottom <= area.bottom + BOUNDS_TOLERANCE,
      )
    }
    val layout = textLayout(node, text)
    // didOverflowWidth reports false positives for text measured inside an island row (the same
    // issue as #473): compare the laid-out text with its visible bounds instead.
    assertTrue(
      "$text is clipped horizontally: layout ${layout.size}, visible $bounds",
      layout.size.width <= bounds.width + BOUNDS_TOLERANCE * 2,
    )
    assertTrue(
      "$text is clipped vertically: layout ${layout.size}, visible $bounds",
      layout.size.height <= bounds.height + BOUNDS_TOLERANCE * 2,
    )
    assertFalse("$text overflows its height", layout.didOverflowHeight)
  }

  /**
   * The outlined field's floating label sits in the notch of the border: a label that wraps to a
   * second line breaks out of the notch over the content above. It must stay on one line.
   */
  private fun assertFieldLabelOnOneLine() {
    val text =
      ApplicationProvider.getApplicationContext<Context>()
        .getString(com.nullnumber1.aifit.core.ui.R.string.frequency_field_label)
    val node =
      compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single { node
        ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } &&
          node.config.getOrNull(SemanticsProperties.EditableText) == null
      }
    val layout = textLayout(node, text)
    assertEquals("$text wraps to ${layout.lineCount} lines", 1, layout.lineCount)
  }

  private fun textLayout(node: SemanticsNode, text: String): TextLayoutResult {
    val action = checkNotNull(node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action)
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue("$text did not lay out", action(layouts))
    return layouts.single()
  }

  private fun captureLongValues(locale: String, fontScale: Float) {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
        AppTheme(ThemeSettings(mode = ThemeMode.Light)) { ScreenshotContent(state = longValues) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    if (fontScale == 2f) compose.assertNoMidWordLineBreaks()
    compose
      .onRoot()
      .captureRoboImage(
        "src/test/screenshots/settings_content_long_values_${locale}_font_${fontScale.toInt()}.png",
      )
    assertEndpointSegmentsAdjacent()
    if (fontScale == 2f) assertValuesClipped()
  }

  /** Segments on one line touch, so the endpoint reads as typed, with no gap after a slash. */
  private fun assertEndpointSegmentsAdjacent() {
    val bounds =
      compose
        .onAllNodesWithTag(SettingsTags.BASE_URL_SEGMENT, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .map { it.boundsInRoot }
    bounds.zipWithNext().forEach { (previous, next) ->
      if (next.top == previous.top) {
        assertEquals("gap after an endpoint segment", previous.right, next.left, 0.5f)
      }
    }
  }

  /**
   * The endpoint wraps only after a slash and fades a segment that cannot fit. The model id is one
   * clipped line. The edit sheet keeps the full value in both cases.
   */
  private fun assertValuesClipped() {
    val segments =
      compose
        .onAllNodesWithTag(SettingsTags.BASE_URL_SEGMENT, useUnmergedTree = true)
        .fetchSemanticsNodes()
    assertTrue("endpoint has no segments", segments.isNotEmpty())
    assertEquals(
      LONG_BASE_URL,
      segments.joinToString("") {
        it.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty()
      },
    )
    segments.forEach { segment -> assertEquals(1, singleLineLayout(segment).lineCount) }

    val model = compose.onNodeWithText(LONG_MODEL_ID, useUnmergedTree = true).fetchSemanticsNode()
    assertEquals(LONG_MODEL_ID, model.config.getOrNull(SemanticsProperties.Text)?.joinToString())
    assertTrue("model id is not faded", model.config.getOrNull(FadedOverflow) == true)
    assertEquals(1, singleLineLayout(model).lineCount)
  }

  private fun singleLineLayout(
    node: androidx.compose.ui.semantics.SemanticsNode,
  ): TextLayoutResult {
    val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
    assertTrue("node has no layout result", action != null)
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue("node has no layout result", action!!(layouts))
    return layouts.first()
  }

  /** A long place name and a failed connection badge keep every word whole at double font scale. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h1800dp-xxhdpi", fontScale = 2f)
  fun crowdedTrailingEnglish() = captureCrowded("en", LONG_PLACE_NAME_EN)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi", fontScale = 2f)
  fun crowdedTrailingRussian() = captureCrowded("ru", LONG_PLACE_NAME_RU)

  private fun captureCrowded(locale: String, placeName: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        ScreenshotContent(state = crowdedState(placeName))
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertNoMidWordLineBreaks()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/settings_content_crowded_${locale}_font_2.png")
  }

  /**
   * The host really clears the message, so the frame shows a state the app can reach. The window is
   * taller than the class default so the snackbar does not cover the last settings row.
   */
  private fun captureBusy(mode: ThemeMode, name: String) {
    val message = mutableStateOf<SettingsMessage?>(SettingsMessage.Exported)
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) {
        ScreenshotContent(
          state =
            previewSettingsUiState.copy(
              connection = ConnectionUi.Checking,
              busy = true,
              message = message.value,
            ),
          onMessageShown = { message.value = null },
        )
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/settings_content_$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun capture(state: SettingsUiState, mode: ThemeMode, name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(theme.value) { ScreenshotContent(state = state) } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/settings_content_$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}

private const val BOUNDS_TOLERANCE = 1f
private const val LONG_BASE_URL = "https://openrouter.example.com/api/v1/chat/completions-long-path"
private const val LONG_MODEL_ID = "org/model_identifier_40_chars_0123456789"

private val longValues = previewSettingsUiState.copy(baseUrl = LONG_BASE_URL, model = LONG_MODEL_ID)

private const val LONG_PLACE_NAME_EN = "Home gym on the embankment near the park"
private const val LONG_PLACE_NAME_RU = "Тренажёрный зал у дома на набережной"

/** A narrow screen at double font scale: the URL, the place and the failed badge share the rows. */
private fun crowdedState(placeName: String) =
  previewSettingsUiState.copy(
    baseUrl = "https://api.anthropic.com/v1/",
    connection = ConnectionUi.Failed(ConnectionFailureUi.Server),
    places =
      listOf(
        Place(
          id = "long-place",
          name = placeName,
          type = PlaceType.Home,
          inventory =
            DefaultInventory.statuses.mapKeys { (equipment, _) ->
              EquipmentRef.BuiltIn(equipment)
            },
        ),
      ),
    carriedCount = 12,
  )

private const val GENERIC_SEED =
  "I want to build full-body strength and endurance. I have some strength training experience " +
    "and can use basic gym equipment. I can train three times a week."

private val longSeed =
  previewSettingsUiState.copy(
    baseUrl = "https://coach.example.com/api/v1/assistant/coach",
    model = "gemini-2-5-pro-preview-with-a-long-model-name",
    seedPreview = GENERIC_SEED,
  )

private val notConfigured =
  previewSettingsUiState.copy(
    baseUrl = "",
    model = "",
    hasKey = false,
    connection = ConnectionUi.Failed(ConnectionFailureUi.NotConfigured),
    seedPreview = "",
    frequency = null,
    themeMode = ThemeModeUi.Dark,
  )

@Composable
private fun ScreenshotContent(
  state: SettingsUiState,
  onMessageShown: () -> Unit = {},
) {
  Surface {
    SettingsContent(
      state,
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      {},
      onMessageShown,
      Modifier.fillMaxSize(),
    )
  }
}
