package com.nullnumber1.aifit.features.settings.acceptance

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeTop
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.rules.ExternalResource

/** Runs a test without the entrance motion of the screens. */
internal class NoEntranceMotion : ExternalResource() {
  private val resolver: ContentResolver
    get() = ApplicationProvider.getApplicationContext<Context>().contentResolver

  private var previous = 1f

  override fun before() {
    previous = animatorDurationScale(resolver)
    set(0f)
  }

  override fun after() = set(previous)

  private fun set(scale: Float) {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
  }
}

/**
 * Scrolls [screen] under its collapsing header and judges the header and the edge below it from the
 * pixels. The edge is the top of the node that reports a top fade, so the tests do not depend on
 * how the screen lays out its viewport.
 */
internal class HeaderEdgeStage(
  private val compose: ComposeContentTestRule,
  private val screen: @Composable () -> Unit,
) {
  private var theme by mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  fun open() {
    compose.setContent { AppTheme(theme) { Surface { screen() } } }
    compose.waitForIdle()
    assertEquals(0f, range().value(), "setup: the content is at its start")
    assertTrue(range().maxValue() > 0f, "setup: the content scrolls")
  }

  /** Collapses the header by hand and moves the edge below it to the middle of [text]. */
  fun scrollTo(text: String) {
    repeat(SWIPES) {
      compose.onAllNodes(Scrollable).onFirst().performTouchInput { swipeUp() }
      compose.waitForIdle()
    }
    // The header may still take a part of a scroll, so the distance is measured again.
    repeat(ATTEMPTS) { if (abs(distanceTo(text)) > 1f) scrollBy(distanceTo(text)) }
    assertEquals(0f, distanceTo(text), 1f, "setup: the edge cuts \"$text\"")
    assertTrue(range().value() > 0f, "setup: the content is scrolled")
  }

  fun scrollToStart() {
    repeat(ATTEMPTS) { if (range().value() > 0f) scrollBy(-range().value()) }
    assertEquals(0f, range().value(), "setup: the content is back at its start")
  }

  fun assertNoTopFade() = assertEquals(0, fadedAtTop().size, "faded top edges at the start")

  /** The cut content ends in the background of the header and is visible further inside. */
  fun assertTopFadesInEveryTheme() = inEveryTheme { name ->
    val faded = fadedAtTop()
    assertEquals(1, faded.size, "$name: faded top edges after scrolling")
    val bounds = faded.single().boundsInRoot
    val edge = ceil(bounds.top).toInt()
    assertTrue(edge > 0, "$name: the fade is at the top of the window, not below the header")
    val columns = ceil(bounds.left).toInt() until floor(bounds.right).toInt()
    val bitmap = capture()

    val cut =
      columns.windowed(NOISE_WINDOW).filter {
        meanDelta(bitmap, it, edge, edge - 1) > CHANNEL_TOLERANCE
      }
    assertTrue(
      cut.isEmpty(),
      "$name: a hard cut in ${cut.size} columns from ${cut.firstOrNull()} to " +
        "${cut.lastOrNull()}, rows $edge and ${edge - 1}",
    )
    val fade = edge until edge + px(AppTheme.spacing.xl.value)
    val visible = fade.maxOf { row -> columns.maxOf { delta(bitmap[it, row], bitmap[it, edge]) } }
    assertTrue(visible > CONTENT_DELTA, "$name: no content in the fade, the difference is $visible")
  }

  /**
   * Walks one column of the start margin, which holds no content, through the header and the
   * content below it. The background changes slowly along it; a tinted header adds a step at its
   * edge.
   */
  fun assertHeaderHasTheScreenBackgroundInEveryTheme() = inEveryTheme { name ->
    val bitmap = capture()
    val x = px(MARGIN_DP)
    val steps =
      (1 until bitmap.height / 2).filter {
        delta(bitmap[x, it - 1], bitmap[x, it]) > CHANNEL_TOLERANCE
      }
    assertTrue(steps.isEmpty(), "$name: the background changes abruptly at rows $steps")
  }

  private fun inEveryTheme(check: (String) -> Unit) = THEMES.forEach { (name, settings) ->
    compose.runOnIdle { theme = settings }
    compose.waitForIdle()
    check(name)
  }

  private fun distanceTo(text: String): Float {
    val target =
      compose.onAllNodes(hasText(text), useUnmergedTree = true).onFirst().fetchSemanticsNode()
    // Bounds in root are clipped to the viewport, so the middle is taken from the whole node.
    val middle = target.positionInRoot.y + target.size.height / 2f
    val edge = (fadedAtTop().firstOrNull() ?: scrollNode()).boundsInRoot.top
    return middle - edge
  }

  private fun scrollBy(distance: Float) {
    val scroll = checkNotNull(scrollNode().config[SemanticsActions.ScrollBy].action)
    compose.runOnIdle { scroll(0f, distance) }
    compose.waitForIdle()
  }

  private fun range() = scrollNode().config[SemanticsProperties.VerticalScrollAxisRange]

  private fun scrollNode(): SemanticsNode =
    compose.onAllNodes(Scrollable).onFirst().fetchSemanticsNode()

  private fun fadedAtTop(): List<SemanticsNode> =
    compose.onAllNodes(FadedAtTop, useUnmergedTree = true).fetchSemanticsNodes()

  private fun capture(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()

  private fun px(dp: Float): Int = with(compose.density) { dp.dp.roundToPx() }

  /** The mean of a few columns: the dither of the background differs more in single ones. */
  private fun meanDelta(bitmap: Bitmap, columns: List<Int>, first: Int, second: Int): Double =
    CHANNELS.maxOf { shift ->
      abs(
        columns.sumOf {
          (bitmap[it, first] shr shift and 0xFF) - (bitmap[it, second] shr shift and 0xFF)
        } / columns.size.toDouble(),
      )
    }

  private fun delta(first: Int, second: Int): Int = CHANNELS.maxOf {
    abs((first shr it and 0xFF) - (second shr it and 0xFF))
  }

  private companion object {
    const val SWIPES = 3
    const val ATTEMPTS = 5
    const val MARGIN_DP = 4f

    /** The background changes slowly from row to row, a hard line does not. */
    const val CHANNEL_TOLERANCE = 2

    /** A difference this large inside the fade can only be content. */
    const val CONTENT_DELTA = 16
    const val NOISE_WINDOW = 4

    val CHANNELS = listOf(16, 8, 0)
    val Scrollable = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    val FadedAtTop =
      SemanticsMatcher("fades its top edge") { it.config.getOrNull(ScrollEdgeFadeTop) == true }

    val THEMES =
      mapOf(
        "light" to ThemeSettings(mode = ThemeMode.Light),
        "dark" to ThemeSettings(mode = ThemeMode.Dark),
        "pure black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      )
  }
}
