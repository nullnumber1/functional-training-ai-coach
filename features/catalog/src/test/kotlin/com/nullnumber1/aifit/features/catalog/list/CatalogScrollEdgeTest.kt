package com.nullnumber1.aifit.features.catalog.list

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoFadeAtEdge
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Scrolled Exercises: rows pass under the pinned search and filters without a hard cut, and the
 * collapsed header stays on the screen background instead of a band of its own.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogScrollEdgeTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Before
  fun skipEntranceMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test fun `top fade meets the pinned filters at font scale one`() = checkTopFade()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `top fade meets the pinned filters at font scale two`() = checkTopFade()

  @Test
  fun `collapsed header has no colour step in light`() =
    checkHeaderBackground(ThemeSettings(mode = ThemeMode.Light))

  @Test
  fun `collapsed header has no colour step in dark`() =
    checkHeaderBackground(ThemeSettings(mode = ThemeMode.Dark))

  @Test
  fun `collapsed header has no colour step in pure black`() =
    checkHeaderBackground(ThemeSettings(mode = ThemeMode.Dark, pureBlack = true))

  @Test fun scrolledEnFont1() = capture("catalog_scrolled_en_font_1")

  @Test @Config(fontScale = 2f) fun scrolledEnFont2() = capture("catalog_scrolled_en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun scrolledRuFont1() = capture("catalog_scrolled_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun scrolledRuFont2() = capture("catalog_scrolled_ru_font_2")

  private fun checkTopFade() {
    render()
    compose.assertNoFadeAtEdge(EXERCISES_LIST_TAG, FadeEdge.Top)
    compose.assertScrollEdgeFade(EXERCISES_LIST_TAG, FILTERS_BUTTON_TAG, FadeEdge.Top)
  }

  /**
   * Walks one column of the start margin, which holds no content, from the top of the window to the
   * list. The tonal background changes slowly along it; a tinted header adds a step at its edge.
   */
  private fun checkHeaderBackground(theme: ThemeSettings) {
    settings.value = theme
    render()
    scrollDown()
    val list = compose.onNodeWithTag(EXERCISES_LIST_TAG).fetchSemanticsNode().boundsInRoot
    val x = with(compose.density) { 4.dp.roundToPx() }
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val steps =
      (1 until list.top.toInt()).filter { y ->
        channelDelta(bitmap[x, y - 1], bitmap[x, y]) > CHANNEL_TOLERANCE
      }
    assertTrue(steps.isEmpty(), "the background changes abruptly at rows $steps, list at $list")
  }

  private fun capture(name: String) {
    render()
    scrollDown()
    CAPTURED_THEMES.forEach { (suffix, theme) ->
      settings.value = theme
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
    compose.assertContrastGuardAcrossThemes(settings)
  }

  /** A real drag collapses the header first; the jump then puts several rows above the edge. */
  private fun scrollDown() {
    compose.onNodeWithTag(EXERCISES_LIST_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()
    compose
      .onNodeWithTag(EXERCISES_LIST_TAG)
      .performScrollToNode(hasText("Exercise ${ROW_COUNT - 5}"))
    compose.waitForIdle()
  }

  private fun render() {
    val rows =
      List(ROW_COUNT) { index ->
        ExerciseRowUi(
          id = "row_$index",
          name = "Exercise $index",
          pattern = MovementPattern.Squat,
          equipment = emptyList(),
          custom = false,
          available = true,
        )
      }
    val state = sampleCatalogContent().copy(rows = rows, suggestions = emptyList())
    compose.setContent {
      AppTheme(settings.value) { CatalogContent(state, {}, {}, {}, {}, {}, {}, {}) }
    }
    compose.waitForIdle()
  }

  private fun channelDelta(first: Int, second: Int): Int =
    listOf(16, 8, 0).maxOf { shift ->
      abs((first shr shift and 0xFF) - (second shr shift and 0xFF))
    }

  private companion object {
    const val ROW_COUNT = 30

    /** Per-channel tolerance: the tonal background changes slowly, a hard line does not. */
    const val CHANNEL_TOLERANCE = 2

    val CAPTURED_THEMES =
      listOf(
        "light" to ThemeSettings(mode = ThemeMode.Light),
        "dark" to ThemeSettings(mode = ThemeMode.Dark),
        "pure_black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      )
  }
}
