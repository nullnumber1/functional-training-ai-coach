package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadFailure
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadStatus
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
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
  }

  @Test
  fun aboutStepKeepsLayoutInvariants() {
    render(state(OnboardingStep.About).copy(seed = LONG_EXERCISE))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun aboutStepWithDownloadKeepsLayoutInvariants() {
    render(
      state(OnboardingStep.About).copy(seed = LONG_EXERCISE),
      speechDownload = SpeechDownloadStatus.Downloading(40_000_000L, 247_400_177L),
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun aboutStepWithWaitingDownloadKeepsLayoutInvariants() {
    render(
      state(OnboardingStep.About).copy(seed = LONG_EXERCISE),
      speechDownload = SpeechDownloadStatus.WaitingForConnection,
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun aboutStepWithFailedDownloadKeepsLayoutInvariants() {
    render(
      state(OnboardingStep.About).copy(seed = LONG_EXERCISE),
      speechDownload = SpeechDownloadStatus.Failed(SpeechDownloadFailure.Network),
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun frequencyStepKeepsLayoutInvariants() {
    render(state(OnboardingStep.Frequency))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun placesStepKeepsLayoutInvariants() {
    render(state(OnboardingStep.Places).copy(places = listOf(placeDraft(LONG_PLACE_NAME))))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun emptyPlacesStepKeepsLayoutInvariants() {
    render(OnboardingUiState(step = OnboardingStep.Places))
    compose.assertLayoutInvariants(compose.onRoot())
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
    compose.assertLayoutInvariants(compose.onRoot())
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

  private fun render(
    state: OnboardingUiState,
    speechDownload: SpeechDownloadStatus? = null,
  ) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            OnboardingContent(
              state,
              {},
              {},
              {},
              speechDownload = speechDownload,
              onRetrySpeechDownload = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }
}
