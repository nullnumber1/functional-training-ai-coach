package com.nullnumber1.aifit.features.history

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * While the History header collapses, exactly one title is drawn and the large one is not cut by
 * the edge of its shrinking row (#501). M3 cross-fades a title copy in each row and clears the
 * semantics of the inactive one, so only the pixels show whether both copies are drawn.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w412dp-h891dp-xxhdpi", fontScale = 2f)
class HistoryTitleCollapseTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `one uncut title at every collapse offset on a wide screen`() = assertOneUncutTitle()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `one uncut title at every collapse offset on a narrow screen`() = assertOneUncutTitle()

  private fun assertOneUncutTitle() {
    lateinit var state: TopAppBarState
    var background = 0
    compose.setContent {
      AppTheme {
        val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        state = behavior.state
        background = MaterialTheme.colorScheme.surface.toArgb()
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) { HistoryTopBar(behavior) }
      }
    }
    compose.waitForIdle()
    val limit = state.heightOffsetLimit
    assertTrue("the bar must be able to collapse: limit $limit", limit < 0f)

    for (step in 1 until STEPS) {
      val fraction = step.toFloat() / STEPS
      compose.runOnIdle { state.heightOffset = limit * fraction }
      val image = compose.onNodeWithTag(HISTORY_TOP_BAR_TAG).captureToImage().asAndroidBitmap()
      // The expanded row is the bottom of the bar; M3 shrinks it by the rounded height offset.
      val expandedRow = (-limit + state.heightOffset.roundToInt()).roundToInt()
      val edge = image.height - expandedRow
      val collapsedInk = image.inkRows(0, edge, background)
      val expandedInk = image.inkRows(edge, image.height, background)

      assertEquals(
        "at collapse fraction $fraction exactly one row must draw the title: " +
          "collapsed row ink $collapsedInk, expanded row ink $expandedInk",
        1,
        listOf(collapsedInk, expandedInk).count { it > 0 },
      )
      val atEdge = image.maxDelta(edge, (edge + EDGE_ROWS).coerceAtMost(image.height), background)
      assertTrue(
        "at collapse fraction $fraction the large title is cut by its row edge: " +
          "channel delta $atEdge right below the edge",
        atEdge <= MAX_EDGE_DELTA,
      )
    }
  }

  private fun Bitmap.inkRows(from: Int, to: Int, background: Int): Int =
    (from until to).count { y -> (0 until width).any { x -> getPixel(x, y) != background } }

  private fun Bitmap.maxDelta(from: Int, to: Int, background: Int): Int =
    (from until to).maxOfOrNull { y ->
      (0 until width).maxOf { x ->
        val pixel = getPixel(x, y)
        CHANNEL_SHIFTS.maxOf { shift ->
          abs((pixel shr shift and CHANNEL) - (background shr shift and CHANNEL))
        }
      }
    } ?: 0

  private companion object {
    /** Collapse fractions 0.05, 0.10 … 0.95: strictly between rest and fully collapsed. */
    const val STEPS = 20

    /** Pixel rows right below the edge of the expanded row that must hold no solid letter. */
    const val EDGE_ROWS = 2

    /** Largest colour change allowed there; a hard-cut letter changes a channel by over 100. */
    const val MAX_EDGE_DELTA = 24

    const val CHANNEL = 0xFF
    val CHANNEL_SHIFTS = listOf(0, 8, 16)
  }
}
