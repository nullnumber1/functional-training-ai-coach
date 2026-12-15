package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The glyphs copied from Material Symbols must stay full-size and legible in [ShapedIcon]. */
class AppIconsTest {

  @Test
  fun `block symbols fill the 24 dp viewport`() {
    listOf(AppIcons.LocalFireDepartment, AppIcons.SelfImprovement).forEach { icon ->
      assertEquals(24.dp, icon.defaultWidth)
      assertEquals(24.dp, icon.defaultHeight)
      assertEquals(SYMBOL_VIEWPORT, icon.viewportWidth)
      assertEquals(SYMBOL_VIEWPORT, icon.viewportHeight)
      assertEquals(1, icon.root.size)

      val points = (icon.root[0] as VectorPath).pathData.flatMap { node -> node.points() }
      val widths = points.map { (x, _) -> x }
      val heights = points.map { (_, y) -> y }
      assertTrue(widths.max() - widths.min() >= MIN_SPAN, "${icon.name} is too narrow")
      assertTrue(heights.max() - heights.min() >= MIN_SPAN, "${icon.name} is too short")
    }
  }

  @Test
  fun `warm-up and mobility glyphs differ from the old placeholders`() {
    assertEquals("LocalFireDepartment", AppIcons.LocalFireDepartment.name)
    assertEquals("SelfImprovement", AppIcons.SelfImprovement.name)
    assertTrue(AppIcons.LocalFireDepartment !== AppIcons.SelfImprovement)
  }

  @Test
  fun `appearance symbols fill the 24 dp viewport`() {
    listOf(
        "Palette" to AppIcons.Palette,
        "Contrast" to AppIcons.Contrast,
        "Colorize" to AppIcons.Colorize,
        "Language" to AppIcons.Language,
      )
      .forEach { (name, icon) ->
        assertEquals(name, icon.name)
        assertEquals(24.dp, icon.defaultWidth)
        assertEquals(24.dp, icon.defaultHeight)
        assertEquals(SYMBOL_VIEWPORT, icon.viewportWidth)
        assertEquals(SYMBOL_VIEWPORT, icon.viewportHeight)
      }
  }

  @Test
  fun `import glyph fills the 24 dp viewport`() {
    val icon = AppIcons.Login
    assertEquals("Login", icon.name)
    assertEquals(24.dp, icon.defaultWidth)
    assertEquals(24.dp, icon.defaultHeight)
    assertEquals(24f, icon.viewportWidth)
    assertEquals(24f, icon.viewportHeight)
    val points = (icon.root[0] as VectorPath).pathData.flatMap { node -> node.points() }
    val widths = points.map { (x, _) -> x }
    val heights = points.map { (_, y) -> y }
    // The frame spans y 3 to 21 and x 2 to 22, like the export glyph it pairs with.
    assertEquals(2f, widths.min())
    assertEquals(22f, widths.max())
    assertEquals(3f, heights.min())
    assertEquals(21f, heights.max())
  }

  @Test
  fun `export glyph follows the upstream logout path`() {
    val icon = AppIcons.Logout
    assertEquals("Logout", icon.name)
    assertEquals(24.dp, icon.defaultWidth)
    assertEquals(24.dp, icon.defaultHeight)
    assertEquals(24f, icon.viewportWidth)
    assertEquals(24f, icon.viewportHeight)
    assertEquals(1, icon.root.size)
    // Verbatim from google/material-design-icons, src/action/logout/materialicons/24px.svg.
    val reference =
      "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5z" +
        "M4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z"
    assertEquals(addPathNodes(reference), (icon.root[0] as VectorPath).pathData)
  }

  private fun PathNode.points(): List<Pair<Float, Float>> =
    when (this) {
      is PathNode.MoveTo -> listOf(x to y)
      is PathNode.LineTo -> listOf(x to y)
      is PathNode.QuadTo -> listOf(x1 to y1, x2 to y2)
      is PathNode.CurveTo -> listOf(x1 to y1, x2 to y2, x3 to y3)
      else -> emptyList()
    }

  private companion object {
    const val SYMBOL_VIEWPORT = 960f
    const val MIN_SPAN = 600f
  }
}
