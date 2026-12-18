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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * While the History header collapses, it draws exactly one readable title, never cut by an edge
 * (#501). M3 cross-fades a title copy in each row and clears the semantics of the inactive one, so
 * only the pixels show whether two copies are drawn: two copies make two separate bands of title
 * pixels, a faded copy has no solid pixels, and a copy cut by its row is shorter than the title at
 * either end of the collapse.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w412dp-h891dp-xxhdpi", fontScale = 2f)
class HistoryTitleCollapseTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `one readable title at every collapse offset on a wide screen`() = assertOneTitle()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `one readable title at every collapse offset on a narrow screen`() = assertOneTitle()

  private fun assertOneTitle() {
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

    val atRest = titleAt(state, 0f, background)
    val collapsed = titleAt(state, 1f, background)
    assertEquals("one title at rest: $atRest", 1, atRest.bands.size)
    assertEquals("one title when collapsed: $collapsed", 1, collapsed.bands.size)
    val shortest = minOf(atRest.bands.single().count(), collapsed.bands.single().count())
    val solid = minOf(atRest.darkest, collapsed.darkest) * SOLID_SHARE

    for (step in 1 until STEPS) {
      val fraction = step.toFloat() / STEPS
      val title = titleAt(state, fraction, background)
      assertEquals(
        "at collapse fraction $fraction one title must be drawn: $title",
        1,
        title.bands.size,
      )
      assertTrue(
        "at collapse fraction $fraction the title is cut: ${title.bands.single().count()} " +
          "pixel rows, the title has $shortest at the shorter end",
        title.bands.single().count() >= shortest * WHOLE_SHARE,
      )
      assertTrue(
        "at collapse fraction $fraction the title is faded: darkest ${title.darkest}, " +
          "at least $solid expected",
        title.darkest >= solid,
      )
    }
  }

  private fun titleAt(state: TopAppBarState, fraction: Float, background: Int): TitleInk {
    compose.runOnIdle { state.heightOffset = state.heightOffsetLimit * fraction }
    val image = compose.onNodeWithTag(HISTORY_TOP_BAR_TAG).captureToImage().asAndroidBitmap()
    val inkRows = (0 until image.height).filter { y -> image.rowDelta(y, background) > 0 }
    val bands = mutableListOf<IntRange>()
    inkRows.forEach { y ->
      val last = bands.lastOrNull()
      if (last != null && y == last.last + 1) bands[bands.lastIndex] = last.first..y
      else bands += y..y
    }
    return TitleInk(bands, inkRows.maxOfOrNull { image.rowDelta(it, background) } ?: 0)
  }

  /** Largest channel difference from [background] in pixel row [y]. */
  private fun Bitmap.rowDelta(y: Int, background: Int): Int =
    (0 until width).maxOf { x ->
      val pixel = getPixel(x, y)
      CHANNEL_SHIFTS.maxOf { shift ->
        abs((pixel shr shift and CHANNEL) - (background shr shift and CHANNEL))
      }
    }

  /** Vertical bands of rows holding title pixels, and the strongest difference in them. */
  private data class TitleInk(val bands: List<IntRange>, val darkest: Int)

  private companion object {
    /** Collapse fractions 0.05, 0.10 … 0.95: strictly between rest and fully collapsed. */
    const val STEPS = 20

    /**
     * The moving title is the large one scaled to the collapsed copy's line height; the two styles
     * place glyphs a little differently in their lines, so its height is compared with a margin.
     */
    const val WHOLE_SHARE = 0.8f

    /** A readable title keeps most of the contrast it has at either end. */
    const val SOLID_SHARE = 0.8f

    const val CHANNEL = 0xFF
    val CHANNEL_SHIFTS = listOf(0, 8, 16)
  }
}
