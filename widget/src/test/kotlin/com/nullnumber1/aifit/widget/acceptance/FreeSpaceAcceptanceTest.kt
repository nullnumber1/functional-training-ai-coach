package com.nullnumber1.aifit.widget.acceptance

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.SizeMode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.widget.ACTION_ICON_ONLY_HEIGHT_DP
import com.nullnumber1.aifit.widget.RenderedWidget
import com.nullnumber1.aifit.widget.WIDGET_PADDING_DP
import com.nullnumber1.aifit.widget.WidgetState
import com.nullnumber1.aifit.widget.measuredDetailLineDp
import com.nullnumber1.aifit.widget.renderInCell
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val TOLERANCE_DP = 1f

/** Acceptance tests of #671: the harness measures the free space below the real content. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class FreeSpaceAcceptanceTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun `the check rejects a widget with room for one more detail line`() {
    val rendered = renderWithFreeSpace()

    assertTrue(
      rendered.emptyBelowLastDp >= measuredDetailLineDp(context),
      "the check accepts the wasted space: ${rendered.emptyBelowLastDp}dp",
    )
  }

  @Test
  fun `the free space starts at the bottom of the lowest text`() {
    val rendered = renderWithFreeSpace()
    val expected = rendered.belowLastTextDp(tallCell)

    assertTrue(
      abs(rendered.emptyBelowLastDp - expected) <= TOLERANCE_DP,
      "measured ${rendered.emptyBelowLastDp}dp, expected ${expected}dp",
    )
  }

  @Test
  @Config(fontScale = 2f)
  fun `the icon of the action button counts as content`() {
    val rendered = renderInCell(context, workout, actionCell)
    val belowText = rendered.belowLastTextDp(actionCell)
    assertTrue(
      belowText >= ACTION_ICON_ONLY_HEIGHT_DP - TOLERANCE_DP,
      "setup: an action without text lies below the last text: ${belowText}dp",
    )

    assertTrue(
      rendered.emptyBelowLastDp >= -TOLERANCE_DP,
      "the touch layer still counts: ${rendered.emptyBelowLastDp}dp",
    )
    assertTrue(
      rendered.emptyBelowLastDp < belowText / 2,
      "the icon does not count: ${rendered.emptyBelowLastDp}dp of ${belowText}dp",
    )
  }

  private val tallCell = DpSize(180.dp, 400.dp)
  private val actionCell = DpSize(360.dp, 400.dp)

  private val workout =
    WidgetState.Next(
      workoutId = "synthetic-widget",
      title = "Тяга и жим",
      blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength),
      inProgress = false,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  /** The content is laid out for a small bucket, so the lower half of the cell stays empty. */
  private fun renderWithFreeSpace(): RenderedWidget =
    renderInCell(
      context,
      workout,
      tallCell,
      sizeMode = SizeMode.Responsive(setOf(DpSize(150.dp, 180.dp))),
    )

  /** The same distance, taken from the text views alone. */
  private fun RenderedWidget.belowLastTextDp(cell: DpSize): Float {
    val density = context.resources.displayMetrics.density
    return cell.height.value - WIDGET_PADDING_DP - texts.maxOf { it.bottom } / density
  }
}
