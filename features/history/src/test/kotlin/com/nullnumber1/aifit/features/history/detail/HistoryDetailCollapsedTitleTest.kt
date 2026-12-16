package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The pinned header of a long workout title stays compact and always fades what it cuts. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class HistoryDetailCollapsedTitleTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `clipped single line fades at its end`() {
    assertEquals(FadeOverflowOrientation.End, collapsedFadeOrientation(true, softWrap = false))
  }

  @Test
  fun `dropped lines fade at the bottom`() {
    assertEquals(FadeOverflowOrientation.Bottom, collapsedFadeOrientation(true, softWrap = true))
  }

  @Test
  fun `title that fits is not faded`() {
    assertEquals(null, collapsedFadeOrientation(false, softWrap = false))
    assertEquals(null, collapsedFadeOrientation(false, softWrap = true))
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1f)
  fun `audit title at normal font on narrow screen`() = checkCollapsed(expectedLines = 1)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `audit title at normal font on wide screen`() = checkCollapsed(expectedLines = 1)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.4f)
  fun `audit title below the large font threshold stays on one line`() = checkCollapsed(1)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.5f)
  fun `audit title at the large font threshold uses two lines without a fade when it fits`() =
    checkCollapsed(2, expectedOverflow = false)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `audit title at double font on narrow screen`() = checkCollapsed(expectedLines = 2)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `audit title at double font on wide screen`() = checkCollapsed(expectedLines = 2)

  private fun checkCollapsed(expectedLines: Int, expectedOverflow: Boolean = true) {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    val date = formatter.full(sampleDetailContent.date)
    compose.setContent {
      AppTheme {
        Surface { HistoryDetailScreen(sampleDetailContent.copy(title = AUDIT_TITLE), {}) }
      }
    }
    compose.waitForIdle()
    collapse()

    val title = compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).fetchSemanticsNode()
    val titleLayout = layout(title)
    assertEquals(expectedLines, titleLayout.lineCount, "collapsed title line count")
    assertEquals(expectedOverflow, titleLayout.hasVisualOverflow, "collapsed title overflow")
    // A one-line title is cut horizontally at the reading edge; a two-line title drops whole
    // lines. Soft wrap is what tells the two apart, since a wrapped title still reports one line.
    assertEquals(
      expectedLines > 1,
      titleLayout.layoutInput.softWrap,
      "collapsed title wraps when it should cut, or cuts when it should wrap",
    )
    if (expectedLines == 1 && expectedOverflow) {
      assertEquals(
        AUDIT_TITLE.length,
        titleLayout.getLineEnd(0, visibleEnd = true),
        "single line must hold the whole title so the edge cuts it sideways",
      )
    }
    assertEquals(
      if (expectedOverflow) true else null,
      title.config.getOrNull(FadedOverflow),
      "collapsed title fade",
    )
    assertEquals(listOf(AUDIT_TITLE), title.config[SemanticsProperties.Text].map { it.text })
    val titleBounds = title.boundsInRoot
    val tolerancePx = with(compose.density) { 1.dp.toPx() }

    val dateNode = compose.onNodeWithText(date).fetchSemanticsNode()
    assertEquals(1, layout(dateNode).lineCount, "date wrapped")
    val dateBounds = dateNode.boundsInRoot
    val bar = compose.onNodeWithTag(DETAIL_TOP_BAR_TAG).fetchSemanticsNode().boundsInRoot
    val spacing = with(compose.density) { AppTheme.spacing.s.toPx() }
    assertTrue(
      dateBounds.top >= titleBounds.bottom - tolerancePx,
      "date starts above the collapsed title",
    )
    assertTrue(
      dateBounds.bottom <= bar.bottom - spacing + tolerancePx,
      "date bottom ${dateBounds.bottom} is closer than spacing.s to bar bottom ${bar.bottom}",
    )
  }

  private fun collapse() {
    compose.onNodeWithText(FOOTER).performScrollTo()
    compose.waitForIdle()
    compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).assertExists()
  }

  private fun layout(node: SemanticsNode): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts))
    return layouts.single()
  }

  private companion object {
    const val AUDIT_TITLE = "Приседания, жим стоя и кузнечные махи"
    const val FOOTER = "Heavy squats, finisher felt fast."
  }
}
