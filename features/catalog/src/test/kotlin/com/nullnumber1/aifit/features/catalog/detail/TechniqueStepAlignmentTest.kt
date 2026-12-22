package com.nullnumber1.aifit.features.catalog.detail

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.R
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Technique steps of the exercise card: the number and the first line of its step share a baseline
 * whatever the step length, and every step starts at one x when the numbers grow to two digits.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueStepAlignmentTest {

  @get:Rule val compose = createComposeRule()

  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test fun `numbers and steps share a baseline at font scale one`() = checkBaselines()

  @Test
  @Config(fontScale = 2f)
  fun `numbers and steps share a baseline at font scale two`() = checkBaselines()

  @Test fun `steps start at one x past ten steps at font scale one`() = checkStart()

  @Test
  @Config(fontScale = 2f)
  fun `steps start at one x past ten steps at font scale two`() = checkStart()

  @Test fun techniqueEnFont1() = capture("exercise_detail_technique_en_font_1", EN_STEPS)

  @Test
  @Config(fontScale = 2f)
  fun techniqueEnFont2() = capture("exercise_detail_technique_en_font_2", EN_STEPS)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun techniqueRuFont1() = capture("exercise_detail_technique_ru_font_1", RU_STEPS)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun techniqueRuFont2() = capture("exercise_detail_technique_ru_font_2", RU_STEPS)

  private fun checkBaselines() {
    render(MEASURED_STEPS)
    val tolerance = with(compose.density) { 1.dp.toPx() }
    val lineCounts = MEASURED_STEPS.mapIndexed { index, step ->
      val text = step(step)
      val number = number(index)
      val numberBaseline = number.positionInRoot.y + number.textLayout().firstBaseline
      val textBaseline = text.positionInRoot.y + text.textLayout().firstBaseline
      assertTrue(
        abs(numberBaseline - textBaseline) <= tolerance,
        "step ${index + 1} on ${text.textLayout().lineCount} line(s): number baseline " +
          "$numberBaseline, text baseline $textBaseline",
      )
      text.textLayout().lineCount
    }
    assertTrue(
      lineCounts.containsAll(listOf(1, 2, 4)),
      "the steps must cover one, two and four lines: $lineCounts",
    )
  }

  private fun checkStart() {
    render(MEASURED_STEPS)
    val starts = MEASURED_STEPS.map { step(it).positionInRoot.x }
    assertTrue(starts.max() - starts.min() <= 1f, "steps start at different x values: $starts")
    // A two-digit number must not reach into its step.
    val last = number(MEASURED_STEPS.lastIndex)
    assertTrue(
      last.positionInRoot.x + last.size.width <= starts.last(),
      "number ${MEASURED_STEPS.size} overlaps its step",
    )
  }

  private fun capture(name: String, steps: List<String>) {
    render(steps)
    step(steps.last())
    CAPTURED_MODES.forEach { (suffix, mode) ->
      settings.value = ThemeSettings(mode = mode)
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.assertNoMidWordLineBreaks()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
    compose.assertContrastGuardAcrossThemes(settings)
  }

  /** The number is found by its spoken description, so the lookup also proves that it is kept. */
  private fun number(index: Int): SemanticsNode =
    compose
      .onNodeWithContentDescription(
        ApplicationProvider.getApplicationContext<Context>()
          .getString(R.string.catalog_detail_step, index + 1),
        useUnmergedTree = true,
      )
      .fetchSemanticsNode()

  /** Scrolls to the step before it is measured. */
  private fun step(text: String): SemanticsNode {
    val node = compose.onNodeWithText(text, useUnmergedTree = true)
    node.performScrollTo()
    compose.waitForIdle()
    return node.fetchSemanticsNode()
  }

  private fun SemanticsNode.textLayout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
    return layouts.single()
  }

  private fun render(steps: List<String>) {
    val state =
      sampleDetailContent.copy(
        exercise = sampleDetailContent.exercise.copy(instructions = steps),
      )
    compose.setContent {
      AppTheme(settings.value) { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
    compose.waitForIdle()
  }

  private companion object {
    /** Twelve steps of growing length: one, two and four lines at both font scales. */
    val MEASURED_STEPS =
      listOf(1, 2, 3, 4, 5, 6, 8, 12, 13, 14, 15, 16).map { count ->
        List(count) { "Hold still" }.joinToString(" ")
      }

    val CAPTURED_MODES = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)

    val EN_STEPS =
      List(8) { "Brace your core, step ${it + 1}." } +
        listOf(
          "Stand tall with your feet under your hips and keep the bar close to your body.",
          "Lower under control.",
          "Push the floor away, finish with your hips and knees straight, and hold the top " +
            "position for one breath before the next repetition.",
        )

    val RU_STEPS =
      List(8) { "Напрягите корпус, шаг ${it + 1}." } +
        listOf(
          "Встаньте прямо, стопы под тазом, держите гриф близко к телу.",
          "Опускайтесь плавно.",
          "Оттолкнитесь от пола, полностью выпрямите ноги и таз и задержитесь в верхней точке " +
            "на один вдох перед следующим повторением.",
        )
  }
}
