package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.LocalDate
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The collapsed header must not pin a quarter of the screen at the largest accessibility font. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
class HistoryDetailCollapsedTitleTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `long title wraps when expanded but stops at two lines when collapsed`() {
    setContent()
    val expanded = layout(DETAIL_TITLE_EXPANDED)
    assertTrue(!expanded.hasVisualOverflow, "expanded title is truncated")

    collapse()
    val collapsed = layout(DETAIL_TITLE_COLLAPSED)
    assertTrue(collapsed.lineCount <= 2, "collapsed title has ${collapsed.lineCount} lines")
    assertTrue(collapsed.lineCount < expanded.lineCount, "collapsed title did not shrink")
    assertTrue(collapsed.hasVisualOverflow, "collapsed title is not truncated")
  }

  @Test
  fun `collapsed title keeps the full text for screen readers`() {
    setContent()
    collapse()

    val node = compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).fetchSemanticsNode()
    assertEquals(listOf(LONG_TITLE), node.config[SemanticsProperties.Text].map { it.text })
  }

  @Test
  fun `pinned header fits two title lines and the date`() {
    setContent()
    collapse()

    val titleHeight =
      compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).fetchSemanticsNode().boundsInRoot.height
    val dateHeight = compose.onNodeWithText(DATE).fetchSemanticsNode().boundsInRoot.height
    val barHeight =
      compose.onNodeWithTag(DETAIL_TOP_BAR_TAG).fetchSemanticsNode().boundsInRoot.height
    val tolerance = with(compose.density) { 8.dp.toPx() }

    assertTrue(
      barHeight <= titleHeight + dateHeight + tolerance,
      "pinned header ${barHeight}px exceeds two title lines (${titleHeight}px) " +
        "plus the date (${dateHeight}px)",
    )
  }

  private fun setContent() {
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(longTitleDetail(), {}) } } }
    compose.waitForIdle()
  }

  private fun collapse() {
    compose.onNodeWithText(FOOTER).performScrollTo()
    compose.waitForIdle()
    compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).assertExists()
  }

  private fun layout(tag: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    val node = compose.onNodeWithTag(tag).fetchSemanticsNode()
    assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts))
    return layouts.single()
  }

  private companion object {
    const val LONG_TITLE =
      "Push, Row and Jump: Upper Horizontal Focus with a Long Mobility Finisher"
    const val FOOTER = "Heavy squats, finisher felt fast."
    val DATE = AppDateFormatter(Locale.ENGLISH).full(LocalDate.of(2026, 12, 28))

    fun longTitleDetail() = sampleDetailContent.copy(title = LONG_TITLE)
  }
}
