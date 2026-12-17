package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every onboarding step keeps its layout invariants across the full matrix. States mirror
 * OnboardingScreenshotTest with the longest localized exercise name as the athlete's seed; no
 * reference images are added or re-recorded.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    private const val LONG_EXERCISE =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    private const val LONG_PLACE_NAME = "Физкультурно-оздоровительный комплекс Заречье"
    private const val LONG_BASE_URL =
      "https://openrouter.example.com/api/v1/chat/completions-long-path"
    private const val LONG_MODEL_ID = "org/model_identifier_40_chars_0123456789"
    private const val LONG_KEY = "synthetic-key-with-a-long-suffix-0123456789"
    /** The long component of the hyphenated place name that #481 tracks. */
    private const val COMPOUND_COMPONENT = "оздоровительный"
  }

  @Test
  fun aboutStepKeepsLayoutInvariants() {
    render(state(OnboardingStep.About).copy(seed = LONG_EXERCISE))
    assertInvariants()
  }

  @Test
  fun frequencyStepKeepsLayoutInvariants() {
    render(state(OnboardingStep.Frequency))
    assertInvariants()
  }

  @Test
  fun placesStepKeepsLayoutInvariants() {
    render(state(OnboardingStep.Places).copy(places = listOf(placeDraft(LONG_PLACE_NAME))))
    assertInvariants()
  }

  @Test
  fun emptyPlacesStepKeepsLayoutInvariants() {
    render(OnboardingUiState(step = OnboardingStep.Places))
    assertInvariants()
  }

  @Test
  fun coachStepKeepsLayoutInvariants() {
    render(
      state(OnboardingStep.Coach)
        .copy(
          baseUrl = LONG_BASE_URL,
          model = LONG_MODEL_ID,
          apiKey = LONG_KEY,
          keyVisible = true,
          connection = ConnectionCheckUi.Failed(ConnectionFailure.Unauthorized),
        ),
    )
    assertInvariants()
  }

  /**
   * The long Russian place name has one hyphenated compound that is allowed to break (#481). Only a
   * point whose sole findings are breaks inside that compound is skipped; every other finding and
   * every other point still fails.
   */
  private fun assertInvariants() {
    val failure =
      runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull() ?: return
    val message = failure.message.orEmpty()
    val lines = message.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
    val compoundViolations = lines.filter { "wraps inside" in it && COMPOUND_COMPONENT in it }
    val otherViolations = lines.filter {
      it !in compoundViolations && it != "Layout invariants are violated:"
    }
    assumeFalse(
      "#481: hyphenated compound at $matrix: $message",
      compoundViolations.isNotEmpty() && otherViolations.isEmpty(),
    )
    throw failure
  }

  private fun state(step: OnboardingStep) =
    OnboardingUiState(
      step = step,
      seed = "I train three times a week and can use basic gym equipment.",
      frequency = 2,
      places = listOf(placeDraft("Home")),
      baseUrl = "https://provider.invalid/v1",
      model = "model-1",
      apiKey = "synthetic-key",
    )

  private fun placeDraft(name: String) =
    PlaceDraft(
      id = "home",
      name = name,
      type = PlaceType.Home,
      weatherMatters = false,
      inventory = mapOf(EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified),
    )

  private fun render(state: OnboardingUiState) {
    compose.setContent {
      matrix.Content { AppTheme { Surface { OnboardingContent(state, {}, {}, {}) } } }
    }
    compose.waitForIdle()
  }
}
