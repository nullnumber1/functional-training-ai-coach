package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TitleTruncationTest {
  private val ellipsis = Char(0x2026).toString()
  private val tripleDot = Char(0x2E).toString().repeat(3)
  private val longTitle = "Full-Body Restart: Deadlift, Pull-Up and Carry AMRAP"

  @Test
  fun `short height uses two lines and tall height uses four`() {
    assertEquals(2, titleMaxLines(110.dp))
    assertEquals(2, titleMaxLines(150.dp))
    assertEquals(4, titleMaxLines(180.dp))
    assertEquals(4, titleMaxLines(217.dp))
    assertEquals(4, titleMaxLines(250.dp))
  }

  @Test
  fun `title width excludes the root padding and scales with the font scale`() {
    assertEquals(28, titleCharsPerLine(250.dp, 1f))
    assertEquals(14, titleCharsPerLine(250.dp, 2f))
    assertEquals(16, titleCharsPerLine(150.dp, 1f))
    assertEquals(8, titleCharsPerLine(150.dp, 2f))
    assertEquals(28, titleCharsPerLine(250.dp, 0.5f))
    assertEquals(1, titleCharsPerLine(10.dp, 2f))
  }

  @Test
  fun `two by two widget keeps at most ten title characters per line`() {
    val size = DpSize(179.dp, 217.dp)

    assertEquals(9, titleCharsPerLine(size.width, 2f))
    assertTrue(titleCharsPerLine(size.width, 2f) <= 10)
    assertEquals(19, titleCharsPerLine(size.width, 1f))
  }

  @Test
  fun `greedy wrap keeps only the words that fit into four ten-character lines`() {
    // "Pull-Up and" is 11 characters, so the fourth line holds "Pull-Up" alone.
    assertEquals("Full-Body Restart: Deadlift, Pull-Up", wrapTitle(longTitle, 10, 4))
  }

  @Test
  fun `three ten-character lines stop before the overflowing fourth line`() {
    assertEquals("Full-Body Restart: Deadlift,", wrapTitle(longTitle, 10, 3))
  }

  @Test
  fun `title that fits keeps every word`() {
    assertEquals("Morning strength", wrapTitle("Morning strength", 22, 4))
    assertEquals(longTitle, wrapTitle(longTitle, 22, 4))
  }

  @Test
  fun `word wider than a line stays whole on its own line`() {
    assertEquals("Deadlift1234567890", wrapTitle("Deadlift1234567890", 8, 1))
    assertEquals("Deadlift1234567890", wrapTitle("Deadlift1234567890", 8, 2))
  }

  @Test
  fun `wrapping stops at the first word that does not fit`() {
    assertEquals("Run", wrapTitle("Run Strength 5k", 10, 1))
    assertEquals(
      "Full-Body Restart: Deadlift, Pull-Up",
      wrapTitle("Full-Body Restart: Deadlift, Pull-Up and Carry AMRAP to 5x5", 10, 4),
    )
  }

  @Test
  fun `word that cannot join an overlong word on the last line is not appended`() {
    assertEquals("Run Deadlift1234", wrapTitle("Run Deadlift1234 Go", 10, 2))
  }

  @Test
  fun `no result contains a substitute glyph`() {
    val titles =
      listOf(
        "Morning strength",
        "Full-Body Restart: Deadlift, Pull-Up and Cable Row",
        "Deadlift1234567890",
        "Morning strength$ellipsis$tripleDot",
      )
    titles.forEach { title ->
      val result = wrapTitle(title, 12, 4)
      assertFalse(result.contains(ellipsis), "ellipsis in $result")
      assertFalse(result.contains(tripleDot), "triple dot in $result")
      assertFalse(result.contains('\n'), "line break in $result")
    }
  }

  @Test
  fun `pre-existing markup is dropped from a short title`() {
    assertEquals("Morning strength", wrapTitle("Morning strength$ellipsis$tripleDot", 30, 2))
  }

  @Test
  fun `non-positive line width or line count yields an empty title`() {
    assertEquals("", wrapTitle("Morning strength", 0, 2))
    assertEquals("", wrapTitle("Morning strength", 10, 0))
  }
}
