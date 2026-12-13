package com.nullnumber1.aifit.features.workout.log

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Sets of one exercise are one segmented island, with a tight inner gap and a wider group gap. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SetLogTableSegmentsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `rows of one exercise keep a tight gap and groups keep a wider gap`() {
    render()
    val gaps = compose.rowGaps()
    assertEquals(4, gaps.size)
    val inner = with(compose.density) { AppTheme.spacing.xxs.toPx() }
    val group = with(compose.density) { AppTheme.spacing.m.toPx() }
    listOf(0, 1, 3).forEach { index ->
      assertTrue(abs(gaps[index] - inner) < 1f, "inner gap $index was ${gaps[index]}px")
    }
    assertTrue(gaps[2] > group, "group gap was ${gaps[2]}px, below ${group}px")
  }

  @Test
  fun `run rows form a segmented group with the same tight gap`() {
    compose.setContent {
      AppTheme {
        Surface {
          SetLogTable(
            listOf(
              SetRowUi(0, 0, "Outdoor run", null, null, null, null, true, isRun = true),
              SetRowUi(0, 1, "Outdoor run", null, null, null, null, false, isRun = true),
            ),
            onTap = {},
            onLongPress = {},
          )
        }
      }
    }
    compose.waitForIdle()
    val gaps = compose.rowGaps()
    val inner = with(compose.density) { AppTheme.spacing.xxs.toPx() }
    assertEquals(1, gaps.size)
    assertTrue(abs(gaps.single() - inner) < 1f, "run row gap was ${gaps.single()}px")
  }

  @Test
  fun `outer corners of a group are clipped while the row keeps its fill`() {
    val scheme = paletteColorScheme(AppPalette.Classic, dark = false)
    val container = scheme.primaryContainer
    val doneFill = scheme.secondaryContainer
    val plainFill = scheme.surface
    compose.setContent {
      MaterialTheme(colorScheme = scheme) {
        Surface(color = container) { SetLogTable(rows(), onTap = {}, onLongPress = {}) }
      }
    }
    compose.waitForIdle()
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val first = compose.rows()[0].fetchSemanticsNode().boundsInRoot
    val last = compose.rows()[2].fetchSemanticsNode().boundsInRoot
    // boundsInRoot is already in pixels.
    val x = first.left.roundToInt() + 1
    assertEquals(container, Color(bitmap.getPixel(x, first.top.roundToInt() + 1)))
    assertEquals(container, Color(bitmap.getPixel(x, last.bottom.roundToInt() - 1)))
    assertEquals(doneFill, Color(bitmap.getPixel(x, ((first.top + first.bottom) / 2).roundToInt())))
    assertEquals(plainFill, Color(bitmap.getPixel(x, ((last.top + last.bottom) / 2).roundToInt())))
  }

  private fun render() {
    compose.setContent { AppTheme { Surface { SetLogTable(rows(), {}, {}) } } }
    compose.waitForIdle()
  }

  private fun ComposeTestRule.rows() =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))

  private fun ComposeTestRule.rowGaps(): List<Float> =
    rows()
      .fetchSemanticsNodes()
      .sortedBy { it.config[SemanticsProperties.CollectionItemInfo].rowIndex }
      .zipWithNext { first, second -> second.boundsInRoot.top - first.boundsInRoot.bottom }

  private fun rows() =
    listOf(
      SetRowUi(0, 0, "Back squat", 60.0, 5, 60.0, 5, true),
      SetRowUi(0, 1, "Back squat", 60.0, 5, 62.5, 5, true),
      SetRowUi(0, 2, "Back squat", 60.0, 5, null, null, false),
      SetRowUi(1, 0, "Push-up", null, 12, null, 12, true),
      SetRowUi(1, 1, "Push-up", null, 12, null, null, false),
    )
}
