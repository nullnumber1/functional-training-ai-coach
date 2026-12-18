package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Lays out the widget with real measured text metrics at the sizes the launcher hands to
 * `LocalSize`: the 2x2 cell, the 4x2 cell and the narrow tall cell.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class NextWorkoutWidgetScaleTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val auditTitle = "Тяга, жим лёжа и фермерская прогулка"
  private val twoByTwo = DpSize(180.dp, 217.dp)
  private val fourByTwo = DpSize(360.dp, 217.dp)
  private val narrowTall = DpSize(110.dp, 180.dp)

  private val details: List<String>
    get() =
      listOf(
        context.getString(R.string.widget_planned_minutes, 45),
        context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8),
      )

  private fun layoutFor(size: DpSize, inProgress: Boolean): NextWorkoutLayout {
    val narrow = size.width < wideChipWidth
    val metrics =
      measureWidgetMetrics(
        context = context,
        title = auditTitle,
        chipLabel = context.getString(R.string.widget_block_warmup),
        detailSample = details.joinToString(" "),
        progressLabel = context.getString(R.string.widget_in_progress),
        chipFontSp = if (narrow) NARROW_CHIP_FONT_SP else CHIP_FONT_SP,
      )
    return layoutNextWorkout(
      size = size,
      metrics = metrics,
      wrappedTitleLines = wrapTitleLines(context, auditTitle, contentWidth(size)),
      details = details,
      hasChips = true,
      inProgress = inProgress,
      chipRowHeight = chipRowHeight(metrics, narrow),
      detailTopPadding = DETAIL_TOP_PADDING_DP,
    )
  }

  private fun assertWholePrefix(size: DpSize, inProgress: Boolean = false) {
    val layout = layoutFor(size, inProgress)
    val metrics =
      measureWidgetMetrics(
        context = context,
        title = auditTitle,
        chipLabel = context.getString(R.string.widget_block_warmup),
        detailSample = details.joinToString(" "),
        progressLabel = context.getString(R.string.widget_in_progress),
        chipFontSp = NARROW_CHIP_FONT_SP,
      )
    val chars = charsPerLine(contentWidth(size), metrics.detail.charWidthDp)

    assertTrue(auditTitle.startsWith(layout.title), "not a prefix: ${layout.title}")
    assertTrue(
      layout.title == auditTitle || auditTitle[layout.title.length] == ' ',
      "cut inside a word: ${layout.title}",
    )
    assertFalse(layout.title.last() in ",:;-", "separator at the end: ${layout.title}")
    layout.details.forEach { detail ->
      assertTrue(detail in details, "unexpected detail: $detail")
      assertEquals(1, detailLineCount(detail, chars), "detail wraps or is cut: $detail")
    }
    if (layout.title != auditTitle) {
      assertTrue(
        layout.freeHeightDp < metrics.detail.lineHeightDp + DETAIL_TOP_PADDING_DP,
        "a free line is wasted below a cut title: ${layout.freeHeightDp}",
      )
    }
  }

  @Test
  @Config(fontScale = 1.3f)
  fun `2x2 at scale 1 point 3 keeps a whole prefix and whole details`() =
    assertWholePrefix(twoByTwo)

  @Test
  @Config(fontScale = 1.5f)
  fun `2x2 at scale 1 point 5 keeps a whole prefix and whole details`() =
    assertWholePrefix(twoByTwo)

  @Test
  @Config(fontScale = 1.8f)
  fun `2x2 at scale 1 point 8 keeps a whole prefix and whole details`() =
    assertWholePrefix(twoByTwo)

  @Test
  @Config(fontScale = 1.3f)
  fun `4x2 at scale 1 point 3 keeps a whole prefix and whole details`() =
    assertWholePrefix(fourByTwo)

  @Test
  @Config(fontScale = 1.5f)
  fun `4x2 at scale 1 point 5 keeps a whole prefix and whole details`() =
    assertWholePrefix(fourByTwo)

  @Test
  @Config(fontScale = 1.8f)
  fun `4x2 at scale 1 point 8 keeps a whole prefix and whole details`() =
    assertWholePrefix(fourByTwo)

  @Test
  @Config(fontScale = 2f)
  fun `110x180 at scale 2 in progress keeps a whole prefix and no cut detail`() =
    assertWholePrefix(narrowTall, inProgress = true)

  @Test
  @Config(fontScale = 2f)
  fun `2x2 at scale 2 shows the whole title`() {
    val layout = layoutFor(twoByTwo, inProgress = false)

    assertEquals(auditTitle, layout.title)
  }

  @Test
  @Config(fontScale = 1f)
  fun `2x2 at scale 1 shows the whole title and both details`() {
    val layout = layoutFor(twoByTwo, inProgress = false)

    assertEquals(auditTitle, layout.title)
    assertEquals(details, layout.details)
  }
}
