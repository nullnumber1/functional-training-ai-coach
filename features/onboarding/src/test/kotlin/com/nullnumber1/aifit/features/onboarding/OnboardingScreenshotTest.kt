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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.profile.MAX_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.MIN_FREQUENCY
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.FrequencyPickerTags
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadFailure
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadStatus
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadStatusTags
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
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

  @Test fun aboutLight() = captureStep(OnboardingStep.About, ThemeMode.Light)

  @Test fun aboutDark() = captureStep(OnboardingStep.About, ThemeMode.Dark)

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    compose.setContent {
      AppTheme { Surface { OnboardingContent(state(OnboardingStep.About), {}, {}, {}) } }
    }
    compose.waitForIdle()

    assertAllTextFromResources(compose, allow = { false })
  }

  @Test
  fun aboutDictationIdleLight() =
    capture("onboarding_about_dictation_idle_light", ThemeMode.Light) { AboutWithDictation() }

  @Test
  fun aboutDictationIdleDark() =
    capture("onboarding_about_dictation_idle_dark", ThemeMode.Dark) { AboutWithDictation() }

  @Test
  fun aboutSpeechDownloadingLight() =
    capture("onboarding_about_speech_downloading_light", ThemeMode.Light) {
      AboutWithSpeech(SpeechDownloadStatus.Downloading(40_000_000L, 247_400_177L))
    }

  @Test
  fun aboutSpeechDownloadingDark() =
    capture("onboarding_about_speech_downloading_dark", ThemeMode.Dark) {
      AboutWithSpeech(SpeechDownloadStatus.Downloading(40_000_000L, 247_400_177L))
    }

  @Test
  fun aboutSpeechInstallingLight() =
    capture("onboarding_about_speech_installing_light", ThemeMode.Light) {
      AboutWithSpeech(SpeechDownloadStatus.Installing)
    }

  @Test
  fun aboutSpeechFailedLight() =
    capture("onboarding_about_speech_failed_light", ThemeMode.Light) {
      AboutWithSpeech(SpeechDownloadStatus.Failed(SpeechDownloadFailure.Network))
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun aboutSpeechFailedRussianLargeFont() {
    capture("onboarding_about_speech_failed_ru_font_2", ThemeMode.Light) {
      AboutWithSpeech(SpeechDownloadStatus.Failed(SpeechDownloadFailure.Network))
    }
    assertWithinScreen(label(CoreUiR.string.speech_model_failure_network))
    assertWithinScreen(label(CoreUiR.string.speech_model_retry))
  }

  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun speechFailureFitsNarrowScreenEn() = assertSpeechFailureClearance()

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun speechFailureFitsNarrowScreenRu() = assertSpeechFailureClearance()

  @Test fun frequencyLight() = captureStep(OnboardingStep.Frequency, ThemeMode.Light)

  @Test fun frequencyDark() = captureStep(OnboardingStep.Frequency, ThemeMode.Dark)

  @Test fun placesLight() = captureStep(OnboardingStep.Places, ThemeMode.Light)

  @Test fun placesDark() = captureStep(OnboardingStep.Places, ThemeMode.Dark)

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun placesLargeFontLight() =
    capture("onboarding_places_font_2_light", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Places), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun placesLargeFontDark() =
    capture("onboarding_places_font_2_dark", ThemeMode.Dark) {
      OnboardingContent(state(OnboardingStep.Places), {}, {}, {})
    }

  @Test fun emptyPlacesLight() = captureEmpty("onboarding_places_empty_light", ThemeMode.Light)

  @Test fun emptyPlacesDark() = captureEmpty("onboarding_places_empty_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyPlacesLightLargeFont() =
    captureEmpty("onboarding_places_empty_light_font_2", ThemeMode.Light)

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyPlacesDarkLargeFont() =
    captureEmpty("onboarding_places_empty_dark_font_2", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun emptyPlacesRussianLight() = captureEmpty("onboarding_places_empty_ru_light", ThemeMode.Light)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun emptyPlacesRussianDark() = captureEmpty("onboarding_places_empty_ru_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyPlacesRussianLightLargeFont() =
    captureEmpty("onboarding_places_empty_ru_light_font_2", ThemeMode.Light)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyPlacesRussianDarkLargeFont() =
    captureEmpty("onboarding_places_empty_ru_dark_font_2", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyPlacesLargeFontFitsNarrowScreenEn() = assertEmptyStepFits()

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyPlacesLargeFontFitsNarrowScreenRu() = assertEmptyStepFits()

  @Test
  fun frequencyPureBlack() =
    capture("onboarding_frequency_pure_black", pureBlack()) {
      OnboardingContent(state(OnboardingStep.Frequency), {}, {}, {})
    }

  @Test
  fun placesPureBlack() =
    capture("onboarding_places_pure_black", pureBlack()) {
      OnboardingContent(state(OnboardingStep.Places), {}, {}, {})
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

  /** Other selected with an out-of-range entry: the error must stay visible at both scales. */
  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi")
  fun frequencyOtherEnglish() = captureFrequencyOther("en", 1f)

  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherEnglishLargeFont() = captureFrequencyOther("en", 2f)

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi")
  fun frequencyOtherRussian() = captureFrequencyOther("ru", 1f)

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherRussianLargeFont() = captureFrequencyOther("ru", 2f)

  /** Other selected with an empty field: the neutral range hint must stay visible. */
  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi")
  fun frequencyOtherNeutralEnglish() = captureFrequencyNeutral("en", 1f)

  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherNeutralEnglishLargeFont() = captureFrequencyNeutral("en", 2f)

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi")
  fun frequencyOtherNeutralRussian() = captureFrequencyNeutral("ru", 1f)

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun frequencyOtherNeutralRussianLargeFont() = captureFrequencyNeutral("ru", 2f)

  private fun captureFrequencyOther(locale: String, fontScale: Float) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        AppTheme(theme.value) {
          Surface {
            OnboardingContent(state(OnboardingStep.Frequency).copy(frequency = 5), {}, {}, {})
          }
        }
      }
    }
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextReplacement("9")
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    assertWithinContainerAndScreen(
      label(com.nullnumber1.aifit.core.ui.R.string.frequency_error_range),
      scrollIntoView = true,
    )
    assertWithinScreen(label(R.string.onboarding_next))
    compose
      .onRoot()
      .captureRoboImage(
        "src/test/screenshots/onboarding_frequency_other_${locale}_font_${fontScale.toInt()}.png",
      )
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun captureFrequencyNeutral(locale: String, fontScale: Float) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        AppTheme(theme.value) {
          Surface { OnboardingContent(state(OnboardingStep.Frequency), {}, {}, {}) }
        }
      }
    }
    // A semantics click leaves no press ripple in the capture, so the golden is stable.
    compose
      .onNodeWithText(label(CoreUiR.string.frequency_other))
      .performSemanticsAction(SemanticsActions.OnClick)
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onNodeWithText(label(CoreUiR.string.frequency_error_range)).assertDoesNotExist()
    assertWithinContainerAndScreen(
      label(CoreUiR.string.frequency_range_hint, MIN_FREQUENCY, MAX_FREQUENCY),
      scrollIntoView = true,
    )
    assertWithinScreen(label(R.string.onboarding_next))
    compose
      .onRoot()
      .captureRoboImage(
        "src/test/screenshots/onboarding_frequency_other_neutral_${locale}_font_${fontScale.toInt()}.png",
      )
    compose.assertContrastGuardAcrossThemes(theme)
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
  fun placesRussian() =
    capture("onboarding_places_ru_font_1_light", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Places), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun placesRussianDark() =
    capture("onboarding_places_ru_font_1_dark", ThemeMode.Dark) {
      OnboardingContent(state(OnboardingStep.Places), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun placesRussianLargeFont() =
    capture("onboarding_places_ru_font_2_light", ThemeMode.Light) {
      OnboardingContent(state(OnboardingStep.Places), {}, {}, {})
    }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun placesRussianLargeFontDark() =
    capture("onboarding_places_ru_font_2_dark", ThemeMode.Dark) {
      OnboardingContent(state(OnboardingStep.Places), {}, {}, {})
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
  fun placesLargeFontTextsFitTheScreen() {
    compose.setContent {
      AppTheme { Surface { OnboardingContent(state(OnboardingStep.Places), {}, {}, {}) } }
    }
    // The type choice and the name field are above the fold even at double font scale; the footer
    // is pinned. Longer lists are covered by the recorded goldens below.
    listOf(
        label(com.nullnumber1.aifit.core.ui.R.string.place_editor_name),
        label(com.nullnumber1.aifit.core.ui.R.string.place_editor_type_gym),
        label(com.nullnumber1.aifit.core.ui.R.string.place_editor_type_home),
        stepCount(OnboardingStep.Places),
        label(R.string.onboarding_back),
        label(R.string.onboarding_next),
      )
      .forEach { assertWithinScreen(it) }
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

  @Composable
  private fun AboutWithSpeech(status: SpeechDownloadStatus) =
    OnboardingContent(
      state = state(OnboardingStep.About),
      onEvent = {},
      onCheckConnection = {},
      onFinish = {},
      speechDownload = status,
      onRetrySpeechDownload = {},
    )

  /** The tallest status (a failure with its action) stays on screen and above the footer. */
  private fun assertSpeechFailureClearance() {
    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = state(OnboardingStep.About),
            onEvent = {},
            onCheckConnection = {},
            onFinish = {},
            speechDownload = SpeechDownloadStatus.Failed(SpeechDownloadFailure.Network),
            onRetrySpeechDownload = {},
          )
        }
      }
    }
    compose.waitForIdle()

    val failure = label(CoreUiR.string.speech_model_failure_network)
    val retry = label(CoreUiR.string.speech_model_retry)
    assertWithinScreen(failure)
    assertWithinScreen(retry)
    val retryBounds =
      compose.onNodeWithTag(SpeechModelDownloadStatusTags.RETRY).fetchSemanticsNode().boundsInRoot
    val footerBounds =
      compose.onNodeWithText(label(R.string.onboarding_next)).fetchSemanticsNode().boundsInRoot
    assertTrue(
      "the speech status overlaps the footer: $retryBounds and $footerBounds",
      retryBounds.bottom <= footerBounds.top,
    )
  }

  private fun captureStep(step: OnboardingStep, mode: ThemeMode) =
    capture(
      "onboarding_${step.name.lowercase()}_${mode.name.lowercase()}",
      mode,
    ) {
      OnboardingContent(state(step), {}, {}, {})
    }

  private fun captureEmpty(name: String, mode: ThemeMode) =
    capture(name, mode) { OnboardingContent(emptyState(), {}, {}, {}) }

  private fun assertEmptyStepFits() {
    compose.setContent {
      AppTheme { Surface { OnboardingContent(emptyState(), {}, {}, {}) } }
    }
    listOf(
        label(R.string.onboarding_places_empty_title),
        label(R.string.onboarding_places_empty_body),
        label(R.string.onboarding_place_add),
      )
      .forEach { assertWithinContainerAndScreen(it) }
  }

  private fun capture(name: String, mode: ThemeMode, content: @Composable () -> Unit) =
    capture(name, ThemeSettings(mode = mode), content)

  private fun capture(name: String, settings: ThemeSettings, content: @Composable () -> Unit) {
    val theme = mutableStateOf(settings)
    compose.setContent { AppTheme(theme.value) { Surface { content() } } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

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

  private fun stepCount(step: OnboardingStep): String =
    ApplicationProvider.getApplicationContext<Context>()
      .getString(R.string.onboarding_step_count, step.ordinal + 1, OnboardingStep.entries.size)

  /**
   * Checks every node with [text], scrolling rows inside the scrollable Places step into view. Both
   * axes are compared with the node's own container and the screen; a top-clipped node fails.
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

  private fun emptyState() =
    OnboardingUiState(
      step = OnboardingStep.Places,
      seed = label(R.string.onboarding_seed_default),
      frequency = 2,
    )

  private fun pureBlack() = ThemeSettings(mode = ThemeMode.Dark, pureBlack = true)

  private fun state(
    step: OnboardingStep,
    configured: Boolean = false,
    keyVisible: Boolean = false,
    connection: ConnectionCheckUi = ConnectionCheckUi.Idle,
  ) =
    OnboardingUiState(
      step = step,
      seed = label(R.string.onboarding_seed_default),
      frequency = 2,
      places =
        listOf(
          com.nullnumber1.aifit.core.ui.place.PlaceDraft(
            id = "home",
            name = "Home",
            type = PlaceType.Home,
            weatherMatters = false,
            inventory =
              mapOf(EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified),
          ),
        ),
      baseUrl = if (configured) "https://provider.invalid/v1" else "",
      model = if (configured) "model-1" else "",
      apiKey = if (configured) "synthetic-key" else "",
      keyVisible = keyVisible,
      connection = connection,
    )
}
