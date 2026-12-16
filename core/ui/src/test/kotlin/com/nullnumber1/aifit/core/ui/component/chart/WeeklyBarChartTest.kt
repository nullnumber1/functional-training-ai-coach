package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyBarChartTest {

  private val delta = 0.0001f

  @Test
  fun `one place keeps the plain bars and two places colour the segments`() {
    val bars = listOf(ChartPoint("1", 3f), ChartPoint("2", 2f))
    val onePlace = listOf(listOf(ChartSegment(3f, Color.Red)), listOf(ChartSegment(2f, Color.Red)))
    val twoPlaces =
      listOf(
        listOf(ChartSegment(2f, Color.Red), ChartSegment(1f, Color.Blue)),
        listOf(ChartSegment(2f, Color.Red)),
      )

    assertEquals(onePlace, alignedStacks(bars, onePlace))
    assertFalse(usesPlaceColors(onePlace))
    assertTrue(usesPlaceColors(twoPlaces))
  }

  @Test
  fun `two places in different weeks still colour every bar by place`() {
    val separateWeeks =
      listOf(
        listOf(ChartSegment(3f, Color.Red)),
        emptyList(),
        listOf(ChartSegment(2f, Color.Blue)),
      )

    assertTrue(usesPlaceColors(separateWeeks))
    assertFalse(usesPlaceColors(listOf(listOf(ChartSegment(3f, Color.Red)), emptyList())))
  }

  @Test
  fun `stacks that do not sum to their bar are rejected`() {
    val bars = listOf(ChartPoint("1", 3f))

    assertEquals(
      null,
      alignedStacks(bars, listOf(listOf(ChartSegment(2f, Color.Unspecified)))),
    )
    assertEquals(null, alignedStacks(bars, emptyList()))
  }

  @Test
  fun `twelve narrow slots keep the unit only on the current bar`() {
    val captions = List(12) { WeeklyValueCaption("3", "3 min", 20f, 20f) }

    val labels = visibleWeeklyValueLabels(captions, 24f, 4f, 288f)

    assertEquals(
      (0 until 11).associateWith { "3" } + (11 to "3 min"),
      labels.associate { it.index to it.text },
    )
    assertTrue(labels.none { it.topRow })
  }

  @Test
  fun `a number that misses the slot gap is dropped but the current bar stays`() {
    val captions =
      listOf(
        WeeklyValueCaption("3", "3 min", 24f, 24f),
        WeeklyValueCaption("6", "6 min", 10f, 10f),
        WeeklyValueCaption("4", "4 min", 30f, 30f),
        WeeklyValueCaption("5", "5 min", 20f, 20f),
      )

    val labels = visibleWeeklyValueLabels(captions, 24f, 4f, 96f)

    assertEquals(mapOf(1 to "6", 3 to "5 min"), labels.associate { it.index to it.text })
  }

  @Test
  fun `a wide unit moves to the top row without dropping the previous number`() {
    val captions =
      List(12) { index ->
        WeeklyValueCaption("3", "3 min", 20f, if (index == 11) 60f else 20f)
      }

    val labels = visibleWeeklyValueLabels(captions, 24f, 4f, 288f)

    assertEquals(12, labels.size)
    assertEquals("3", labels[10].text)
    assertFalse(labels[10].topRow)
    assertEquals("3 min", labels.last().text)
    assertTrue(labels.last().topRow)
    assertEquals(288f, labels.last().left + labels.last().width, delta)
    assertEquals(labels.map { it.index }, (0..11).toList())
  }

  @Test
  fun `a top row neighbour that cannot clear the unit inside its slot is dropped`() {
    val captions =
      List(12) { index ->
        WeeklyValueCaption("3", "3 workouts", 20f, if (index == 11) 60f else 20f)
      }

    val labels = visibleWeeklyValueLabels(captions, 24f, 4f, 288f, setOf(10))

    assertTrue(labels.last().topRow)
    assertTrue("number would leave its slot", labels.none { it.index == 10 })
    assertEquals(11, labels.size)
  }

  @Test
  fun `a top row neighbour shifts left only inside its own slot`() {
    val captions =
      List(4) { index ->
        WeeklyValueCaption("3", "3 workouts", 10f, if (index == 3) 60f else 10f)
      }

    val labels = visibleWeeklyValueLabels(captions, 40f, 4f, 160f, setOf(2))

    val unit = labels.last()
    val neighbour = labels.first { it.index == 2 }
    assertTrue(unit.topRow)
    assertTrue("tallest caption overlaps the unit", neighbour.left + 10f + 4f <= unit.left + delta)
    assertTrue("caption left its slot", neighbour.left >= 2 * 40f - delta)
  }

  @Test
  fun `captions are never pushed over a neighbouring bar`() {
    val captions =
      List(12) { index ->
        WeeklyValueCaption("5", "5 workouts", 22f, if (index == 11) 120f else 22f)
      }

    val labels = visibleWeeklyValueLabels(captions, 30f, 4f, 360f, (0..11).toSet())

    labels.dropLast(1).forEach { label ->
      assertTrue("caption ${label.index} left its slot", label.left >= label.index * 30f - delta)
    }
  }

  @Test
  fun `no values produce no captions`() {
    assertEquals(
      emptyList<PlacedWeeklyValueLabel>(),
      visibleWeeklyValueLabels(emptyList(), 24f, 4f, 288f),
    )
    assertEquals(
      listOf(PlacedWeeklyValueLabel(0, "1 min", 64f, 0f, true)),
      visibleWeeklyValueLabels(
        listOf(WeeklyValueCaption("1", "1 min", 64f, 64f)),
        24f,
        4f,
        24f,
      ),
    )
  }

  @Test
  fun `wide captions skip every other slot from the current week`() {
    val indices = weeklyLabelIndices(List(12) { 40f }, 24f, 4f)

    assertEquals(setOf(11, 9, 7, 5, 3, 1), indices)
  }

  @Test
  fun `captions that fit the slot are all kept`() {
    val indices = weeklyLabelIndices(List(12) { 20f }, 24f, 4f)

    assertEquals((0 until 12).toSet(), indices)
  }

  @Test
  fun `single caption wider than the slot is still kept`() {
    assertEquals(setOf(0), weeklyLabelIndices(listOf(40f), 24f, 4f))
  }

  @Test
  fun `no captions produce no indices`() {
    assertEquals(emptySet<Int>(), weeklyLabelIndices(emptyList(), 24f, 4f))
    assertEquals(emptySet<Int>(), visibleWeeklyLabelIndices(emptyList(), 24f, 4f, 288f))
  }

  @Test
  fun `raw caption boxes keep the requested gap`() {
    val widths = List(12) { 40f }
    val indices = weeklyLabelIndices(widths, 24f, 4f).sorted()

    assertRawGaps(widths, indices, 24f, 4f)
  }

  @Test
  fun `clamping the edge captions drops their overlapping neighbour`() {
    val widths = List(12) { 58f }
    val indices = visibleWeeklyLabelIndices(widths, 31f, 4f, 372f)

    assertEquals(setOf(11, 7, 5, 3, 1), indices)
    assertClampedGaps(widths, indices.sorted(), 31f, 4f, 372f)
  }

  @Test
  fun `current week stays labeled when every caption is much wider than its slot`() {
    val widths = List(12) { 64f }
    val indices = visibleWeeklyLabelIndices(widths, 24f, 4f, 288f)

    assertEquals(setOf(11, 5, 2), indices)
    assertClampedGaps(widths, indices.sorted(), 24f, 4f, 288f)
  }

  @Test
  fun `drawn caption boxes stay inside the canvas and apart`() {
    val widths = List(12) { 40f }
    val indices = visibleWeeklyLabelIndices(widths, 24f, 4f, 288f)

    assertEquals(setOf(11, 7, 5, 3, 1), indices)
    assertClampedGaps(widths, indices.sorted(), 24f, 4f, 288f)
  }

  @Test
  fun `axis captions keep a wider gap than value captions at double font scale`() {
    val density = Density(density = 3f, fontScale = 2f)
    val axisGap = axisLabelGapPx(density)
    val valueGap = with(density) { AppTheme.spacing.xs.toPx() }

    assertTrue("axis gap $axisGap is no wider than the value gap $valueGap", axisGap > valueGap)
    assertEquals(with(density) { AppTheme.spacing.s.toPx() }, axisGap, delta)
  }

  @Test
  fun `a wide edge date falls back to its month and clears the previous bar`() {
    val bars = List(12) { index -> if (index == 10) 2f else 0f }
    val slot = 64f
    val labels = List(12) { axisLabel("14 дек.", 150f, compact = "дек.", compactWidth = 28f) }

    val boxes = visibleWeeklyLabelBoxes(labels, bars, slot, 8f, 12 * slot, linearMeasure(28f))

    val current = boxes.first { it.index == 11 }
    assertEquals("дек.", current.text)
    assertEquals(28f, current.width, delta)
    assertEquals(11 * slot + (slot - 28f) * 0.5f, current.left, delta)
    assertTrue("own slot center outside the box", current.left <= 11.5f * slot)
    assertTrue("box covers the bar week", current.left > 10.5f * slot)
    assertTrue("box leaves the canvas", current.left + current.width <= 12 * slot + delta)
  }

  @Test
  fun `a date that fits its slot keeps the full caption`() {
    val bars = List(12) { index -> if (index == 10) 2f else 0f }
    val slot = 64f
    val labels = List(12) { axisLabel("14 дек.", 40f) }

    val boxes = visibleWeeklyLabelBoxes(labels, bars, slot, 8f, 12 * slot, linearMeasure(28f))

    val current = boxes.first { it.index == 11 }
    assertEquals("14 дек.", current.text)
    assertEquals(40f, current.width, delta)
    assertEquals(11 * slot + (slot - 40f) * 0.5f, current.left, delta)
    assertEquals(14f, current.height, delta)
    assertTrue("own slot center outside the box", current.left <= 11.5f * slot)
    assertTrue("box covers the bar week", current.left > 10.5f * slot)
  }

  @Test
  fun `a month form wider than the slot is end-aligned without clamping its box`() {
    val bars = List(12) { index -> if (index == 10) 2f else 0f }
    val slot = 100f
    val labels = List(12) { axisLabel("14 дек.", 240f, compact = "дек.", compactWidth = 141f) }

    val boxes = visibleWeeklyLabelBoxes(labels, bars, slot, 8f, 12 * slot, linearMeasure(141f))

    val current = boxes.first { it.index == 11 }
    assertEquals("дек.", current.text)
    assertEquals(141f, current.width, delta)
    assertEquals(12 * slot - 141f, current.left, delta)
    assertTrue("box covers the bar week", current.left > 10.5f * slot)
    assertEquals(12 * slot, current.left + current.width, delta)
  }

  @Test
  fun `the current month form shrinks at the right edge to clear the previous bar`() {
    val bars = List(12) { index -> if (index == 10) 2f else 0f }
    val slot = 86.75f
    val labels = List(12) { axisLabel("14 дек.", 242f, compact = "дек.", compactWidth = 141f) }

    val boxes = visibleWeeklyLabelBoxes(labels, bars, slot, 24f, 12 * slot, linearMeasure(141f))

    val current = boxes.first { it.index == 11 }
    assertEquals("дек.", current.text)
    assertTrue("scale ${current.scale} not reduced", current.scale < 1f)
    assertTrue("scale ${current.scale} below the floor", current.scale >= MIN_EDGE_CAPTION_SCALE)
    assertEquals(141f * current.scale, current.width, delta)
    assertEquals(12 * slot, current.left + current.width, delta)
    assertTrue("box covers the bar week", current.left > 10.5f * slot)
    assertTrue("own slot center outside the box", current.left <= 11.5f * slot)
    assertEquals(emptyList<Int>(), coveredBarIndices(boxes, bars, slot))
  }

  @Test
  fun `the current month form stays full size at the edge when shrinking is not enough`() {
    val bars = List(12) { index -> if (index == 10) 2f else 0f }
    val slot = 78.75f
    val labels = List(12) { axisLabel("14 дек.", 242f, compact = "дек.", compactWidth = 141f) }

    val boxes = visibleWeeklyLabelBoxes(labels, bars, slot, 24f, 12 * slot, linearMeasure(141f))

    val current = boxes.first { it.index == 11 }
    assertEquals("дек.", current.text)
    assertEquals(1f, current.scale, delta)
    assertEquals(141f, current.width, delta)
    assertEquals(12 * slot - 141f, current.left, delta)
    assertTrue("no caption for the covered week", boxes.none { it.index == 10 })
    assertEquals(listOf(10), coveredBarIndices(boxes, bars, slot))
  }

  /** Width and height scale with the font size, as they do for real text up to rounding. */
  private fun linearMeasure(width: Float) = ScaledCaptionMeasure { _, scale ->
    width * scale to 14f * scale
  }

  private fun axisLabel(
    text: String,
    width: Float,
    height: Float = 14f,
    compact: String = "дек.",
    compactWidth: Float = 28f,
  ) =
    WeeklyAxisLabel(
      text = text,
      compact = compact,
      width = width,
      height = height,
      compactWidth = compactWidth,
      compactHeight = height,
    )

  @Test
  fun `en date caption a word space from the last date is dropped`() {
    val gap = axisLabelGapPx(Density(density = 3f, fontScale = 2f))
    val slot = 79f
    val canvas = 12 * slot
    // "Nov 16" would sit 14 px from "Dec 7" under the old 4 dp gap and read as one string.
    val widths = List(12) { index -> if (index == 8) 185f else 170f }

    val indices = visibleWeeklyLabelIndices(widths, slot, gap, canvas).sorted()

    assertFalse("caption a word space from the last date is still drawn", 8 in indices)
    assertClampedGaps(widths, indices, slot, gap, canvas)
  }

  @Test
  fun `ru date caption a word space from the last date is dropped`() {
    val gap = axisLabelGapPx(Density(density = 3f, fontScale = 2f))
    val slot = 100f
    val canvas = 12 * slot
    // Russian short dates are longer: index 8 would sit 17 px from index 11 under the old gap.
    val widths =
      List(12) { index ->
        when (index) {
          8 -> 225f
          11 -> 220f
          else -> 200f
        }
      }

    val indices = visibleWeeklyLabelIndices(widths, slot, gap, canvas).sorted()

    assertFalse("caption a word space from the last date is still drawn", 8 in indices)
    assertClampedGaps(widths, indices, slot, gap, canvas)
  }

  private fun assertRawGaps(
    widths: List<Float>,
    indices: List<Int>,
    slotWidth: Float,
    minGap: Float,
  ) {
    assertTrue(indices.isNotEmpty())
    indices.zipWithNext().forEach { (left, right) ->
      val leftEnd = left * slotWidth + (slotWidth - widths[left]) / 2f + widths[left]
      val rightStart = right * slotWidth + (slotWidth - widths[right]) / 2f
      assertTrue(
        "caption $right starts too close to caption $left",
        rightStart - leftEnd >= minGap - delta,
      )
    }
  }

  private fun assertClampedGaps(
    widths: List<Float>,
    indices: List<Int>,
    slotWidth: Float,
    minGap: Float,
    canvasWidth: Float,
  ) {
    assertTrue(indices.isNotEmpty())
    val boxes = indices.map { index ->
      val left = weeklyLabelX(index, widths[index], slotWidth, canvasWidth)
      left..(left + widths[index])
    }
    assertTrue("leftmost caption leaves the canvas", boxes.first().start >= -delta)
    assertTrue(
      "rightmost caption leaves the canvas",
      boxes.last().endInclusive <= canvasWidth + delta,
    )
    for (i in 0 until boxes.size - 1) {
      assertTrue(
        "caption ${indices[i + 1]} starts too close to caption ${indices[i]}",
        boxes[i + 1].start - boxes[i].endInclusive >= minGap - delta,
      )
    }
  }

  @Test
  fun `the current week keeps its unit when no neighbour loses its number`() {
    val captions = List(12) { WeeklyValueCaption("3", "3 min", 20f, 20f) }

    val labels = weeklyValueLabels(captions, 24f, 4f, 288f)

    assertEquals(visibleWeeklyValueLabels(captions, 24f, 4f, 288f), labels)
    assertEquals("3 min", labels.last().text)
  }

  @Test
  fun `a wide unit above a bar row neighbour keeps both captions`() {
    val captions =
      List(12) { index ->
        WeeklyValueCaption("3", "3 workouts", 20f, if (index == 11) 60f else 20f)
      }

    val labels = weeklyValueLabels(captions, 24f, 4f, 288f)

    assertEquals("3 workouts", labels.last().text)
    assertTrue(labels.last().topRow)
    assertEquals("3", labels.first { it.index == 10 }.text)
    assertEquals(12, labels.size)
  }

  @Test
  fun `a unit that would hide the tallest neighbour falls back to the number`() {
    val captions =
      List(12) { index ->
        WeeklyValueCaption("3", "3 workouts", 20f, if (index == 11) 60f else 20f)
      }

    val labels = weeklyValueLabels(captions, 24f, 4f, 288f, setOf(10))

    assertEquals("3", labels.last().text)
    assertFalse(labels.last().topRow)
    assertEquals("3", labels.first { it.index == 10 }.text)
    assertEquals(12, labels.size)
    assertTrue(labels.none { it.text == "3 workouts" })
  }

  @Test
  fun `sample progress drops the unit when the tall neighbour leaves its place`() {
    val density = Density(density = 1f, fontScale = 1f)
    val slot = 48f

    val labels =
      weeklyValueLabels(
        sampleProgressCaptions(20f, 100f),
        slot,
        axisLabelGapPx(density),
        12 * slot,
        setOf(9),
      )

    assertEquals("5", labels.first { it.index == 9 }.text)
    assertEquals("3", labels.first { it.index == 11 }.text)
    assertTrue("unit still drawn", labels.none { "workouts" in it.text })
    assertValueGaps(labels, axisLabelGapPx(density))
  }

  @Test
  fun `wider ru unit at double font scale drops when the tall neighbour leaves its place`() {
    val density = Density(density = 1f, fontScale = 2f)
    val slot = 64f

    val labels =
      weeklyValueLabels(
        sampleProgressCaptions(28f, 140f, unit = "тренировки"),
        slot,
        axisLabelGapPx(density),
        12 * slot,
        setOf(9),
      )

    assertEquals("5", labels.first { it.index == 9 }.text)
    assertEquals("3", labels.first { it.index == 11 }.text)
    assertTrue("unit still drawn", labels.none { "тренировки" in it.text })
    assertValueGaps(labels, axisLabelGapPx(density))
  }

  @Test
  fun `a wide unit stays when no neighbour shares its row`() {
    val density = Density(density = 1f, fontScale = 1f)
    val slot = 48f
    val captions =
      List(12) { index ->
        val current = index == 11
        WeeklyValueCaption(
          number = if (current) "12" else "8",
          withUnit = if (current) "12 km" else "8 km",
          numberWidth = 20f,
          withUnitWidth = if (current) 100f else 20f,
        )
      }

    val labels = weeklyValueLabels(captions, slot, axisLabelGapPx(density), 12 * slot)

    assertEquals("12 km", labels.first { it.index == 11 }.text)
    assertTrue(labels.first { it.index == 11 }.topRow)
    assertValueGaps(labels, axisLabelGapPx(density))
  }

  /** Captions shaped like the sample attendance: tall week 10, shorter current week 12. */
  private fun sampleProgressCaptions(
    numberWidth: Float,
    unitWidth: Float,
    unit: String = "workouts",
  ): List<WeeklyValueCaption> =
    listOf(2f, 3f, 0f, 4f, 3f, 5f, 2f, 4f, 3f, 5f, 4f, 3f).mapIndexed { index, value ->
      val number = value.toInt().toString()
      WeeklyValueCaption(
        number = number,
        withUnit = "$number $unit",
        numberWidth = numberWidth,
        withUnitWidth = if (index == 11) unitWidth else numberWidth,
      )
    }

  /** Captions sharing a row keep the gap; captions on different rows cannot read as one string. */
  private fun assertValueGaps(
    labels: Collection<PlacedWeeklyValueLabel>,
    gap: Float,
  ) {
    assertTrue(labels.isNotEmpty())
    listOf(true, false).forEach { topRow ->
      val row = labels.filter { it.topRow == topRow }.sortedBy { it.left }
      for (i in 0 until row.size - 1) {
        assertTrue(
          "caption ${row[i + 1].index} starts too close to ${row[i].index}",
          row[i + 1].left - (row[i].left + row[i].width) >= gap - delta,
        )
      }
    }
  }
}
