package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The check-in and feedback islands use one leading ShapedIcon anchor per row, the same marker the
 * settings rows use. Every headline starts at one x and its icon sits to its left, at both locales
 * and at double font scale. The icons stay decorative, so a row still reads as one node with its
 * value.
 */
@RunWith(AndroidJUnit4::class)
class HistoryDetailRowAnchorTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h3600dp-xxhdpi", fontScale = 2f)
  fun `English check-in and feedback rows are anchored at double font`() = checkRows()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h3600dp-xxhdpi", fontScale = 2f)
  fun `Russian check-in and feedback rows are anchored at double font`() = checkRows()

  private fun SemanticsNode.collectDescribed(out: MutableList<SemanticsNode>) {
    if (config.getOrNull(SemanticsProperties.ContentDescription) != null) out += this
    children.forEach { it.collectDescribed(out) }
  }

  private fun checkRows() {
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(fullCheckin(), {}) } } }
    compose.waitForIdle()

    val tolerance = with(compose.density) { 1.dp.toPx() }
    val lefts = mutableListOf<Float>()
    rows.forEach { (anchorTag, headlineTag) ->
      val anchor =
        compose.onNodeWithTag(anchorTag, useUnmergedTree = true).assertExists().fetchSemanticsNode()
      val headline =
        compose
          .onNodeWithTag(headlineTag, useUnmergedTree = true)
          .assertExists()
          .fetchSemanticsNode()
      // The tag is on the ShapedIcon box, but a description would live on its inner icon. Walk
      // the whole unmerged subtree so a described glyph fails the guard.
      val described = mutableListOf<SemanticsNode>()
      anchor.collectDescribed(described)
      assertTrue(
        "$anchorTag subtree must be decorative for screen readers: $described",
        described.isEmpty(),
      )
      assertTrue(
        "$anchorTag must sit to the left of its headline",
        anchor.boundsInRoot.right <= headline.boundsInRoot.left + tolerance,
      )
      lefts += headline.boundsInRoot.left
    }
    val first = lefts.first()
    lefts.forEach { left ->
      assertTrue(
        "headlines must share one start x: $lefts",
        abs(left - first) <= tolerance,
      )
    }
    compose.assertNoMidWordLineBreaks()
  }

  private val rows =
    listOf(
      DETAIL_CHECKIN_TIME_ANCHOR_TAG to DETAIL_CHECKIN_TIME_HEADLINE_TAG,
      DETAIL_CHECKIN_ENERGY_ANCHOR_TAG to DETAIL_CHECKIN_ENERGY_HEADLINE_TAG,
      DETAIL_CHECKIN_SORE_ANCHOR_TAG to DETAIL_CHECKIN_SORE_HEADLINE_TAG,
      DETAIL_CHECKIN_NOTE_ANCHOR_TAG to DETAIL_CHECKIN_NOTE_HEADLINE_TAG,
      DETAIL_FEEDBACK_EFFORT_ANCHOR_TAG to DETAIL_FEEDBACK_EFFORT_HEADLINE_TAG,
      DETAIL_FEEDBACK_HOW_ANCHOR_TAG to DETAIL_FEEDBACK_HOW_HEADLINE_TAG,
    )

  /** Time, energy, two sore areas and a note, plus both feedback rows. */
  private fun fullCheckin() =
    sampleDetailContent.copy(
      checkin =
        CheckinUi(
          minutes = 60,
          energy = 4,
          sore = listOf(BodyArea.Shoulders, BodyArea.LowerBack),
          note = "Rack was busy",
        ),
      effort = 7,
      howItWent = "Heavy squats, finisher felt fast.",
    )
}
