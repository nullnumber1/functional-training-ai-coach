package com.nullnumber1.aifit.features.checkin

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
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
 * Map #5: the check-in scroll fades into the background above the pinned action, and the pinned
 * area leaves the content most of the window. [CheckinGenerateLabelTest] covers the action label.
 *
 * The font scale is set on every test, not on the class: Robolectric reads `fontScale = 1f` on a
 * method as the default and keeps the value of the class.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class CheckinScrollEdgeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(fontScale = 2f)
  fun `scroll edge fades while sections are below and clears at the end`() {
    render()

    assertTrue(
      "the fade is missing while more sections are below",
      scrollNode().config.getOrNull(ScrollEdgeFadeBottom) == true,
    )

    val range = scrollNode().config[SemanticsProperties.VerticalScrollAxisRange]
    val remaining = range.maxValue() - range.value()
    assertTrue("the test needs content below the fold: $range", remaining > 0f)
    compose.onNodeWithTag(CheckinTags.SCROLL, useUnmergedTree = true).performSemanticsAction(
      SemanticsActions.ScrollBy,
    ) { action ->
      assertTrue("the scroll action was rejected", action.invoke(0f, remaining))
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
      compose.onNodeWithTag(CheckinTags.PINNED, useUnmergedTree = true).fetchSemanticsNode()
    val windowHeight = compose.onRoot().fetchSemanticsNode().size.height.toFloat()

    assertTrue(
      "pinned area takes ${pinned.boundsInRoot.height / windowHeight} of the window",
      pinned.boundsInRoot.height <= windowHeight * 0.25f,
    )
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h2000dp-xxhdpi", fontScale = 2f)
  fun `content that reaches no edge has no fade`() {
    render()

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

  /** The viewport ends at the pinned bar, whose button floats on the tonal background. */
  private fun checkBottomFade() {
    render(longContent())
    compose.assertScrollEdgeFade(CheckinTags.SCROLL, CheckinTags.PINNED, FadeEdge.Bottom)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi", fontScale = 1f)
  fun scrolledEnFont1() = captureScrolled("checkin_scrolled_en_font_1")

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledEnFont2() = captureScrolled("checkin_scrolled_en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 1f)
  fun scrolledRuFont1() = captureScrolled("checkin_scrolled_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledRuFont2() = captureScrolled("checkin_scrolled_ru_font_2")

  /** Content under the top edge in every background the fade has to end in (#640). */
  private fun captureScrolled(name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          CheckinScreen(
            state = capturedContent(),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
          )
        }
      }
    }
    val target =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.checkin_place_label)
    compose.scrollUnderTopEdge(CheckinTags.SCROLL) {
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

  /**
   * No selected chip reaches the bottom fade: its light label ends in the light background, which
   * the contrast guard cannot tell from an unreadable text.
   */
  private fun capturedContent() = longContent().copy(withPartner = false, soreAreas = emptySet())

  private fun longContent() =
    CheckinUiState(
      minutes = CheckinUiState.LONG_MINUTES,
      energy = 4,
      soreAreas = BodyArea.entries.toSet(),
      note = LONG_NOTE,
      places = listOf(Place("park", "Заречье", PlaceType.OutdoorPark)),
      selectedPlaceId = "park",
      withPartner = true,
    )

  private fun scrollNode(): SemanticsNode =
    compose.onNodeWithTag(CheckinTags.SCROLL, useUnmergedTree = true).fetchSemanticsNode()

  private fun render(
    state: CheckinUiState =
      CheckinUiState(
        minutes = CheckinUiState.LONG_MINUTES,
        energy = 4,
        soreAreas = setOf(BodyArea.LowerBack, BodyArea.Neck),
        note = "Rack is busy",
        withPartner = true,
      ),
  ) {
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = state,
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
            onTogglePartner = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    /** Longer than the viewport at font scale one: several wrapped lines in the note field. */
    const val LONG_NOTE =
      "Today the rack was busy, so I warmed up on the bike and then worked through every set " +
        "with a short rest. The last round felt heavy, the form stayed clean, and the shoulder " +
        "that was sore last week did not complain at all."
  }
}
