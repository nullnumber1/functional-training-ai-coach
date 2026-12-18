package com.nullnumber1.aifit.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TitleTruncationTest {
  private val title =
    TextMetrics(charWidthDp = 14f, lineHeightDp = 30f, fontPaddingDp = 0f, fontSizeDp = 28f)
  private val chip =
    TextMetrics(charWidthDp = 10f, lineHeightDp = 18f, fontPaddingDp = 0f, fontSizeDp = 16f)
  private val detail =
    TextMetrics(charWidthDp = 9f, lineHeightDp = 20f, fontPaddingDp = 0f, fontSizeDp = 18f)
  private val progress =
    TextMetrics(charWidthDp = 11f, lineHeightDp = 22f, fontPaddingDp = 0f, fontSizeDp = 20f)
  private val metrics = WidgetMetrics(title, chip, detail, progress)
  private val cell = DpSize(180.dp, 217.dp)

  @Test
  fun `characters per line floors the measured width and keeps at least one`() {
    assertEquals(18, charsPerLine(164f, 9f))
    assertEquals(10, charsPerLine(164f, 16.4f))
    assertEquals(1, charsPerLine(5f, 10f))
  }

  @Test
  fun `title budget subtracts the chip row the progress line and the detail padding`() {
    // 217 - 2 * 8 content height is 201.
    assertEquals(5, titleLineBudget(cell, title, 20f, 0f, 4f))
    assertEquals(5, titleLineBudget(cell, title, 20f, 22f, 4f))
    assertEquals(4, titleLineBudget(cell, title, 30f, 22f, 4f))
    assertEquals(1, titleLineBudget(DpSize(20.dp, 20.dp), title, 20f, 22f, 4f))
  }

  @Test
  fun `detail budget uses the actual title line count`() {
    assertEquals(2, detailLineBudget(cell, metrics, 4, 20f, false, 4f))
    assertEquals(5, detailLineBudget(cell, metrics, 2, 20f, false, 4f))
    assertEquals(4, detailLineBudget(cell, metrics, 2, 20f, true, 4f))
    assertEquals(0, detailLineBudget(cell, metrics, 6, 20f, false, 4f))
  }

  @Test
  fun `whole title returns its spare height to chips and details`() {
    val layout =
      layoutNextWorkout(
        size = cell,
        metrics = metrics,
        wrappedTitleLines = List(4) { TitleLine("line") },
        details = listOf("Planned 45 min", "8 exercises"),
        hasChips = true,
        inProgress = false,
        chipRowHeight = 20f,
        detailTopPadding = 4f,
      )

    assertEquals(4, layout.titleLines)
    assertTrue(layout.showChips)
    assertEquals(listOf("Planned 45 min", "8 exercises"), layout.details)
    assertTrue(layout.freeHeightDp < detail.lineHeightDp, "free ${layout.freeHeightDp}")
  }

  @Test
  fun `a long title takes the space before chips and details`() {
    val layout =
      layoutNextWorkout(
        size = cell,
        metrics = metrics,
        wrappedTitleLines = List(10) { TitleLine("line") },
        details = listOf("Planned 45 min", "8 exercises"),
        hasChips = true,
        inProgress = false,
        chipRowHeight = 20f,
        detailTopPadding = 4f,
      )

    assertEquals(6, layout.titleLines)
    assertTrue(layout.showChips)
    assertEquals(emptyList(), layout.details)
    assertTrue(layout.freeHeightDp < detail.lineHeightDp, "free ${layout.freeHeightDp}")
  }

  @Test
  fun `a chip row that does not fit leaves its height to a detail line`() {
    // 192 - 2 * 8 is 176: five 30dp title lines leave 26dp, too little for a 30dp chip row but
    // enough for one 20dp detail line after its 4dp top padding.
    val layout =
      layoutNextWorkout(
        size = DpSize(180.dp, 192.dp),
        metrics = metrics,
        wrappedTitleLines = List(5) { TitleLine("line") },
        details = listOf("Planned 45 min", "8 exercises"),
        hasChips = true,
        inProgress = false,
        chipRowHeight = 30f,
        detailTopPadding = 4f,
      )

    assertEquals(5, layout.titleLines)
    assertEquals(false, layout.showChips)
    assertEquals(listOf("Planned 45 min"), layout.details)
    assertEquals(2f, layout.freeHeightDp)
  }

  @Test
  fun `every detail line pays its own font padding`() {
    val padded = metrics.copy(detail = detail.copy(fontPaddingDp = 3f))

    // 201 - 2 * 30 title - 20 chips - 4 padding leaves 117dp: five 23dp lines, not five 20dp ones
    // plus one padding.
    assertEquals(5, detailLineBudget(cell, padded, 2, 20f, false, 4f))
    assertEquals(23f, detailLineHeight(padded))
    // 201 - 4 * 30 title - 20 chips - 4 padding leaves 57dp: two padded lines, not two plus one.
    assertEquals(2, detailLineBudget(cell, padded, 4, 20f, false, 4f))
    val layout =
      layoutNextWorkout(
        size = cell,
        metrics = padded,
        wrappedTitleLines = List(4) { TitleLine("line") },
        details = listOf("Planned 45 min", "8 exercises"),
        hasChips = true,
        inProgress = false,
        chipRowHeight = 20f,
        detailTopPadding = 4f,
      )
    assertEquals(listOf("Planned 45 min", "8 exercises"), layout.details)
    assertEquals(11f, layout.freeHeightDp)
  }

  @Test
  fun `without chips the details still use the free height`() {
    val layout =
      layoutNextWorkout(
        size = cell,
        metrics = metrics,
        wrappedTitleLines = List(2) { TitleLine("line") },
        details = listOf("Planned 45 min"),
        hasChips = false,
        inProgress = false,
        chipRowHeight = 0f,
        detailTopPadding = 4f,
      )

    assertEquals(listOf("Planned 45 min"), layout.details)
  }

  @Test
  fun `the title always keeps one line even in a tiny cell`() {
    val layout =
      layoutNextWorkout(
        size = DpSize(20.dp, 20.dp),
        metrics = metrics,
        wrappedTitleLines = List(3) { TitleLine("line") },
        details = emptyList(),
        hasChips = false,
        inProgress = true,
        chipRowHeight = 0f,
        detailTopPadding = 4f,
      )

    assertEquals(1, layout.titleLines)
  }

  @Test
  fun `a word wider than the cell is kept whole and charged for every visual line`() {
    val layout =
      layoutNextWorkout(
        size = cell,
        metrics = metrics,
        wrappedTitleLines = listOf(TitleLine("Overlong", visualLines = 6), TitleLine("tail")),
        details = emptyList(),
        hasChips = false,
        inProgress = false,
        chipRowHeight = 0f,
        detailTopPadding = 4f,
      )

    assertEquals(6, layout.titleLines)
    assertEquals("Overlong", layout.title)
  }

  @Test
  fun `a first word taller than the cell is capped at the lines the cell has`() {
    // The cell holds 201 / 30 = 6 lines; the word would need 9. The 21dp left below six lines
    // holds neither the 25dp chip row nor a detail line.
    val layout =
      layoutNextWorkout(
        size = cell,
        metrics = metrics,
        wrappedTitleLines = listOf(TitleLine("Overlong", visualLines = 9), TitleLine("tail")),
        details = listOf("Planned 45 min"),
        hasChips = true,
        inProgress = false,
        chipRowHeight = 25f,
        detailTopPadding = 4f,
      )

    assertEquals(6, layout.titleLines)
    assertEquals("Overlong", layout.title)
    assertEquals(false, layout.showChips)
    assertEquals(emptyList(), layout.details)
  }

  @Test
  fun `a cut title ends on a word without punctuation or a lone conjunction`() {
    assertEquals("Press, Pull", trimDanglingTitle("Press, Pull and"))
    assertEquals("Press", trimDanglingTitle("Press,"))
    assertEquals("Run", trimDanglingTitle("Run и"))
    assertEquals("Hinge", trimDanglingTitle("Hinge -"))
    assertEquals("Strength", trimDanglingTitle("Strength"))
    assertEquals("и", trimDanglingTitle("и"))
  }

  @Test
  fun `a cut title is cleaned but a whole title keeps its punctuation`() {
    val cut =
      layoutNextWorkout(
        size = DpSize(20.dp, 20.dp),
        metrics = metrics,
        wrappedTitleLines = listOf(TitleLine("Full-Body Restart:"), TitleLine("Deadlift,")),
        details = emptyList(),
        hasChips = false,
        inProgress = false,
        chipRowHeight = 0f,
        detailTopPadding = 4f,
      )
    val whole =
      layoutNextWorkout(
        size = cell,
        metrics = metrics,
        wrappedTitleLines = listOf(TitleLine("Morning strength")),
        details = emptyList(),
        hasChips = false,
        inProgress = false,
        chipRowHeight = 0f,
        detailTopPadding = 4f,
      )

    assertEquals(1, cut.titleLines)
    assertEquals("Full-Body Restart", cut.title)
    assertEquals("Morning strength", whole.title)
  }
}
