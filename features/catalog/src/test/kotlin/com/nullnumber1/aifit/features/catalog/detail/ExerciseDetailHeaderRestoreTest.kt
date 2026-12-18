package com.nullnumber1.aifit.features.catalog.detail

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
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A configuration change (font scale, locale) or a process restore must leave the exercise header
 * fully collapsed or fully expanded, never between the two rows with both titles drawn (#449).
 *
 * The expected heights come from a fresh screen rendered in the target configuration with no
 * restored state: its bar at the top of the content and after scrolling to the end. The restored
 * screen is then compared with these numbers, without scrolling it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailHeaderRestoreTest {

  @get:Rule val compose = createComposeRule()

  private data class Setup(val fontScale: Float, val locale: Locale)

  // Plain fields, not snapshot state: a new setup takes effect only when the screen is composed
  // anew, either fresh (a new generation) or from saved state, like an Activity recreation.
  private var setup = Setup(1f, EN)
  private var loadingFirst = false
  private var generation by mutableIntStateOf(0)
  private lateinit var loaded: MutableState<Boolean>
  private val restoration = StateRestorationTester(compose)

  @Test
  fun `collapsed header stays collapsed when the font grows`() =
    restore(Setup(1f, RU), Setup(2f, RU), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the font shrinks`() =
    restore(Setup(2f, RU), Setup(1f, RU), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the locale changes to Russian`() =
    restore(Setup(1f, EN), Setup(1f, RU), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the locale changes to English`() =
    restore(Setup(1f, RU), Setup(1f, EN), collapsed = true)

  @Test
  fun `expanded header stays expanded when the font grows`() =
    restore(Setup(1f, RU), Setup(2f, RU), collapsed = false)

  @Test
  fun `expanded header stays expanded when the font shrinks`() =
    restore(Setup(2f, RU), Setup(1f, RU), collapsed = false)

  @Test
  fun `expanded header stays expanded when the locale changes to Russian`() =
    restore(Setup(1f, EN), Setup(1f, RU), collapsed = false)

  @Test
  fun `expanded header stays expanded when the locale changes to English`() =
    restore(Setup(1f, RU), Setup(1f, EN), collapsed = false)

  @Test
  fun `header collapsed over unscrolled content expands after a restore that starts loading`() {
    val target = Setup(1f, EN)
    val (expanded, _) = referenceHeights(target)

    freshScreen(target)
    // Dragging the bar itself collapses it without scrolling the content.
    val bar = compose.onNodeWithTag(DETAIL_TOP_BAR_TAG)
    bar.performTouchInput { swipeUp(startY = bottom - 1f, endY = top) }
    compose.waitForIdle()
    assertTrue(barHeight() < expanded - TOLERANCE_PX, "the drag must collapse the bar first")

    loadingFirst = true
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    compose.onNodeWithText(NAME_EN).assertDoesNotExist()
    loaded.value = true
    compose.waitForIdle()

    assertEquals(0f, contentScroll(), "the content must start at the top")
    assertHeight(expanded, "expanded bar over content at the top")
  }

  private fun restore(start: Setup, target: Setup, collapsed: Boolean) {
    val (expanded, collapsedHeight) = referenceHeights(target)

    freshScreen(start)
    if (collapsed) {
      scrollToEnd()
      assertTrue(barHeight() < expanded, "the bar must collapse before the restore")
    }

    setup = target
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    if (collapsed) assertHeight(collapsedHeight, "collapsed bar after the restore")
    else assertHeight(expanded, "expanded bar after the restore")
  }

  /** Bar heights of a fresh screen in [target]: at the top and scrolled to the end. */
  private fun referenceHeights(target: Setup): Pair<Float, Float> {
    freshScreen(target)
    val expanded = barHeight()
    scrollToEnd()
    val collapsed = barHeight()
    assertTrue(collapsed < expanded, "reference: $collapsed collapsed, $expanded expanded")
    return expanded to collapsed
  }

  private fun freshScreen(next: Setup) {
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
    // The ViewModel names the exercise in the app language: the name switches with the locale.
    val name = if (current.locale == RU) NAME_RU else NAME_EN
    val state =
      if (ready.value) {
        sampleDetailContent.copy(
          exercise = sampleDetailContent.exercise.copy(id = "inchworm", name = name),
        )
      } else {
        ExerciseDetailUiState.Loading
      }
    CompositionLocalProvider(
      LocalContext provides context,
      LocalResources provides context.resources,
      LocalConfiguration provides configuration,
      LocalDensity provides density,
    ) {
      AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
  }

  private fun scrollToEnd() {
    compose.onNodeWithText(FOOTER).performScrollTo()
    compose.waitForIdle()
  }

  private fun barHeight(): Float =
    compose.onNodeWithTag(DETAIL_TOP_BAR_TAG).fetchSemanticsNode().size.height.toFloat()

  private fun contentScroll(): Float =
    compose
      .onNodeWithText(FOOTER)
      .fetchSemanticsNode()
      .let { node ->
        generateSequence(node) { it.parent }
          .firstNotNullOf { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
      }
      .value()

  private fun assertHeight(expected: Float, message: String) {
    val actual = barHeight()
    assertTrue(
      abs(actual - expected) <= TOLERANCE_PX,
      "$message: $actual px, expected $expected px",
    )
  }

  private companion object {
    val EN: Locale = Locale.ENGLISH
    val RU: Locale = Locale.forLanguageTag("ru")
    const val NAME_EN = "Inchworm"
    const val NAME_RU = "Наклон с переходом руками в упор лёжа и шагами ногами к рукам"
    const val FOOTER = "Drive through your heels."
    const val TOLERANCE_PX = 1f
  }
}
