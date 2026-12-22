package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.testing.assertFadeBandsOnWholePixels
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The scroll-edge fade on the pixel grid of a Pixel 7 (density 2.625), where the 24 dp fade is 63
 * px high and its middle falls on half a pixel (#662).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h914dp-420dpi")
class FadeBandEdgeTest {

  @get:Rule val compose = createComposeRule()

  /** Edges of the viewport in window pixels. */
  private var viewportTop = 0f
  private var viewportBottom = 0f

  @Test
  fun `top fade bands end on whole pixels`() {
    render(fromTop = true)
    compose.assertFadeBandsOnWholePixels()
  }

  @Test
  fun `bottom fade bands end on whole pixels`() {
    render(fromTop = false)
    compose.assertFadeBandsOnWholePixels()
  }

  @Test
  fun `top fade bands end on whole pixels when the viewport does not`() {
    render(fromTop = true, shift = 0.6f)
    compose.assertFadeBandsOnWholePixels()
  }

  @Test
  fun `bottom fade bands end on whole pixels when the viewport does not`() {
    render(fromTop = false, shift = 0.4f)
    compose.assertFadeBandsOnWholePixels()
  }

  @Test
  fun `no content shows in the row a viewport top covers partly`() {
    render(fromTop = true, shift = 0.6f)
    val row = floor(viewportTop).toInt()
    assertRowsMatch(row - 1..row + 1)
  }

  @Test
  fun `no content shows in the row a viewport bottom covers partly`() {
    render(fromTop = false, shift = 0.4f)
    val row = ceil(viewportBottom).toInt() - 1
    assertRowsMatch(row - 1..row + 1)
  }

  @Test
  fun `a fade over the bare background leaves no line in it`() {
    render(fromTop = true, content = Color.Transparent)
    val top = viewportTop.toInt()
    assertRowsMatch(top - 1..top + FADE_PX + 1)
  }

  /** Neighbouring rows of the background differ by at most two per channel in every column. */
  private fun assertRowsMatch(rows: IntRange) {
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val broken =
      rows.zipWithNext().mapNotNull { (first, second) ->
        val worst =
          (0 until bitmap.width).maxOf { x ->
            channelDelta(bitmap.getPixel(x, first), bitmap.getPixel(x, second))
          }
        if (worst > CHANNEL_TOLERANCE) "rows $first and $second differ by $worst" else null
      }
    assertTrue(broken.isEmpty(), broken.joinToString())
  }

  private fun channelDelta(first: Int, second: Int): Int =
    listOf(16, 8, 0).maxOf { abs((first shr it and 0xFF) - (second shr it and 0xFF)) }

  private fun render(fromTop: Boolean, shift: Float = 0f, content: Color = Color(0xFF102030)) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) { FadeScreen(fromTop, shift, content) }
    }
    compose.waitForIdle()
  }

  @Composable
  private fun FadeScreen(fromTop: Boolean, shift: Float, content: Color) {
    val painter = rememberTonalBackgroundPainter()
    var geometry by remember { mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero)) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    TonalBackground(Modifier.fillMaxSize(), onGeometry = { geometry = it }) {
      Box(
        Modifier.padding(top = 80.dp)
          .fillMaxWidth()
          .height(200.dp)
          .graphicsLayer { translationY = shift }
          .onGloballyPositioned {
            origin = it.positionInWindow()
            viewportTop = origin.y
            viewportBottom = origin.y + it.size.height
          }
          .fadeOverflowToBackground(
            true,
            painter,
            geometry.size,
            origin - geometry.origin,
            fromTop = fromTop,
          ),
      ) {
        Box(Modifier.fillMaxSize().background(content))
      }
    }
  }

  private companion object {
    const val CHANNEL_TOLERANCE = 2

    /** 24 dp at density 2.625. */
    const val FADE_PX = 63
  }
}
