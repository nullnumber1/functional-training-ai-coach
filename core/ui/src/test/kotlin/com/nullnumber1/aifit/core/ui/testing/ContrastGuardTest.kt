package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Self-test of the pixel-based guard: known ratios fail or pass, alpha is blended first. */
class ContrastGuardTest {

  @Test
  fun `grey 777777 on white fails AA and the failure names the pair`() {
    val finding = measure(ALL_BOUNDS, sampleGrid(Color.White, GREY_77), GREY_77)
    val report = assertNotNull(finding).describe()
    assertEquals(4.5, finding.required)
    assertTrue(finding.ratio in 4.47..4.49, "ratio ${finding.ratio}")
    assertTrue(report.contains("Heading"), report)
    assertTrue(report.contains("#777777"), report)
    assertTrue(report.contains("#FFFFFF"), report)
    assertTrue(report.contains("4.48"), report)
  }

  @Test
  fun `grey 767676 on white passes AA`() {
    assertNull(measure(ALL_BOUNDS, sampleGrid(Color.White, GREY_76), GREY_76))
  }

  @Test
  fun `large text and icons need only 3 to 1`() {
    val grid = sampleGrid(Color.White, GREY_94)
    val finding = assertNotNull(measure(ALL_BOUNDS, grid, GREY_94))
    assertTrue(finding.ratio in 3.02..3.05, "ratio ${finding.ratio}")
    assertNull(measure(ALL_BOUNDS, grid, GREY_94, fontSize = 22.sp), "titleLarge")
    assertNull(measure(ALL_BOUNDS, grid, GREY_94, isIcon = true), "icon")
  }

  @Test
  fun `a translucent foreground is blended over the background before measuring`() {
    val translucent = Color(0x80777777)
    val blended = translucent.blendOver(Color.White)
    assertTrue(blended.red > GREY_77.red, "not blended: $blended")
    val finding = assertNotNull(measure(ALL_BOUNDS, sampleGrid(Color.White, blended), translucent))
    assertTrue(finding.foreground.red > GREY_77.red, "foreground: ${finding.foreground}")
    assertTrue(finding.ratio < finding.required, "ratio ${finding.ratio}")
  }

  @Test
  fun `an icon glyph colour is read from the pixels when semantics has none`() {
    val glyph = Color(0xFFC0C0C0)
    val finding =
      assertNotNull(measure(ALL_BOUNDS, sampleGrid(Color.White, glyph), Color.Unspecified, true))
    assertTrue(finding.foreground.distanceForTest(glyph) < 0.02f, "${finding.foreground}")
    assertTrue(finding.ratio in 1.81..1.84, "ratio ${finding.ratio}")
    assertEquals(3.0, finding.required)
  }

  @Test
  fun `an icon with no drawn glyph is not measured`() {
    val uniform = PixelGrid(40, 24) { _, _ -> Color.White }
    assertNull(
      analyzeContrast(uniform, ContrastNode("Hidden", ALL_BOUNDS, Color.Unspecified, true)),
    )
  }

  @Test
  fun `extended themes cover pure black and one vibrant seed in both modes`() {
    assertEquals(3, ContrastThemeVariants.ALL.size)
    assertTrue(ContrastThemeVariants.PURE_BLACK.pureBlack)
    assertEquals(ThemeMode.Dark, ContrastThemeVariants.PURE_BLACK.mode)
    assertEquals(ThemeMode.Light, ContrastThemeVariants.VIBRANT_LIGHT.mode)
    assertEquals(ThemeMode.Dark, ContrastThemeVariants.VIBRANT_DARK.mode)
    assertEquals(AppPalette.Ember, ContrastThemeVariants.VIBRANT_LIGHT.palette)
    assertEquals(AppPalette.Ember, ContrastThemeVariants.VIBRANT_DARK.palette)
    assertTrue(
      ContrastThemeVariants.describe(ContrastThemeVariants.PURE_BLACK).contains("pureBlack"),
    )
    assertTrue(
      ContrastThemeVariants.describe(ContrastThemeVariants.VIBRANT_LIGHT).contains("Ember"),
    )
  }

  private fun measure(
    bounds: Rect,
    grid: PixelGrid,
    foreground: Color,
    isIcon: Boolean = false,
    fontSize: TextUnit = TextUnit.Unspecified,
  ) =
    analyzeContrast(
      grid,
      ContrastNode("Heading", bounds, foreground, isIcon, fontSize),
    )

  /** White field with a small opaque glyph patch, the way a captured text node looks. */
  private fun sampleGrid(background: Color, glyph: Color, patch: Int = 12): PixelGrid {
    val width = 40
    val height = 24
    val left = (width - patch) / 2
    val top = (height - patch) / 2
    return PixelGrid(width, height) { x, y ->
      if (x in left until left + patch && y in top until top + patch) glyph else background
    }
  }

  private fun Color.distanceForTest(other: Color) =
    maxOf(
      abs(red - other.red),
      abs(green - other.green),
      abs(blue - other.blue),
    )

  private companion object {
    val ALL_BOUNDS = Rect(0f, 0f, 40f, 24f)
    val GREY_77 = Color(0xFF777777)
    val GREY_76 = Color(0xFF767676)
    val GREY_94 = Color(0xFF949494)
  }
}
