package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.sheet.ApiKeySheetContent
import com.nullnumber1.aifit.features.settings.sheet.SeedSheetContent
import com.nullnumber1.aifit.features.settings.sheet.TokenBudgetSheetContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
class SettingsRussianScreenshotTest {

  @get:Rule val compose = createComposeRule()
  private val fontScale = mutableStateOf(1f)
  private val themeSettings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test
  fun `settings screen`() =
    capture(
      "settings_ru",
      { SettingsScreen() },
      label(R.string.settings_title),
      label(R.string.settings_coach),
      label(R.string.settings_base_url),
      label(R.string.settings_budget),
      label(R.string.settings_connected),
      // A faded seed and the badge's stale semantics layout are excluded; every other text node,
      // including the base URL and the model, must fit its own layout.
      ignored = setOf(previewSettingsUiState.seedPreview, label(R.string.settings_connected)),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `api key sheet`() =
    capture(
      "settings_ru_api_key",
      { ApiKeySheet() },
      label(R.string.settings_sheet_api_key_title),
      label(R.string.settings_sheet_save),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `budget sheet`() =
    capture(
      "settings_ru_budget",
      { BudgetSheet() },
      label(R.string.settings_sheet_token_budget_title),
      quantity(R.plurals.settings_sheet_tokens, 16_000),
      label(R.string.settings_sheet_save),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `seed sheet`() =
    capture(
      "settings_ru_seed",
      { SeedSheet() },
      label(R.string.settings_sheet_seed_title),
      label(R.string.settings_sheet_seed_label),
      label(R.string.settings_sheet_save),
      notCut = label(R.string.settings_sheet_seed_label),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `speech section`() =
    capture(
      "settings_ru_speech",
      { SpeechRu() },
      label(R.string.settings_speech),
      label(CoreUiR.string.speech_model_downloading),
      label(R.string.settings_speech_cancel),
    )

  @Composable
  private fun ApiKeySheet() = ApiKeySheetContent("synthetic-key", false, {}, {}, {}, null)

  @Composable private fun BudgetSheet() = TokenBudgetSheetContent(16_000, {}, {})

  @Composable private fun SeedSheet() = SeedSheetContent("I train three times a week.", {}, {})

  @Composable
  private fun SpeechRu() =
    SpeechSection(
      SpeechModelUi.Downloading(45_000_000L, SpeechModel.GigaAmV4.totalBytes),
      {},
      {},
      {},
      {},
      {},
    )

  /** Captures both scales; at scale 2 every text stays inside its layout and the screen. */
  private fun capture(
    name: String,
    content: @Composable () -> Unit,
    vararg texts: String,
    ignored: Set<String> = emptySet(),
    notCut: String? = null,
  ) {
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale.value)) {
        AppTheme(themeSettings.value) { Surface { content() } }
      }
    }
    listOf(1f, 2f).forEach { scale ->
      fontScale.value = scale
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_font_${scale.toInt()}.png")
      compose.assertContrastGuardAcrossThemes(themeSettings)
      if (scale == 2f) {
        compose.assertNoMidWordLineBreaks()
        texts.forEach(::assertInsideScreen)
        notCut?.let(::assertNotCut)
        assertTextsFit(ignored)
      }
    }
  }

  /**
   * A text laid out with ellipsis keeps its node inside the screen, so compare its intrinsic width.
   */
  private fun assertNotCut(text: String) {
    compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
      val action =
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return@forEach
      val layouts = mutableListOf<TextLayoutResult>()
      assertTrue("$text did not lay out", action(layouts))
      val layout = layouts.first()
      assertTrue(
        "$text is cut: ${layout.multiParagraph.intrinsics.maxIntrinsicWidth} in ${layout.size}",
        layout.multiParagraph.intrinsics.maxIntrinsicWidth <= layout.size.width + CLIP_TOLERANCE,
      )
    }
  }

  /** Every visible text node: a fixed-height clipping parent still reports visual overflow. */
  private fun assertTextsFit(ignored: Set<String>) {
    compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().textNodes().forEach { node ->
      val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: return@forEach
      if (text.isBlank() || text in ignored) return@forEach
      val action =
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return@forEach
      val layouts = mutableListOf<TextLayoutResult>()
      assertTrue("$text did not lay out", action(layouts))
      val layout = layouts.firstOrNull() ?: return@forEach
      // Compose reports hasVisualOverflow for a line whose bottom equals the layout height, so
      // compare the last line with the actual layout bounds: this catches clipping by any parent.
      assertFalse("$text is clipped: $text", clipped(layout))
      if (text.length <= SINGLE_LINE_LENGTH && text.none { it.isWhitespace() }) {
        assertEquals("$text wrapped", 1, layout.lineCount)
      }
    }
  }

  private fun clipped(layout: TextLayoutResult): Boolean {
    val last = layout.lineCount - 1
    return layout.getLineRight(last) > layout.size.width + CLIP_TOLERANCE ||
      layout.getLineBottom(last) > layout.size.height + CLIP_TOLERANCE
  }

  private fun SemanticsNode.textNodes(): List<SemanticsNode> =
    listOf(this) + children.flatMap { it.textNodes() }

  private fun assertInsideScreen(text: String) {
    val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true)
    val count = nodes.fetchSemanticsNodes().size
    assertTrue("$text is not displayed", count > 0)
    val screen = compose.onRoot().fetchSemanticsNode().size
    repeat(count) { index ->
      val bounds = nodes[index].fetchSemanticsNode().boundsInRoot
      val width = screen.width.toFloat()
      val height = screen.height.toFloat()
      assertTrue(
        "$text is clipped horizontally: $bounds",
        bounds.left >= 0f && bounds.right <= width,
      )
      assertTrue(
        "$text is clipped vertically: $bounds",
        bounds.top >= 0f && bounds.bottom <= height,
      )
    }
  }

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private fun quantity(id: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(id, count, count)

  private companion object {
    const val SINGLE_LINE_LENGTH = 12
    const val CLIP_TOLERANCE = 0.5f
  }
}
