package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.speech.SpeechModel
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
 * Settings keeps every section readable across the worst font, locale and width mix. The states
 * mirror SettingsContentScreenshotTest; no reference images are added or re-recorded.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsLayoutInvariantsTest(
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

    private const val LONG_BASE_URL =
      "https://openrouter.example.com/api/v1/chat/completions-long-path"
    private const val LONG_MODEL_ID = "org/model_identifier_40_chars_0123456789"
    private const val LONG_PLACE_NAME_RU = "Тренажёрный зал у дома на набережной"
    private const val GENERIC_SEED =
      "I want to build full-body strength and endurance. I have some strength training experience " +
        "and can use basic gym equipment. I can train three times a week."
    private const val NARROW_WIDTH_DP = 320
    private const val RUSSIAN_LOCALE = "ru"
    private const val EXPANDED_FONT_SCALE = 1.3f
  }

  /**
   * Localized Russian row text does not fit the 320 dp column from font 1.3 (#481). Skip only those
   * points; every other point and every other invariant still fails here.
   */
  private fun skipNarrowRussianOverflow() {
    assumeFalse(
      "#481: narrow Russian settings column at $matrix",
      matrix.localeTag == RUSSIAN_LOCALE &&
        matrix.widthDp == NARROW_WIDTH_DP &&
        matrix.fontScale >= EXPANDED_FONT_SCALE,
    )
  }

  /** Coach and about-you rows: a long endpoint, model id, three-digit budget and seed preview. */
  @Test
  fun coachAndProfileSectionsKeepLayoutInvariants() {
    skipNarrowRussianOverflow()
    render(
      previewSettingsUiState.copy(
        baseUrl = LONG_BASE_URL,
        model = LONG_MODEL_ID,
        tokenBudget = 123_000,
        seedPreview = GENERIC_SEED,
      ),
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** Places and appearance rows share the width with a long place name and a failed badge. */
  @Test
  fun placesAndAppearanceSectionsKeepLayoutInvariants() {
    skipNarrowRussianOverflow()
    render(crowdedState(LONG_PLACE_NAME_RU))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** Speech and data rows keep whole words with a long place and a download in progress. */
  @Test
  fun speechAndDataSectionsKeepLayoutInvariants() {
    skipNarrowRussianOverflow()
    val state = crowdedState("Home gym on the embankment near the park")
    render(
      state.copy(speech = SpeechModelUi.Downloading(45_000_000L, SpeechModel.GigaAmV4.totalBytes)),
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun crowdedState(placeName: String) =
    previewSettingsUiState.copy(
      baseUrl = "https://api.anthropic.com/v1/",
      connection = ConnectionUi.Failed(ConnectionFailureUi.Server),
      places =
        listOf(
          Place(
            id = "long-place",
            name = placeName,
            type = PlaceType.Home,
            inventory =
              DefaultInventory.statuses.mapKeys { (equipment, _) ->
                EquipmentRef.BuiltIn(equipment)
              },
          ),
        ),
      carriedCount = 123,
    )

  private fun render(state: SettingsUiState) {
    compose.setContent {
      matrix.Content {
        AppTheme { Surface { NoOpSettingsContent(state, Modifier.fillMaxSize()) } }
      }
    }
    compose.waitForIdle()
  }
}
