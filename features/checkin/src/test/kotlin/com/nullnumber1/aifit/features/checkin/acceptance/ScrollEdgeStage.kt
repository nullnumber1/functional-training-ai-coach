package com.nullnumber1.aifit.features.checkin.acceptance

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.graphics.get
import androidx.core.view.WindowInsetsCompat
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertNoFadeAtEdge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Per-channel tolerance: the tonal background changes slowly, a cut through content does not. */
private const val CHANNEL_TOLERANCE = 2

/** Columns averaged against the dither of the background. */
private const val NOISE_WINDOW = 4

/** A difference this large inside the fade can only be content, not the background gradient. */
private const val CONTENT_DELTA = 16

private const val STATUS_BAR_DP = 48
private const val CUTOUT_DP = 48

internal val EdgeThemes =
  mapOf(
    "light" to ThemeSettings(mode = ThemeMode.Light),
    "dark" to ThemeSettings(mode = ThemeMode.Dark),
    "pure black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
  )

/**
 * Draws [screen] under a status bar and judges the edges of its scroll viewport from the pixels.
 * The viewport is the node tagged [scrollTag].
 */
internal class ScrollEdgeStage(
  private val compose: ComposeContentTestRule,
  private val scrollTag: String,
  private val screen: @Composable () -> Unit,
) {
  private var theme by mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  /** Shows the screen; [sideCutout] adds a display cutout at the left, as in landscape. */
  fun open(sideCutout: Boolean = false) {
    val statusBar = px(STATUS_BAR_DP)
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBar, 0, 0))
        .setInsets(
          WindowInsetsCompat.Type.displayCutout(),
          if (sideCutout) Insets.of(px(CUTOUT_DP), 0, 0, 0) else Insets.of(0, statusBar, 0, 0),
        )
        .build()
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme(theme) { Surface { screen() } }
      }
    }
    compose.waitForIdle()
    assertTrue(viewport().top >= statusBar, "setup: the viewport starts below the status bar")
    if (sideCutout) assertTrue(viewport().left >= px(CUTOUT_DP), "setup: the cutout is applied")
  }

  fun show(settings: ThemeSettings) {
    compose.runOnIdle { theme = settings }
    compose.waitForIdle()
  }

  /** Scrolls until the top edge of the viewport cuts [target] through its middle. */
  fun cutWithTopEdge(target: () -> SemanticsNode) {
    scrollBy(middleOf(target()) - viewport().top)
    assertEquals(viewport().top, middleOf(target()), 1f, "setup: the edge cuts the content")
  }

  fun scrollToStart() = scrollBy(-range().value())

  fun scrollToMiddle() =
    // Whole pixels: a fraction is carried over and stops the next scroll a pixel before the end.
    scrollBy(floor(range().maxValue() / 2f) - range().value())

  fun scrollToEnd() {
    scrollBy(range().maxValue() - range().value())
    assertEquals(range().maxValue(), range().value(), "setup: the end is reached")
  }

  fun assertNothingToScroll() = assertEquals(0f, range().maxValue(), "setup: the content fits")

  fun assertHasContentBelow() =
    assertTrue(range().value() < range().maxValue(), "setup: more content is below the edge")

  /** The cut content ends in the background and is still visible further inside the viewport. */
  fun assertTopFades(where: String) {
    val bitmap = capture()
    val edge = ceil(viewport().top).toInt()
    assertRowsMatch(bitmap, edge, edge - 1, "$where: the top edge")
    val fade = (edge until edge + px(AppTheme.spacing.xl.value.roundToInt()))
    val visible = fade.maxOf { row -> columns().maxOf { delta(bitmap[it, row], bitmap[it, edge]) } }
    assertTrue(
      visible > CONTENT_DELTA,
      "$where: no content in the fade, the difference is $visible",
    )
  }

  fun assertBottomFades(where: String) {
    val edge = floor(viewport().bottom).toInt()
    assertRowsMatch(capture(), edge - 1, edge, "$where: the bottom edge")
  }

  fun assertNoFade(edge: FadeEdge) = compose.assertNoFadeAtEdge(scrollTag, edge)

  fun viewport(): Rect = scrollNode().boundsInRoot

  /** The override of the insets adds a root of its own; the inner one holds the screen. */
  fun capture(): Bitmap = compose.onAllNodes(isRoot())[1].captureToImage().asAndroidBitmap()

  fun px(dp: Int): Int = with(compose.density) { dp.dp.roundToPx() }

  /**
   * Compares the means of [NOISE_WINDOW] neighbouring columns: the dither of the overlapping
   * background gradients differs by more than the tolerance in single columns, a cut does not end
   * after one of them.
   */
  private fun assertRowsMatch(bitmap: Bitmap, inside: Int, outside: Int, message: String) {
    val cut =
      columns()
        .windowed(NOISE_WINDOW)
        .filter { meanDelta(bitmap, it, inside, outside) > CHANNEL_TOLERANCE }
        .map { it.first() }
    assertTrue(
      cut.isEmpty(),
      "$message is a hard cut in ${cut.size} columns from ${cut.firstOrNull()} to " +
        "${cut.lastOrNull()}, rows $inside and $outside",
    )
  }

  private fun columns(): IntRange =
    viewport().let { ceil(it.left).toInt() until floor(it.right).toInt() }

  private fun scrollBy(distance: Float) {
    val before = range().value()
    val scroll = checkNotNull(scrollNode().config[SemanticsActions.ScrollBy].action)
    compose.runOnIdle { scroll(0f, distance) }
    compose.waitForIdle()
    assertEquals(before + distance, range().value(), 1f, "setup: the screen scrolls that far")
  }

  private fun range() = scrollNode().config[SemanticsProperties.VerticalScrollAxisRange]

  private fun scrollNode(): SemanticsNode =
    compose.onNodeWithTag(scrollTag, useUnmergedTree = true).fetchSemanticsNode()

  /** Bounds in root are clipped to the viewport, so the middle is taken from the whole node. */
  private fun middleOf(node: SemanticsNode): Float = node.positionInRoot.y + node.size.height / 2f

  private fun meanDelta(bitmap: Bitmap, columns: List<Int>, first: Int, second: Int): Double =
    listOf(16, 8, 0).maxOf { shift ->
      abs(
        columns.sumOf {
          (bitmap[it, first] shr shift and 0xFF) - (bitmap[it, second] shr shift and 0xFF)
        } / columns.size.toDouble(),
      )
    }

  private fun delta(first: Int, second: Int): Int =
    listOf(16, 8, 0).maxOf { shift ->
      abs((first shr shift and 0xFF) - (second shr shift and 0xFF))
    }
}
