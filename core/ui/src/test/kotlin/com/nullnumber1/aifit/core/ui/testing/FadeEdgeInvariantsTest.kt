package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The shared fade-edge check itself: it must accept a fade that ends in the background behind a
 * transparent neighbour, and reject a neighbour that paints its own tint at the boundary.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class FadeEdgeInvariantsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a fade over a transparent neighbour passes`() {
    render(FadeEdge.Top)
    compose.assertFadeMeetsNeighbour(FADE, NEIGHBOUR, FadeEdge.Top)
  }

  @Test
  fun `a fade over a tinted neighbour fails`() {
    render(FadeEdge.Top, tinted = true)
    val failure = failureOf { compose.assertFadeMeetsNeighbour(FADE, NEIGHBOUR, FadeEdge.Top) }
    check(failure.contains("does not meet")) { "a tinted neighbour was accepted: $failure" }
  }

  @Test
  fun `the bottom edge compares the last fade row`() {
    render(FadeEdge.Bottom)
    compose.assertFadeMeetsNeighbour(FADE, NEIGHBOUR, FadeEdge.Bottom)
  }

  @Test
  fun `content touching the boundary row is skipped`() {
    render(FadeEdge.Top, boundaryContent = true)
    compose.assertFadeMeetsNeighbour(FADE, NEIGHBOUR, FadeEdge.Top)
  }

  @Test
  fun `a missing fade is reported`() {
    render(FadeEdge.Top, overflowing = false)
    val failure = failureOf { compose.assertFadeMeetsNeighbour(FADE, NEIGHBOUR, FadeEdge.Top) }
    check(failure.contains("is not faded")) { "an inactive fade was accepted: $failure" }
    compose.assertNoFadeAtEdge(FADE, FadeEdge.Top)
  }

  @Test
  fun `a scroll-edge fade does not hide clipped text from the overflow check`() {
    render(FadeEdge.Bottom)
    val viewport = compose.onNodeWithTag(FADE, useUnmergedTree = true).fetchSemanticsNode()
    check(viewport.config.getOrNull(FadedOverflow) == null) {
      "fadeOverflowToBackground marks its viewport as faded text, so the layout guards skip it"
    }
  }

  private fun failureOf(block: () -> Unit): String =
    runCatching(block).exceptionOrNull()?.message.orEmpty()

  private fun render(
    edge: FadeEdge,
    tinted: Boolean = false,
    boundaryContent: Boolean = false,
    overflowing: Boolean = true,
  ) {
    compose.setContent { EdgeScreen(edge, tinted, boundaryContent, overflowing) }
    compose.waitForIdle()
  }

  companion object {
    private const val FADE = "fade"
    private const val NEIGHBOUR = "neighbour"
  }
}

@Composable
private fun EdgeScreen(
  edge: FadeEdge,
  tinted: Boolean,
  boundaryContent: Boolean,
  overflowing: Boolean,
) {
  var geometry by remember { mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero)) }
  AppTheme {
    // The painter reads the palette, so it must be created inside the theme the screen uses.
    val painter = rememberTonalBackgroundPainter()
    TonalBackground(Modifier.fillMaxSize(), onGeometry = { geometry = it }) {
      Column {
        if (edge == FadeEdge.Top) {
          Neighbour(tinted, boundaryContent, Alignment.BottomStart)
          Viewport(edge, overflowing, painter, geometry)
        } else {
          Viewport(edge, overflowing, painter, geometry)
          Neighbour(tinted, boundaryContent, Alignment.TopStart)
        }
      }
    }
  }
}

@Composable
private fun Neighbour(tinted: Boolean, boundaryContent: Boolean, alignment: Alignment) {
  Box(
    Modifier.fillMaxWidth()
      .height(120.dp)
      .then(if (tinted) Modifier.background(Color(0xFF00A0F0)) else Modifier)
      .testTag("neighbour"),
  ) {
    if (boundaryContent) {
      Text("Boundary", modifier = Modifier.align(alignment).background(Color(0xFF102030)))
    }
  }
}

@Composable
private fun Viewport(
  edge: FadeEdge,
  overflowing: Boolean,
  painter: TonalBackgroundPainter,
  geometry: TonalBackgroundGeometry,
) {
  var origin by remember { mutableStateOf(Offset.Zero) }
  Box(
    Modifier.fillMaxWidth()
      .height(220.dp)
      .onGloballyPositioned { origin = it.positionInWindow() }
      .fadeOverflowToBackground(
        overflowing,
        painter,
        geometry.size,
        origin - geometry.origin,
        fromTop = edge == FadeEdge.Top,
      )
      .testTag("fade"),
  ) {
    Box(Modifier.fillMaxSize().background(Color(0xFFE0E0E0)))
  }
}
