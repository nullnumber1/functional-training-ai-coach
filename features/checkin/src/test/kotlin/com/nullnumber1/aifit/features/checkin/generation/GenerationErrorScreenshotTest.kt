package com.nullnumber1.aifit.features.checkin.generation

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.checkin.R
import kotlin.test.assertFailsWith
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class GenerationErrorScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun notConfigured() =
    capture(GenerationErrorKind.NotConfigured, "generation_error_not_configured_light")

  @Test fun offline() = capture(GenerationErrorKind.Offline, "generation_error_offline_light")

  @Test fun timeout() = capture(GenerationErrorKind.Timeout, "generation_error_timeout_light")

  @Test
  fun unauthorized() =
    capture(GenerationErrorKind.Unauthorized, "generation_error_unauthorized_light")

  @Test
  fun rateLimited() =
    capture(GenerationErrorKind.RateLimited, "generation_error_rate_limited_light")

  @Test fun rejected() = capture(GenerationErrorKind.Rejected, "generation_error_rejected_light")

  @Test fun server() = capture(GenerationErrorKind.Server, "generation_error_server_light")

  @Test
  fun invalidAnswer() =
    capture(GenerationErrorKind.InvalidAnswer, "generation_error_invalid_answer_light")

  @Test
  fun `catalog refusal shows its own message and the settings action`() {
    compose.setContent {
      AppTheme {
        Surface {
          GenerationError(
            kind = GenerationErrorKind.CatalogUnavailable,
            onRetry = {},
            onOpenSettings = {},
          )
        }
      }
    }

    compose.onNodeWithText(label(R.string.today_error_catalog_unavailable)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.today_settings)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.today_retry)).assertDoesNotExist()
  }

  @Test fun secondaryLight() = captureSecondary(ThemeMode.Light, "generation_error_secondary_light")

  @Test fun secondaryDark() = captureSecondary(ThemeMode.Dark, "generation_error_secondary_dark")

  @Test
  @Config(fontScale = 2f)
  fun secondaryLargeFontLight() =
    captureSecondary(ThemeMode.Light, "generation_error_secondary_font_2_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun secondaryRussian() = captureSecondary(ThemeMode.Light, "generation_error_secondary_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun secondaryRussianLargeFont() =
    captureSecondary(ThemeMode.Light, "generation_error_secondary_ru_font_2")

  @Test
  @Config(fontScale = 2f)
  fun secondaryLargeFontDark() =
    captureSecondary(ThemeMode.Dark, "generation_error_secondary_font_2_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun secondaryRussianDark() =
    captureSecondary(ThemeMode.Dark, "generation_error_secondary_ru_font_1_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun secondaryRussianLargeFontDark() =
    captureSecondary(ThemeMode.Dark, "generation_error_secondary_ru_font_2_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `secondary action fits both axes at double russian font`() {
    renderSecondary(ThemeMode.Light)
    val screen = compose.onRoot().fetchSemanticsNode().size
    listOf(
        label(R.string.today_error_title),
        label(R.string.today_error_rate_limited),
        label(R.string.today_retry),
        label(R.string.checkin_edit_form),
      )
      .forEachIndexed { index, text ->
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        // Button labels report hasVisualOverflow on sub-pixel rounding at 2f (see
        // EditSheetsScreenshotTest); their intrinsic width is the reliable clipping check.
        if (index < 2) {
          val layout = textLayout(node)
          assertFalse(
            "${node.config[SemanticsProperties.Text]} overflows horizontally",
            layout.hasVisualOverflow,
          )
          assertFalse(
            "${node.config[SemanticsProperties.Text]} overflows vertically",
            layout.didOverflowHeight,
          )
        } else {
          assertButtonFits(node)
        }
        val bounds = node.boundsInRoot
        assertTrue("$text is clipped by the screen: $bounds", bounds.left >= 0f)
        assertTrue("$text is clipped by the screen: $bounds", bounds.right <= screen.width)
        assertTrue("$text is clipped by the screen: $bounds", bounds.top >= 0f)
        assertTrue("$text is clipped by the screen: $bounds", bounds.bottom <= screen.height)
      }
    val primary =
      compose
        .onNodeWithText(label(R.string.today_retry), useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val secondary =
      compose
        .onNodeWithText(label(R.string.checkin_edit_form), useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val gap = with(compose.density) { AppTheme.spacing.s.toPx() }
    assertTrue(
      "actions are too close: primary=$primary secondary=$secondary",
      secondary.top - primary.bottom >= gap,
    )
  }

  @Test
  @Config(fontScale = 2f)
  fun `a clipped label fails the same layout check`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.height(1.dp)) {
            Text(text = "A synthetic label long enough to need more than one pixel")
          }
        }
      }
    }
    val node =
      compose
        .onNodeWithText("A synthetic label long enough to need more than one pixel")
        .fetchSemanticsNode()
    assertFailsWith<AssertionError> { assertNoOverflow(node) }
  }

  private fun capture(kind: GenerationErrorKind, name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(theme.value) {
        Surface { GenerationError(kind = kind, onRetry = {}, onOpenSettings = {}) }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun captureSecondary(mode: ThemeMode, name: String) {
    val theme = renderSecondary(mode)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun renderSecondary(mode: ThemeMode): MutableState<ThemeSettings> {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          GenerationError(
            kind = GenerationErrorKind.RateLimited,
            onRetry = {},
            onOpenSettings = {},
            secondaryLabel = label(R.string.checkin_edit_form),
            onSecondaryAction = {},
          )
        }
      }
    }
    return theme
  }

  private fun assertNoOverflow(node: SemanticsNode) {
    val layout = textLayout(node)
    assertFalse(
      "${node.config[SemanticsProperties.Text]} overflows horizontally",
      layout.hasVisualOverflow,
    )
    assertFalse(
      "${node.config[SemanticsProperties.Text]} overflows vertically",
      layout.didOverflowHeight,
    )
  }

  private fun assertButtonFits(node: SemanticsNode) {
    val layout = textLayout(node)
    assertFalse(
      "${node.config[SemanticsProperties.Text]} overflows vertically",
      layout.didOverflowHeight,
    )
    assertTrue(
      "${node.config[SemanticsProperties.Text]} is wider than its layout: " +
        "${layout.multiParagraph.intrinsics.maxIntrinsicWidth} in ${layout.size}",
      layout.multiParagraph.intrinsics.maxIntrinsicWidth <= layout.size.width + 0.5f,
    )
  }

  private fun textLayout(node: SemanticsNode): TextLayoutResult {
    val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult])
    val results = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(action.action)(results))
    return results.single()
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}
