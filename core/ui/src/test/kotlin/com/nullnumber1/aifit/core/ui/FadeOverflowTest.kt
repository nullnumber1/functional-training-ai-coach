package com.nullnumber1.aifit.core.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val LONG_SEED =
  "I have some strength training experience and can train three times a week"
private const val SHORT_SEED = "45 minutes"
private const val UNBREAKABLE_TAIL = "Short words here today averyveryverylongwordthatdoesnotfit"

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FadeOverflowTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `long single line fades at the end without an ellipsis`() {
    render(LONG_SEED)
    val layout = textLayout(LONG_SEED)
    assertTrue(layout.hasVisualOverflow, "the seed must really be clipped")
    val text =
      compose
        .onNodeWithText(LONG_SEED, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsProperties.Text]
    assertFalse("…" in text.first().text || "..." in text.first().text)
    val core = inkAt(LONG_SEED, coreBand(LONG_SEED))
    val end = inkAt(LONG_SEED, endBand(LONG_SEED))
    assertTrue(core < 400, "the seed before the fade must be fully inked, ink=$core")
    assertTrue(end > core + 80, "the end of the seed must fade, ink=$end core=$core")
    compose.onRoot().captureRoboImage("src/test/screenshots/island_row_fade_long_light.png")
  }

  @Test
  fun `single line is clipped by width so the fade lands on ink`() {
    render(UNBREAKABLE_TAIL)
    val layout = textLayout(UNBREAKABLE_TAIL)
    assertTrue(layout.hasVisualOverflow, "the tail must really be clipped")
    // A word-boundary break leaves the fade band empty and hides the clipping.
    assertEquals(UNBREAKABLE_TAIL.length, layout.getLineEnd(0, visibleEnd = true))
    val core = inkAt(UNBREAKABLE_TAIL, coreBand(UNBREAKABLE_TAIL))
    val end = inkAt(UNBREAKABLE_TAIL, endBand(UNBREAKABLE_TAIL))
    assertTrue(core < 400, "the last visible word must reach the fade band, ink=$core")
    assertTrue(end > core + 80, "the end of the word must fade, ink=$end core=$core")
  }

  @Test
  fun `short line keeps its end opaque`() {
    render(SHORT_SEED)
    assertFalse(textLayout(SHORT_SEED).hasVisualOverflow)
    val core = inkAt(SHORT_SEED, coreBand(SHORT_SEED))
    val end = inkAt(SHORT_SEED, endBand(SHORT_SEED))
    assertEquals(core, end, "a fitting seed must not fade")
  }

  @Test
  fun `right to left line fades at the reading end`() {
    render(LONG_SEED, LayoutDirection.Rtl)
    assertTrue(textLayout(LONG_SEED).hasVisualOverflow)
    val core = inkAt(LONG_SEED, rtlCoreBand())
    val end = inkAt(LONG_SEED, rtlEndBand())
    assertTrue(end > core + 80, "the RTL end must fade, ink=$end core=$core")
  }

  @Test
  fun `top edge fades into the painted background and not the one behind it`() {
    val behind = Color(0xFFF0A040)
    val painted = Color(0xFF40A0F0)
    val content = Color(0xFF102030)
    compose.setContent {
      AppTheme {
        Surface {
          val background = TonalBackgroundPainter(painted, true, emptyList())
          Box(Modifier.fillMaxSize().background(behind)) {
            Box(
              Modifier.fillMaxWidth()
                .height(200.dp)
                .fadeOverflowToBackground(
                  true,
                  background,
                  Size(1200f, 1200f),
                  Offset.Zero,
                  fromTop = true,
                ),
            ) {
              Box(Modifier.fillMaxSize().background(content))
            }
          }
        }
      }
    }
    compose.waitForIdle()
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val bottom = with(compose.density) { 200.dp.toPx().toInt() } - 2
    assertColor(bitmap, x = 20, y = 0, expected = painted, "top of the viewport stays faded")
    assertColor(
      bitmap,
      x = 20,
      y = bottom,
      expected = content,
      "bottom of the viewport stays opaque",
    )
    val middle = Color(bitmap.getPixel(20, fadePx() / 2))
    val step = 20f / 255f
    assertTrue(
      middle.blue > content.blue + step && middle.blue < painted.blue - step,
      "mid fade lifts ink towards the painted background, blue=${middle.blue}",
    )
  }

  @Test
  fun `scroll edge fades into the painted background and not the one behind it`() {
    val behind = Color(0xFFF0A040)
    val painted = Color(0xFF40A0F0)
    val content = Color(0xFF102030)
    compose.setContent {
      AppTheme {
        Surface {
          val background = TonalBackgroundPainter(painted, true, emptyList())
          Box(Modifier.fillMaxSize().background(behind)) {
            Box(
              Modifier.fillMaxWidth()
                .height(200.dp)
                .fadeOverflowToBackground(
                  true,
                  background,
                  Size(1200f, 1200f),
                  Offset.Zero,
                ),
            ) {
              Box(Modifier.fillMaxSize().background(content))
            }
          }
        }
      }
    }
    compose.waitForIdle()
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val bottom = with(compose.density) { 200.dp.toPx().toInt() } - 2
    assertColor(bitmap, x = 20, y = 20, expected = content, "top of the viewport stays opaque")
    assertColor(
      bitmap,
      x = 20,
      y = bottom,
      expected = painted,
      "bottom of the viewport fades into the painted background",
    )
    val middle = Color(bitmap.getPixel(20, bottom - fadePx() / 2))
    val step = 20f / 255f
    assertTrue(
      middle.blue > content.blue + step && middle.blue < painted.blue - step,
      "mid fade lifts ink towards the painted background, blue=${middle.blue}",
    )
  }

  private fun assertColor(
    bitmap: Bitmap,
    x: Int,
    y: Int,
    expected: Color,
    message: String,
  ) {
    val actual = Color(bitmap.getPixel(x, y))
    val delta = 0.02f
    assertEquals(expected.red, actual.red, delta, "$message: red channel")
    assertEquals(expected.green, actual.green, delta, "$message: green channel")
    assertEquals(expected.blue, actual.blue, delta, "$message: blue channel")
  }

  private fun render(text: String, direction: LayoutDirection = LayoutDirection.Ltr) {
    compose.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides direction) {
        AppTheme {
          Surface {
            Box(Modifier.width(240.dp)) {
              IslandRow(headline = "Seed", supporting = text, supportingMaxLines = 1)
            }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun textLayout(text: String): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results))
    return results.single()
  }

  /** Darkest text pixel in a horizontal band: a fade lifts ink towards the surface behind it. */
  private fun inkAt(text: String, band: IntRange): Int {
    val bitmap =
      compose.onNodeWithText(text, useUnmergedTree = true).captureToImage().asAndroidBitmap()
    var darkest = Int.MAX_VALUE
    for (x in band) {
      if (x !in 0 until bitmap.width) continue
      for (y in 0 until bitmap.height) {
        val pixel = bitmap.getPixel(x, y)
        darkest =
          minOf(darkest, (pixel and 0xFF) + (pixel shr 8 and 0xFF) + (pixel shr 16 and 0xFF))
      }
    }
    return darkest
  }

  private fun textWidth(text: String): Int =
    compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().size.width

  private fun fadePx(): Int = with(compose.density) { AppTheme.spacing.xl.toPx().toInt() }

  /** A band just before the fade starts. */
  private fun coreBand(text: String): IntRange {
    val before = textWidth(text) - fadePx()
    return (before - 12)..(before - 2)
  }

  /** A band halfway through the fade, where ink is about half as dark as the fully drawn text. */
  private fun endBand(text: String): IntRange {
    val middle = textWidth(text) - fadePx() / 2
    return (middle - 6)..(middle + 6)
  }

  private fun rtlCoreBand(): IntRange = (fadePx() + 2)..(fadePx() + 12)

  private fun rtlEndBand(): IntRange = (fadePx() / 2 - 6)..(fadePx() / 2 + 6)
}
