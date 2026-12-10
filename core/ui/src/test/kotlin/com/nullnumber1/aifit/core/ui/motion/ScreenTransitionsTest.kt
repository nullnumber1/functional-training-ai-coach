package com.nullnumber1.aifit.core.ui.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Screen transitions of [ScreenNavDisplay] (DESIGN.md, «Переходы экранов»). The incoming screen is
 * opaque red and the outgoing one transparent or blue, so a pixel tells which screen is visible.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ScreenTransitionsTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private val input = DirectNavigationEventInput()
  private val backStack = mutableStateListOf<String>()
  private var surface = Color.Unspecified

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `predictive back shows the outgoing screen as a card that follows a left-edge gesture`() {
    start(ThemeMode.Light, LIST, DETAIL)
    seekBack(NavigationEvent.EDGE_LEFT)

    val root = rootBounds()
    val card = cardBounds()
    val scale = card.width / root.width
    assertTrue("card scale $scale must be between 0.9 and 1", scale > 0.9f && scale < 0.99f)
    assertTrue("card must shift right with the gesture", card.center.x > root.center.x + 1f)
    assertCardSurface(card)
  }

  @Test
  fun `predictive back from the right edge shifts the card left`() {
    start(ThemeMode.Light, LIST, DETAIL)
    seekBack(NavigationEvent.EDGE_RIGHT)

    val card = cardBounds()
    assertTrue("card must shift left with the gesture", card.center.x < rootBounds().center.x - 1f)
    assertCardSurface(card)
  }

  @Test
  fun `cancelling the gesture brings the card back without a jump`() {
    start(ThemeMode.Light, LIST, DETAIL)
    seekBack(NavigationEvent.EDGE_LEFT)
    var previous = cardBounds().width / rootBounds().width

    compose.runOnIdle { input.backCancelled() }
    repeat(SETTLE_FRAMES) {
      compose.mainClock.advanceTimeByFrame()
      compose.onRoot().captureToImage()
      val scale = cardBounds().width / rootBounds().width
      assertTrue("scale went back from $previous to $scale", scale >= previous - EPSILON)
      assertTrue("scale jumped from $previous to $scale", scale - previous < MAX_STEP)
      previous = scale
    }
    assertEquals(1f, previous, EPSILON)
    assertEquals(listOf(LIST, DETAIL), backStack.toList())
  }

  @Test
  fun `predictive back card light`() = captureCard(ThemeMode.Light, "predictive_back_card_light")

  @Test fun `predictive back card dark`() = captureCard(ThemeMode.Dark, "predictive_back_card_dark")

  @Test
  fun `opening a tab fades through without two visible screens`() {
    start(ThemeMode.Light, LIST)
    compose.runOnIdle { backStack.add(TAB) }
    assertNeverBothVisible()
    assertEquals(BLUE, centerPixel())
  }

  @Test
  fun `leaving a tab fades through without two visible screens`() {
    start(ThemeMode.Light, LIST, TAB)
    compose.runOnIdle { backStack.removeAt(backStack.lastIndex) }
    assertNeverBothVisible()
    assertEquals(RED, centerPixel())
  }

  @Test
  fun `forward and back never show two translucent screens together`() {
    start(ThemeMode.Light, LIST)
    compose.runOnIdle { backStack.add(OPAQUE_DETAIL) }
    assertNeverBothVisible()
    compose.runOnIdle { backStack.removeAt(backStack.lastIndex) }
    assertNeverBothVisible()
  }

  private fun captureCard(mode: ThemeMode, name: String) {
    start(mode, LIST, DETAIL)
    seekBack(NavigationEvent.EDGE_LEFT)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun start(mode: ThemeMode, vararg keys: String) {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    backStack.addAll(keys)
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        surface = MaterialTheme.colorScheme.surface
        val owner = checkNotNull(LocalNavigationEventDispatcherOwner.current)
        DisposableEffect(owner) {
          owner.navigationEventDispatcher.addInput(input)
          onDispose { owner.navigationEventDispatcher.removeInput(input) }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
          ScreenNavDisplay(
            backStack = backStack,
            onBack = { backStack.removeAt(backStack.lastIndex) },
            entryProvider =
              entryProvider {
                entry(LIST) { Box(Modifier.fillMaxSize().background(RED_COLOR)) }
                entry(DETAIL) {
                  Box(Modifier.fillMaxSize().testTag(CARD), contentAlignment = Alignment.Center) {
                    Text("Exercise card", color = MaterialTheme.colorScheme.onSurface)
                  }
                }
                entry(OPAQUE_DETAIL) {
                  Box(Modifier.fillMaxSize().testTag(CARD).background(BLUE_COLOR))
                }
                entry(TAB, metadata = TabTransitionMetadata) {
                  Box(Modifier.fillMaxSize().background(BLUE_COLOR))
                }
              },
          )
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.autoAdvance = false
  }

  /**
   * Starts a back gesture from [edge] and drags it to half progress in small steps, like a finger
   * does. The capture at the end draws the frame, so layer transforms reach the semantics bounds.
   */
  private fun seekBack(edge: Int) {
    compose.runOnIdle { input.backStarted(NavigationEvent(swipeEdge = edge, progress = 0f)) }
    for (step in 1..GESTURE_STEPS) {
      val progress = HALF * step / GESTURE_STEPS
      compose.runOnIdle {
        input.backProgressed(NavigationEvent(swipeEdge = edge, progress = progress))
      }
      repeat(FRAMES_PER_STEP) { compose.mainClock.advanceTimeByFrame() }
    }
    compose.onRoot().captureToImage()
  }

  private fun assertCardSurface(card: Rect) {
    val corner = with(compose.density) { CORNER_PROBE.toPx() }
    val pixels = compose.onRoot().captureToImage().toPixelMap()
    val inside = pixels[(card.left + corner).toInt(), (card.top + corner).toInt()]
    assertEquals(
      "the card has its own surface under the content",
      surface.toArgb(),
      inside.toArgb(),
    )
    val outside = pixels[card.left.toInt() + 1, card.top.toInt() + 1]
    assertEquals("the rounded corner shows the screen under the card", RED, outside.toArgb())
  }

  /** Every 16 ms frame of the running transition: red and blue are never both on screen. */
  private fun assertNeverBothVisible() {
    repeat(SETTLE_FRAMES) { frame ->
      compose.mainClock.advanceTimeByFrame()
      val pixel = centerPixel()
      val red = (pixel shr RED_SHIFT) and CHANNEL
      val blue = pixel and CHANNEL
      assertFalse(
        "frame $frame shows both screens: ${Integer.toHexString(pixel)}",
        red > 0 && blue > 0,
      )
    }
  }

  private fun centerPixel(): Int {
    val pixels = compose.onRoot().captureToImage().toPixelMap()
    return pixels[pixels.width / 2, pixels.height / 2].toArgb()
  }

  private fun rootBounds(): Rect = compose.onRoot().fetchSemanticsNode().boundsInRoot

  private fun cardBounds(): Rect = compose.onNodeWithTag(CARD).fetchSemanticsNode().boundsInRoot

  private companion object {
    const val LIST = "list"
    const val DETAIL = "detail"
    const val OPAQUE_DETAIL = "opaque-detail"
    const val TAB = "tab"
    const val CARD = "card"
    const val HALF = 0.5f
    const val GESTURE_STEPS = 5
    const val FRAMES_PER_STEP = 3
    const val SETTLE_FRAMES = 40
    const val EPSILON = 0.002f
    const val MAX_STEP = 0.03f
    const val RED_SHIFT = 16
    const val CHANNEL = 0xFF
    val CORNER_PROBE = 16.dp
    val RED_COLOR = Color(0xFFFF0000)
    val BLUE_COLOR = Color(0xFF0000FF)
    val RED = RED_COLOR.toArgb()
    val BLUE = BLUE_COLOR.toArgb()
  }
}
