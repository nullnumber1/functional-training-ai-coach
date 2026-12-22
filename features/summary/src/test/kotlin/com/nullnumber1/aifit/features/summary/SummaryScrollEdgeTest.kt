package com.nullnumber1.aifit.features.summary

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeBottom
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.testing.scrollUnderTopEdge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Map #5: the summary scroll fades into the background above the pinned action at large font.
 *
 * The font scale is set on every test, not on the class: Robolectric reads `fontScale = 1f` on a
 * method as the default and keeps the value of the class.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class SummaryScrollEdgeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(fontScale = 2f)
  fun `scroll edge fades while blocks are below and clears at the end`() {
    render()

    assertTrue(
      "the fade is missing while more blocks are below",
      scrollNode().config.getOrNull(ScrollEdgeFadeBottom) == true,
    )

    compose.onNodeWithTag(SummaryTags.SCROLL, useUnmergedTree = true).performSemanticsAction(
      SemanticsActions.ScrollBy,
    ) { action ->
      assertTrue("the scroll action was rejected", action.invoke(0f, 10_000f))
    }
    compose.waitForIdle()

    assertFalse(
      "the fade stays after scrolling to the end",
      scrollNode().config.getOrNull(ScrollEdgeFadeBottom) == true,
    )
  }

  @Test
  @Config(fontScale = 2f)
  fun `pinned action stays within a quarter of the window`() {
    render()

    val pinned =
      compose.onNodeWithTag(SummaryTags.PINNED, useUnmergedTree = true).fetchSemanticsNode()
    val windowHeight = compose.onRoot().fetchSemanticsNode().size.height.toFloat()

    assertTrue(
      "pinned area takes ${pinned.boundsInRoot.height / windowHeight} of the window",
      pinned.boundsInRoot.height <= windowHeight * 0.25f,
    )
  }

  @Test
  @Config(fontScale = 1f)
  fun `content that reaches no edge has no fade`() {
    render(SummaryUiState(workoutTitle = "Morning strength", effort = 8))

    assertFalse(
      "the fade is applied although nothing scrolls",
      scrollNode().config.getOrNull(ScrollEdgeFadeBottom) == true,
    )
  }

  @Test
  @Config(fontScale = 1f)
  fun `bottom fade meets the pinned action at font scale one`() = checkBottomFade()

  @Test
  @Config(fontScale = 2f)
  fun `bottom fade meets the pinned action at font scale two`() = checkBottomFade()

  /** The scroll viewport ends over the pinned button, which floats on the tonal background. */
  private fun checkBottomFade() {
    render(eightBlocks())
    compose.assertScrollEdgeFade(SummaryTags.SCROLL, SummaryTags.PINNED, FadeEdge.Bottom)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi", fontScale = 1f)
  fun scrolledEnFont1() = captureScrolled("summary_scrolled_en_font_1")

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledEnFont2() = captureScrolled("summary_scrolled_en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 1f)
  fun scrolledRuFont1() = captureScrolled("summary_scrolled_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledRuFont2() = captureScrolled("summary_scrolled_ru_font_2")

  /** Content under the top edge in every background the fade has to end in (#640). */
  private fun captureScrolled(name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          SummaryScreen(
            state = eightBlocks(),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
          )
        }
      }
    }
    val target =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.summary_effort_label)
    compose.scrollUnderTopEdge(SummaryTags.SCROLL) {
      compose.onNodeWithText(target, useUnmergedTree = true).fetchSemanticsNode()
    }
    listOf(
        "light" to ThemeSettings(mode = ThemeMode.Light),
        "dark" to ThemeSettings(mode = ThemeMode.Dark),
        "pure_black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      )
      .forEach { (suffix, theme) ->
        settings.value = theme
        compose.waitForIdle()
        compose.assertScreenLayout()
        compose.assertContrastGuard()
        compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
      }
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun eightBlocks() =
    fourBlocks().copy(blocks = List(8) { BlockSummary("Block ${it + 1}") })

  private fun scrollNode(): SemanticsNode =
    compose.onNodeWithTag(SummaryTags.SCROLL, useUnmergedTree = true).fetchSemanticsNode()

  private fun render(state: SummaryUiState = fourBlocks()) {
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state = state,
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun fourBlocks() =
    SummaryUiState(
      workoutTitle = "Morning strength",
      blocks =
        listOf(
          BlockSummary("Warm-up", BlockRating.Easy, BlockKind.Warmup),
          BlockSummary("Strength", BlockRating.Hard, BlockKind.Strength),
          BlockSummary("Metcon", BlockRating.Ok, BlockKind.Metcon),
          BlockSummary("Mobility", BlockRating.Easy, BlockKind.Mobility),
        ),
      effort = 8,
      howItWent = "Felt strong.",
    )
}
