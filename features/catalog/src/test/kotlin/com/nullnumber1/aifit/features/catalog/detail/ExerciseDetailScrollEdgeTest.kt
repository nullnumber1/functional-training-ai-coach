package com.nullnumber1.aifit.features.catalog.detail

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoFadeAtEdge
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.testing.scrollUnderTopEdge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Scrolled exercise detail: content passes under the collapsed header without a hard cut, and the
 * header stays on the screen background (#655).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailScrollEdgeTest {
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

  @Test fun `top fade meets the header at font scale one`() = checkTopFade()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `top fade meets the header at font scale two`() = checkTopFade()

  @Test fun scrolledEnFont1() = capture("exercise_detail_scrolled_en_font_1")

  @Test
  @Config(fontScale = 2f)
  fun scrolledEnFont2() = capture("exercise_detail_scrolled_en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun scrolledRuFont1() = capture("exercise_detail_scrolled_ru_font_1", ::russianStep)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun scrolledRuFont2() = capture("exercise_detail_scrolled_ru_font_2", ::russianStep)

  private fun checkTopFade() {
    render()
    compose.assertNoFadeAtEdge(DETAIL_SCROLL_TAG, FadeEdge.Top)
    compose.assertScrollEdgeFade(DETAIL_SCROLL_TAG, DETAIL_TOP_BAR_TAG, FadeEdge.Top)
  }

  /** A real drag collapses the header first; then the edge below it cuts a line of content. */
  private fun capture(name: String, step: (Int) -> String = ::englishStep) {
    render(step)
    compose.onNodeWithTag(DETAIL_SCROLL_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()
    compose.scrollUnderTopEdge(DETAIL_SCROLL_TAG) {
      compose.onNodeWithText(step(2), useUnmergedTree = true).fetchSemanticsNode()
    }
    CAPTURED_THEMES.forEach { (suffix, theme) ->
      settings.value = theme
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun render(step: (Int) -> String = ::englishStep) {
    compose.setContent {
      AppTheme(settings.value) {
        Surface { ExerciseDetailScreen(longExercise(step), onBack = {}, onRetry = {}) }
      }
    }
    compose.waitForIdle()
  }

  /** Enough steps to scroll the second one under the header. */
  private fun longExercise(step: (Int) -> String) =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(instructions = List(30) { step(it + 1) }),
    )

  private fun englishStep(number: Int) = "Synthetic step number $number."

  private fun russianStep(number: Int) = "Условный шаг номер $number."

  private companion object {
    val CAPTURED_THEMES =
      listOf(
        "light" to ThemeSettings(mode = ThemeMode.Light),
        "dark" to ThemeSettings(mode = ThemeMode.Dark),
        "pure_black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      )
  }
}
