package com.nullnumber1.aifit.features.onboarding

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val BOUND_TOLERANCE = 1f

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun screenLight() = capture("onboarding_screen_light", ThemeMode.Light) { OnboardingScreen() }

  @Test fun screenDark() = capture("onboarding_screen_dark", ThemeMode.Dark) { OnboardingScreen() }

  @Test fun aboutLight() = captureStep(OnboardingStep.About, ThemeMode.Light)

  @Test fun aboutDark() = captureStep(OnboardingStep.About, ThemeMode.Dark)

  @Test
  fun aboutDictationIdleLight() =
    capture("onboarding_about_dictation_idle_light", ThemeMode.Light) { AboutWithDictation() }

  @Test
  fun aboutDictationIdleDark() =
    capture("onboarding_about_dictation_idle_dark", ThemeMode.Dark) { AboutWithDictation() }

  @Test fun frequencyLight() = captureStep(OnboardingStep.Frequency, ThemeMode.Light)

  @Test fun frequencyDark() = captureStep(OnboardingStep.Frequency, ThemeMode.Dark)

  @Test fun equipmentLight() = captureStep(OnboardingStep.Equipment, ThemeMode.Light)

  @Test fun equipmentDark() = captureStep(OnboardingStep.Equipment, ThemeMode.Dark)

  @Test
  fun frequencyPureBlack() =
    capture("onboarding_frequency_pure_black", pureBlack()) {
      OnboardingContent(state(OnboardingStep.Frequency), {}, {}, {})
    }

  @Test
  fun equipmentPureBlack() =
    capture("onboarding_equipment_pure_black", pureBlack()) {
      OnboardingContent(state(OnboardingStep.Equipment), {}, {}, {})
    }

  @Test fun coachLight() = captureStep(OnboardingStep.Coach, ThemeMode.Light)

  @Test fun coachDark() = captureStep(OnboardingStep.Coach, ThemeMode.Dark)

  @Test
  fun coachKeyVisibleLight() =
    capture("onboarding_coach_key_visible_light", ThemeMode.Light) {
      OnboardingContent(
        state(OnboardingStep.Coach, configured = true, keyVisible = true),
        {},
        {},
        {},
      )
    }

  @Test
  fun coachKeyVisibleDark() =
    capture("onboarding_coach_key_visible_dark", ThemeMode.Dark) {
      OnboardingContent(
        state(OnboardingStep.Coach, configured = true, keyVisible = true),
        {},
        {},
        {},
      )
    }

  @Test
  fun coachFailed() =
    capture("onboarding_coach_failed_dark", ThemeMode.Dark) {
      OnboardingContent(
        state(
          OnboardingStep.Coach,
          configured = true,
          connection = ConnectionCheckUi.Failed(ConnectionFailure.Unauthorized),
        ),
        {},
        {},
        {},
      )
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun aboutRussian() =
    capture("onboarding_about_ru_font_1", ThemeMode.Light) {
      OnboardingContent(
        state(OnboardingStep.About).copy(seed = label(R.string.onboarding_seed_default)),
        {},
        {},
        {},
      )
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun aboutRussianLargeFont() {
    capture("onboarding_about_ru_font_2", ThemeMode.Light) {
      OnboardingContent(
        state(OnboardingStep.About).copy(seed = label(R.string.onboarding_seed_default)),
        {},
        {},
        {},
      )
    }
    assertWithinScreen(label(R.string.onboarding_seed_hint))
    assertWithinScreen(label(R.string.onboarding_next))
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun frequencyRussian() =
    capture("onboarding_frequency_ru_font_1", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Frequency), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun frequencyRussianLargeFont() {
    capture("onboarding_frequency_ru_font_2", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Frequency), {}, {}, {})
    }
    assertWithinScreen(label(R.string.onboarding_frequency_question))
    assertWithinScreen(label(R.string.onboarding_next))
    listOf(1, 2, 3).forEach { count ->
      assertWithinScreen(quantity(R.plurals.onboarding_frequency_option, count))
    }
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun coachRussian() =
    capture("onboarding_coach_ru_font_1_light", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Coach), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun coachRussianDark() =
    capture("onboarding_coach_ru_font_1_dark", ThemeMode.Dark) {
      OnboardingContent(state(OnboardingStep.Coach), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun coachRussianLargeFont() =
    capture("onboarding_coach_ru_font_2_light", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Coach), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun coachRussianLargeFontDark() =
    capture("onboarding_coach_ru_font_2_dark", ThemeMode.Dark) {
      OnboardingContent(state(OnboardingStep.Coach), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun equipmentRussian() =
    capture("onboarding_equipment_ru_font_1_light", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Equipment), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun equipmentRussianDark() =
    capture("onboarding_equipment_ru_font_1_dark", ThemeMode.Dark) {
      OnboardingContent(state(OnboardingStep.Equipment), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun equipmentRussianLargeFont() =
    capture("onboarding_equipment_ru_font_2_light", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Equipment), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun equipmentRussianLargeFontDark() =
    capture("onboarding_equipment_ru_font_2_dark", ThemeMode.Dark) {
      OnboardingContent(state(OnboardingStep.Equipment), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun coachRussianBoundsAtLargeFont() {
    compose.setContent {
      AppTheme { Surface { OnboardingContent(state(OnboardingStep.Coach), {}, {}, {}) } }
    }
    listOf(
        label(R.string.onboarding_coach_base_url),
        label(R.string.onboarding_coach_model),
        label(R.string.onboarding_coach_api_key),
        label(R.string.onboarding_coach_test_connection),
        stepCount(OnboardingStep.Coach),
        label(R.string.onboarding_back),
        label(R.string.onboarding_finish),
      )
      .forEach { assertWithinContainerAndScreen(it, singleLine = true) }
    assertWithinContainerAndScreen(label(R.string.onboarding_coach_ai_hint))
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun equipmentRussianBoundsAtLargeFont() {
    compose.setContent {
      AppTheme { Surface { OnboardingContent(state(OnboardingStep.Equipment), {}, {}, {}) } }
    }
    buildList {
      add(label(R.string.onboarding_equipment_title))
      Equipment.entries.filter { it != Equipment.Bodyweight }.forEach { add(label(it.labelRes())) }
    }
      .forEach { assertWithinContainerAndScreen(it, scrollIntoView = true) }
    EquipmentStatus.entries.forEach {
      assertWithinContainerAndScreen(
        onboardingStatusLabel(it),
        scrollIntoView = true,
        singleLine = true,
      )
    }
    listOf(
        stepCount(OnboardingStep.Equipment),
        label(R.string.onboarding_back),
        label(R.string.onboarding_next),
      )
      .forEach { assertWithinContainerAndScreen(it, singleLine = true) }
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun boundaryCheckRejectsLongTextInFixedHeight() {
    // A long English string of the same length as a Russian one must not slip through a check
    // that only looks at the screen: the text is taller than its fixed-height container.
    val longText =
      "Without these the coach can't generate workouts. You can add them later in Settings."
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.fillMaxWidth().height(AppTheme.sizes.touchTarget)) {
            Text(
              longText,
              style = MaterialTheme.typography.bodyLarge,
              // Required height ignores the parent's shorter constraint, so the text is clipped.
              modifier = Modifier.requiredHeight(AppTheme.sizes.primaryAction),
            )
          }
        }
      }
    }
    val node = compose.onNodeWithText(longText, useUnmergedTree = true).fetchSemanticsNode()
    val failure = runCatching { assertNodeFits(node, longText) }.exceptionOrNull()
    assertTrue(
      "Boundary check must reject vertical clipping, got: ${failure?.message}",
      failure is AssertionError && failure.message?.contains("clipped vertically") == true,
    )
  }

  @Composable
  private fun AboutWithDictation() =
    OnboardingContent(
      state = state(OnboardingStep.About),
      onEvent = {},
      onCheckConnection = {},
      onFinish = {},
      onDictate = {},
      dictationButton = DictationButtonState.Idle,
    )

  private fun captureStep(step: OnboardingStep, mode: ThemeMode) =
    capture(
      "onboarding_${step.name.lowercase()}_${mode.name.lowercase()}",
      mode,
    ) {
      OnboardingContent(state(step), {}, {}, {})
    }

  private fun capture(name: String, mode: ThemeMode, content: @Composable () -> Unit) =
    capture(name, ThemeSettings(mode = mode), content)

  private fun capture(name: String, settings: ThemeSettings, content: @Composable () -> Unit) {
    compose.setContent { AppTheme(settings) { Surface { content() } } }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun quantity(id: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(id, count, count)

  private fun assertWithinScreen(text: String) {
    val bounds =
      compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "$text is clipped horizontally: $bounds",
      bounds.left >= 0f && bounds.right <= screen.width.toFloat(),
    )
    assertTrue(
      "$text is clipped vertically: $bounds",
      bounds.top >= 0f && bounds.bottom <= screen.height.toFloat(),
    )
  }

  private fun onboardingStatusLabel(status: EquipmentStatus): String =
    label(
      when (status) {
        EquipmentStatus.Available -> R.string.onboarding_equipment_status_available
        EquipmentStatus.Missing -> R.string.onboarding_equipment_status_missing
        EquipmentStatus.Unverified -> R.string.onboarding_equipment_status_unverified
      },
    )

  private fun stepCount(step: OnboardingStep): String =
    ApplicationProvider.getApplicationContext<Context>()
      .getString(R.string.onboarding_step_count, step.ordinal + 1, OnboardingStep.entries.size)

  /**
   * Checks every node with [text], scrolling rows inside the scrollable Equipment step into view.
   * Both axes are compared with the node's own container and the screen; a top-clipped node fails.
   */
  private fun assertWithinContainerAndScreen(
    text: String,
    scrollIntoView: Boolean = false,
    singleLine: Boolean = false,
  ) {
    val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true)
    val count = nodes.fetchSemanticsNodes().size
    check(count > 0) { "No text node for $text" }
    repeat(count) { index ->
      val node = nodes[index]
      if (scrollIntoView) node.performScrollTo()
      val semantics = node.fetchSemanticsNode()
      assertNodeFits(semantics, text)
      assertTextLayoutFits(semantics, text, singleLine)
    }
  }

  private fun assertNodeFits(node: SemanticsNode, text: String) {
    val bounds = node.boundsInRoot
    val layout = node.size
    val container = checkNotNull(node.parent) { "$text has no container" }.boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
    // boundsInRoot is intersected with a clipping ancestor, so compare it with the layout size
    // as well: a top-clipped text keeps its layout height but loses visible height.
    assertTrue(
      "$text is clipped vertically: layout ${layout.height}px, visible ${bounds.height}px",
      layout.height.toFloat() <= bounds.height + BOUND_TOLERANCE * 2,
    )
    assertTrue(
      "$text is clipped horizontally: layout ${layout.width}px, visible ${bounds.width}px",
      layout.width.toFloat() <= bounds.width + BOUND_TOLERANCE * 2,
    )
    assertTrue(
      "$text is clipped at the top: $bounds, container $container",
      bounds.top >= container.top - BOUND_TOLERANCE && bounds.top >= screen.top - BOUND_TOLERANCE,
    )
    assertTrue(
      "$text is clipped at the bottom: $bounds, container $container",
      bounds.bottom <= container.bottom + BOUND_TOLERANCE &&
        bounds.bottom <= screen.bottom + BOUND_TOLERANCE,
    )
    assertTrue(
      "$text is clipped horizontally: $bounds, container $container",
      bounds.left >= container.left - BOUND_TOLERANCE &&
        bounds.right <= container.right + BOUND_TOLERANCE &&
        bounds.left >= screen.left - BOUND_TOLERANCE &&
        bounds.right <= screen.right + BOUND_TOLERANCE,
    )
  }

  private fun assertTextLayoutFits(node: SemanticsNode, text: String, singleLine: Boolean) {
    val results = mutableListOf<TextLayoutResult>()
    val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)
    assertTrue("$text layout is unavailable", action(results))
    val layout = results.single()
    assertFalse("$text overflows its height", layout.didOverflowHeight)
    if (singleLine) {
      assertTrue("$text wraps to ${layout.lineCount} lines", layout.lineCount == 1)
      // hasVisualOverflow reports false positives inside a weighted button group (#473).
      assertTrue(
        "$text is clipped: intrinsic ${layout.multiParagraph.intrinsics.maxIntrinsicWidth} " +
          "in ${layout.size}",
        layout.multiParagraph.intrinsics.maxIntrinsicWidth <= layout.size.width + 0.5f,
      )
    }
  }

  private fun pureBlack() = ThemeSettings(mode = ThemeMode.Dark, pureBlack = true)

  private fun state(
    step: OnboardingStep,
    configured: Boolean = false,
    keyVisible: Boolean = false,
    connection: ConnectionCheckUi = ConnectionCheckUi.Idle,
  ) =
    OnboardingUiState(
      step = step,
      seed = "Former CrossFit athlete, goals: endurance and strength.",
      frequency = 2,
      equipment = Equipment.entries.associateWith { EquipmentStatus.Unverified },
      baseUrl = if (configured) "https://provider.invalid/v1" else "",
      model = if (configured) "model-1" else "",
      apiKey = if (configured) "synthetic-key" else "",
      keyVisible = keyVisible,
      connection = connection,
    )
}
