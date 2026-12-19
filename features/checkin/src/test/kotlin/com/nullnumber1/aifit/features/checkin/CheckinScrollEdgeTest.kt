package com.nullnumber1.aifit.features.checkin

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeBottom
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Map #5: the check-in scroll fades into the background above the pinned action, the wrapped action
 * label stays centered, and the pinned area leaves the content most of the window.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi", fontScale = 2f)
class CheckinScrollEdgeTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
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
  fun `wrapped generate label centers its lines in the pill and stays on the first line`() {
    render()

    val layout = generateLabelLayout()
    assertTrue("the label did not wrap: ${layout.lineCount} line(s)", layout.lineCount >= 2)
    val labelBounds = generateLabelBounds()
    val pill =
      compose.onNodeWithTag(CheckinTags.PINNED, useUnmergedTree = true).fetchSemanticsNode()
    val tolerance = with(compose.density) { 1.dp.toPx() }
    for (line in 0 until layout.lineCount) {
      val left = labelBounds.left + layout.getLineLeft(line)
      val right = labelBounds.left + layout.getLineRight(line)
      val leftGap = left - pill.boundsInRoot.left
      val rightGap = pill.boundsInRoot.right - right
      assertTrue(
        "line $line of the generate label is not centered in the pill: " +
          "left gap $leftGap, right gap $rightGap",
        abs(leftGap - rightGap) <= tolerance,
      )
    }

    val icon =
      compose
        .onNodeWithTag(CheckinTags.GENERATE_ICON, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val firstLineCenter = labelBounds.top + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
    assertTrue(
      "the icon is not on the first line: icon ${icon.center.y}, line $firstLineCenter",
      abs(icon.center.y - firstLineCenter) <= tolerance,
    )
    compose.assertNoMidWordLineBreaks()
  }

  @Test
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
  @Config(qualifiers = "ru-w411dp-h2000dp-xxhdpi")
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

  @Test fun `bottom fade meets the pinned action at font scale two`() = checkBottomFade()

  /** The viewport ends at the pinned bar, whose button floats on the tonal background. */
  private fun checkBottomFade() {
    render(
      CheckinUiState(
        minutes = CheckinUiState.LONG_MINUTES,
        energy = 4,
        soreAreas = BodyArea.entries.toSet(),
        note = LONG_NOTE,
        places = listOf(Place("park", "Заречье", PlaceType.OutdoorPark)),
        selectedPlaceId = "park",
        withPartner = true,
      ),
    )
    compose.assertScrollEdgeFade(CheckinTags.SCROLL, CheckinTags.PINNED, FadeEdge.Bottom)
  }

  private fun scrollNode(): SemanticsNode =
    compose.onNodeWithTag(CheckinTags.SCROLL, useUnmergedTree = true).fetchSemanticsNode()

  private fun generateLabelBounds() = generateLabelNode().boundsInRoot

  private fun generateLabelNode(): SemanticsNode =
    compose
      .onNode(hasText(context.getString(R.string.checkin_generate)), useUnmergedTree = true)
      .fetchSemanticsNode()

  private fun generateLabelLayout(): TextLayoutResult {
    val node = generateLabelNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      "no text layout for the generate label",
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
    )
    return layouts.single()
  }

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
