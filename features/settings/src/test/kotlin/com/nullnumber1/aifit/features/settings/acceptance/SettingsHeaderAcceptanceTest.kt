package com.nullnumber1.aifit.features.settings.acceptance

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.settings.NoOpSettingsContent
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.previewSettingsUiState
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val TOLERANCE_PX = 1f
private const val COLOR_TOLERANCE = 16
private const val SWIPES = 3

/** The first section starts this far below the header (`AppTheme.spacing.m`) or further. */
private const val CONTENT_TOP_DP = 12f

/** Acceptance tests of #667 on Settings. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsHeaderAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val stage by lazy {
    HeaderStage(compose) { NoOpSettingsContent(previewSettingsUiState) }
  }

  @Test
  fun `a collapsed header stays collapsed when the font and the language change`() {
    assertStaysCollapsed(HeaderLook.Small, HeaderLook.Large)
  }

  @Test
  fun `a collapsed header stays collapsed when the font gets smaller again`() {
    assertStaysCollapsed(HeaderLook.Large, HeaderLook.Small)
  }

  @Test
  fun `an expanded header stays expanded when the font and the language change`() {
    stage.open(HeaderLook.Large)
    val expanded = headerEnd()

    stage.open(HeaderLook.Small)
    stage.recreate(HeaderLook.Large)

    assertHeader(expanded, "expanded header")
  }

  @Test
  fun `the header after the change looks like the one of a fresh scrolled screen`() {
    stage.open(HeaderLook.Small)
    collapse()
    stage.recreate(HeaderLook.Large)
    val scroll = scrollValue()
    val changed = capture()

    stage.open(HeaderLook.Large)
    collapse()
    scrollTo(scroll)
    val contentTop = CONTENT_TOP_DP * stage.context.resources.displayMetrics.density
    val header = (headerEnd() - contentTop).toInt()
    val fresh = capture()

    assertTrue(header > 0, "setup: the header has a height")
    assertEquals(0, differentPixels(changed, fresh, header), "pixels of the header that differ")
  }

  private fun assertStaysCollapsed(from: HeaderLook, to: HeaderLook) {
    stage.open(to)
    val expanded = headerEnd()
    collapse()
    val collapsed = headerEnd()
    assertTrue(collapsed < expanded, "setup: $collapsed px collapsed, $expanded px expanded")

    stage.open(from)
    collapse()
    stage.recreate(to)

    assertTrue(scrollValue() > 0f, "setup: the content is still scrolled")
    assertHeader(collapsed, "collapsed header")
  }

  private fun assertHeader(expected: Float, message: String) {
    val actual = headerEnd()
    assertTrue(abs(actual - expected) <= TOLERANCE_PX, "$message: $actual px, not $expected px")
  }

  private fun collapse() {
    repeat(SWIPES) {
      compose.onRoot().performTouchInput { swipeUp() }
      compose.waitForIdle()
    }
  }

  /**
   * Where the first section would start without scrolling. The content is padded by the height of
   * the header, so this moves with the lower edge of the header.
   */
  private fun headerEnd(): Float {
    val firstSection =
      compose
        .onAllNodesWithText(
          stage.context.getString(R.string.settings_coach),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .minOf { it.positionInRoot.y }
    return firstSection + scrollValue()
  }

  private fun content(): SemanticsNodeInteraction =
    compose
      .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
      .onFirst()

  private fun scrollValue(): Float =
    content().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

  private fun scrollTo(value: Float) {
    repeat(SWIPES) {
      val distance = value - scrollValue()
      content().performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, distance)) }
      compose.waitForIdle()
    }
    assertEquals(value, scrollValue(), TOLERANCE_PX / 2, "setup: the same scroll position")
  }

  private fun capture(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()

  private fun differentPixels(first: Bitmap, second: Bitmap, rows: Int): Int =
    (0 until rows).sumOf { y ->
      (0 until first.width).count { x -> differ(first.getPixel(x, y), second.getPixel(x, y)) }
    }

  private fun differ(first: Int, second: Int): Boolean =
    abs(Color.red(first) - Color.red(second)) > COLOR_TOLERANCE ||
      abs(Color.green(first) - Color.green(second)) > COLOR_TOLERANCE ||
      abs(Color.blue(first) - Color.blue(second)) > COLOR_TOLERANCE
}
