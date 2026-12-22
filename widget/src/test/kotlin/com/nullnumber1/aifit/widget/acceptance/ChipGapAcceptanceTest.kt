package com.nullnumber1.aifit.widget.acceptance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.unit.DpSize
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.widget.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EN = "en-420dpi"
private const val RU = "ru-420dpi"
private const val SIDE_TOLERANCE_DP = 1f

/**
 * Acceptance tests of #661: the gap between two chips shows the background of the widget. They look
 * at the drawn pixels, so it does not matter which view the gap belongs to.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN, application = LiveWidgetApp::class)
class ChipGapAcceptanceTest {
  private val app: LiveWidgetApp
    get() = ApplicationProvider.getApplicationContext()

  private val context: Context
    get() = app

  private val density: Float
    get() = context.resources.displayMetrics.density

  private val threeKinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon)
  private var openHost: LiveWidgetHost? = null

  @AfterTest
  fun closeHost() {
    openHost?.close()
  }

  @Test fun `the chips are apart in a 2x2 cell in English`() = assertGaps(listOf(twoByTwo))

  @Test fun `the chips are apart in a 3x2 cell in English`() = assertGaps(listOf(threeByTwo))

  @Test fun `the chips are apart in a 4x2 cell in English`() = assertGaps(listOf(fourByTwo))

  @Test
  @Config(qualifiers = RU)
  fun `the chips are apart in every cell in Russian`() =
    assertGaps(listOf(twoByTwo, threeByTwo, fourByTwo))

  @Test
  @Config(fontScale = 2f)
  fun `the chips are apart at font scale two in English`() = assertGaps(listOf(fourByTwo))

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `the chips are apart at font scale two in Russian`() = assertGaps(listOf(fourByTwo))

  @Test fun `the text of every chip has the same padding on both sides`() = assertEvenPadding()

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `the text of every chip has the same padding at font scale two in Russian`() =
    assertEvenPadding()

  @Test fun `the chips fit the row in English`() = assertFitsRow()

  @Test @Config(qualifiers = RU) fun `the chips fit the row in Russian`() = assertFitsRow()

  @Test
  @Config(fontScale = 2f)
  fun `the chips fit the row at font scale two in English`() = assertFitsRow()

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `the chips fit the row at font scale two in Russian`() = assertFitsRow()

  @Test
  fun `a single block shows one chip at the start of the row and nothing after it`() {
    listOf(twoByTwo, threeByTwo, fourByTwo).forEach { cell ->
      val row = row(renderScene(context, sceneWorkout(blockKinds = threeKinds.take(1)), cell))
      assertEquals(listOf("Warm-up"), row.texts.map { it.text }, "$cell")
      assertEquals(1, row.shapes().size, "$cell: painted parts of the row")
      val left = row.shapes().single().start
      assertTrue(abs(left - CONTENT_PADDING_DP) <= SIDE_TOLERANCE_DP, "$cell: starts at ${left}dp")
    }
  }

  @Test
  fun `the gaps are right after blocks are added to the workout`() {
    app.store(sceneWorkout(ENGLISH_TITLE, blockKinds = threeKinds.take(1)))
    val host = LiveWidgetHost(app, threeByTwo).also { openHost = it }
    host.start("Warm-up")

    app.store(sceneWorkout(ENGLISH_TITLE, blockKinds = threeKinds.take(2)))
    host.update()
    host.assertShows("Strength")
    val two = row(assertNotNull(host.scene(), "setup: no views"))

    app.store(sceneWorkout(ENGLISH_TITLE, blockKinds = threeKinds))
    host.update()
    host.assertShows("Metcon")
    val three = row(assertNotNull(host.scene(), "setup: no views"))

    assertEquals(listOf("Warm-up", "Strength"), two.texts.map { it.text })
    assertRowGaps(two, "two blocks")
    assertEquals(listOf("Warm-up", "Strength", "Metcon"), three.texts.map { it.text })
    assertRowGaps(three, "three blocks")
  }

  private fun assertGaps(cells: List<DpSize>) {
    cells.forEach { cell ->
      assertRowGaps(row(renderScene(context, sceneWorkout(), cell)), "$cell")
    }
  }

  private fun assertRowGaps(row: ChipRow, case: String) {
    assertTrue(row.texts.size > 1, "setup: one chip in $case")
    row.texts.zipWithNext().forEach { (left, right) ->
      val gap = row.clearWidth(left.area.right, right.area.left)
      assertTrue(
        gap >= MIN_GAP_DP - ROUNDING_DP,
        "$case: ${gap}dp between ${left.text} and ${right.text}",
      )
    }
  }

  private fun assertEvenPadding() {
    val row = row(renderScene(context, sceneWorkout(), fourByTwo))
    assertTrue(row.texts.size > 1, "setup: one chip")
    val shapes = row.shapes()
    val sides =
      row.texts.map { text ->
        val chip = shapes.first { text.area.left >= it.start && text.area.right <= it.endInclusive }
        Triple(text.text, text.area.left - chip.start, chip.endInclusive - text.area.right)
      }
    val uneven = sides.filter { (_, left, right) -> abs(left - right) > SIDE_TOLERANCE_DP }
    assertEquals(emptyList(), uneven, "padding before and after the text")
  }

  /** Whole labels inside the content padding, and no block is lost without a count. */
  private fun assertFitsRow() {
    listOf(twoByTwo, threeByTwo, fourByTwo).forEach { cell ->
      val scene = renderScene(context, sceneWorkout(), cell)
      scene.assertSound("$cell")
      val row = row(scene)
      assertTrue(row.texts.isNotEmpty(), "$cell: no chips")
      val end = row.shapes().last().endInclusive
      val limit = cell.width.value - CONTENT_PADDING_DP + SIDE_TOLERANCE_DP
      assertTrue(end <= limit, "$cell: the row ends at ${end}dp")
    }
  }

  private fun row(scene: WidgetScene): ChipRow {
    val kinds =
      listOf(
          R.string.widget_block_warmup,
          R.string.widget_block_strength,
          R.string.widget_block_metcon,
          R.string.widget_block_mobility,
        )
        .map { context.getString(it) }
    val counts =
      (1..4).map { context.resources.getQuantityString(R.plurals.widget_more_blocks, it, it) }
    val texts = scene.texts.filter { it.text in kinds + counts }.sortedBy { it.area.left }
    return ChipRow(scene, texts, density)
  }
}

/** The drawn row of chips. A column is clear when it shows only the background of the widget. */
private class ChipRow(scene: WidgetScene, val texts: List<SceneText>, private val density: Float) {
  private val clear: List<Boolean>

  init {
    val root = scene.root
    val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
    root.draw(Canvas(bitmap))
    val top = texts.maxOfOrNull { it.area.top } ?: 0f
    val bottom = texts.minOfOrNull { it.area.bottom } ?: 0f
    val rows = (top * density).roundToInt() until (bottom * density).roundToInt()
    val background = bitmap.getPixel((CONTENT_PADDING_DP * density / 2).roundToInt(), rows.first)
    clear = (0 until bitmap.width).map { x -> rows.all { bitmap.getPixel(x, it) == background } }
  }

  /** The widest clear strip between two horizontal positions in dp. */
  fun clearWidth(from: Float, to: Float): Float {
    var widest = 0
    var current = 0
    for (x in (from * density).roundToInt() until (to * density).roundToInt()) {
      current = if (clear[x]) current + 1 else 0
      widest = maxOf(widest, current)
    }
    return widest / density
  }

  /** Start and end in dp of every painted part of the row, from left to right. */
  fun shapes(): List<ClosedFloatingPointRange<Float>> {
    val edges = (0..clear.size).filter { x -> isClear(x - 1) != isClear(x) }
    return edges.chunked(2).map { (start, end) -> start / density..end / density }
  }

  private fun isClear(x: Int): Boolean = clear.getOrElse(x) { true }
}
