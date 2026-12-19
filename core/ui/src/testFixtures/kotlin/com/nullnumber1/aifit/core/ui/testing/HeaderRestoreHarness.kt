package com.nullnumber1.aifit.core.ui.testing

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Font scale and app locale of one composition of a screen under [HeaderRestoreHarness]. */
data class HeaderSetup(val fontScale: Float, val locale: Locale) {
  companion object {
    val EN: Locale = Locale.ENGLISH
    val RU: Locale = Locale.forLanguageTag("ru")
  }
}

/**
 * Checks that a configuration change (font scale, locale) or a process restore leaves a collapsing
 * `TwoRowsTopAppBar` header fully collapsed or fully expanded, never between its two rows
 * (#449, #514).
 *
 * The expected heights come from a fresh screen rendered in the target configuration with no
 * restored state: its bar at the top of the content and after scrolling to [footer]. The restored
 * screen is then compared with these numbers without scrolling it. [screen] draws the screen for a
 * setup; `loaded = false` draws its loading state.
 */
class HeaderRestoreHarness(
  private val compose: ComposeContentTestRule,
  private val barTag: String,
  private val footer: String,
  private val screen: @Composable (setup: HeaderSetup, loaded: Boolean) -> Unit,
) {
  // Plain fields, not snapshot state: a new setup takes effect only when the screen is composed
  // anew, either fresh (a new generation) or from saved state, like an Activity recreation.
  private var setup = HeaderSetup(1f, HeaderSetup.EN)
  private var loadingFirst = false
  private var generation by mutableIntStateOf(0)
  private lateinit var loaded: MutableState<Boolean>
  private val restoration = StateRestorationTester(compose)

  /** Restores the screen from [start] into [target] with the header collapsed or expanded. */
  fun restore(start: HeaderSetup, target: HeaderSetup, collapsed: Boolean) {
    val (expanded, collapsedHeight) = referenceHeights(target)

    freshScreen(start)
    if (collapsed) {
      scrollToEnd()
      assertTrue("the bar must collapse before the restore", barHeight() < expanded)
    }

    setup = target
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    if (collapsed) assertHeight(collapsedHeight, "collapsed bar after the restore")
    else assertHeight(expanded, "expanded bar after the restore")
  }

  /**
   * Collapses the header by dragging the bar itself, so the content stays at the top, then restores
   * the screen through its loading state: the bar must end expanded over the content.
   */
  fun restoreThroughLoading(target: HeaderSetup) {
    val (expanded, _) = referenceHeights(target)

    freshScreen(target)
    compose.onNodeWithTag(barTag).performTouchInput { swipeUp(startY = bottom - 1f, endY = top) }
    compose.waitForIdle()
    assertTrue("the drag must collapse the bar first", barHeight() < expanded - TOLERANCE_PX)

    loadingFirst = true
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    compose.onNodeWithText(footer).assertDoesNotExist()
    loaded.value = true
    compose.waitForIdle()

    assertEquals("the content must start at the top", 0f, contentScroll(), 0f)
    assertHeight(expanded, "expanded bar over content at the top")
  }

  /** Bar heights of a fresh screen in [target]: at the top and scrolled to the end. */
  private fun referenceHeights(target: HeaderSetup): Pair<Float, Float> {
    freshScreen(target)
    val expanded = barHeight()
    scrollToEnd()
    val collapsed = barHeight()
    assertTrue("reference: $collapsed collapsed, $expanded expanded", collapsed < expanded)
    return expanded to collapsed
  }

  private fun freshScreen(next: HeaderSetup) {
    setup = next
    loadingFirst = false
    if (generation == 0) {
      generation = 1
      restoration.setContent { key(generation) { Host() } }
    } else {
      generation++
    }
    compose.waitForIdle()
  }

  @Composable
  private fun Host() {
    val current = setup
    val base = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val configuration =
      remember(current) {
        Configuration(baseConfiguration).apply {
          setLocale(current.locale)
          fontScale = current.fontScale
        }
      }
    val context = remember(configuration) { base.createConfigurationContext(configuration) }
    val density = Density(LocalDensity.current.density, current.fontScale)
    val ready = remember { mutableStateOf(!loadingFirst) }
    loaded = ready
    CompositionLocalProvider(
      LocalContext provides context,
      LocalResources provides context.resources,
      LocalConfiguration provides configuration,
      LocalDensity provides density,
    ) {
      AppTheme { Surface { screen(current, ready.value) } }
    }
  }

  private fun scrollToEnd() {
    compose.onNodeWithText(footer).performScrollTo()
    compose.waitForIdle()
  }

  private fun barHeight(): Float =
    compose.onNodeWithTag(barTag).fetchSemanticsNode().size.height.toFloat()

  private fun contentScroll(): Float =
    compose
      .onNodeWithText(footer)
      .fetchSemanticsNode()
      .let { node ->
        generateSequence(node) { it.parent }
          .firstNotNullOf { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
      }
      .value()

  private fun assertHeight(expected: Float, message: String) {
    val actual = barHeight()
    assertTrue(
      "$message: $actual px, expected $expected px",
      abs(actual - expected) <= TOLERANCE_PX,
    )
  }

  private companion object {
    const val TOLERANCE_PX = 1f
  }
}
