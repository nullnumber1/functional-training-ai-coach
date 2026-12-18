package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Covers the plan details below the chips in the 180 x 217 dp tall widget cell. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class NextWorkoutWidgetDetailsTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val cell = DpSize(180.dp, 217.dp)
  private val auditTitle = "Тяга, жим лёжа и фермерская прогулка"

  private fun state(title: String = "Morning strength", inProgress: Boolean = false) =
    WidgetState.Next(
      workoutId = "workout-details",
      title = title,
      blockKinds =
        listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      inProgress = inProgress,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  private fun details(state: WidgetState.Next): List<String> =
    listOfNotNull(
      state.estimatedMinutes?.let { context.getString(R.string.widget_planned_minutes, it) },
      if (state.exerciseCount > 0) {
        context.resources.getQuantityString(
          R.plurals.widget_exercise_count,
          state.exerciseCount,
          state.exerciseCount,
        )
      } else {
        null
      },
    )

  private fun metrics(title: String): WidgetMetrics =
    measureWidgetMetrics(
      context = context,
      title = title,
      chipLabel = context.getString(R.string.widget_block_warmup),
      detailSample = details(state()).joinToString(" "),
      progressLabel = context.getString(R.string.widget_in_progress),
      chipFontSp = NARROW_CHIP_FONT_SP,
    )

  private fun layoutFor(state: WidgetState.Next, size: DpSize = cell): NextWorkoutLayout {
    val textMetrics = metrics(state.title)
    return layoutNextWorkout(
      size = size,
      metrics = textMetrics,
      wrappedTitleLines = wrapTitleLines(context, state.title, contentWidth(size)),
      details = details(state),
      hasChips = state.blockKinds.isNotEmpty(),
      inProgress = state.inProgress,
      chipRowHeight = chipRowHeight(textMetrics, narrow = true),
      detailTopPadding = DETAIL_TOP_PADDING_DP,
    )
  }

  @Test
  fun `tall cell at scale one shows the planned duration and exercise count whole`() {
    val layout = layoutFor(state())

    assertEquals(details(state()), layout.details)
  }

  @Test
  @Config(fontScale = 2f)
  fun `scale two budgets from the real title lines and never cuts a detail`() {
    val next = state(title = auditTitle)
    val layout = layoutFor(next)
    val textMetrics = metrics(next.title)
    val chars = charsPerLine(contentWidth(cell), textMetrics.detail.charWidthDp)

    assertTrue(layout.titleLines >= 4, "expected the long title to wrap, got ${layout.titleLines}")
    layout.details.forEach { detail ->
      assertTrue(detail in details(next), "unexpected detail $detail")
      assertEquals(1, detailLineCount(detail, chars), "detail wraps or is cut: $detail")
    }
  }

  @Test
  fun `detail budget grows when the title uses fewer lines`() {
    val metrics = metrics("Morning strength")

    assertTrue(
      detailLineBudget(cell, metrics, 2, 20f, false, DETAIL_TOP_PADDING_DP) >
        detailLineBudget(cell, metrics, 4, 20f, false, DETAIL_TOP_PADDING_DP),
    )
  }

  @Test
  fun `a title that fills a small cell leaves no detail behind`() {
    val layout = layoutFor(state(title = auditTitle), size = DpSize(110.dp, 110.dp))

    assertEquals(emptyList(), layout.details)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `tall Russian widget shows both details as whole texts`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(cell)
    val next = state(title = auditTitle)
    provideComposable { WidgetContent(next) }

    onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo(details(next)[0])).assertExists()
    onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo(details(next)[1])).assertExists()
  }
}
