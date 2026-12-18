package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A metcon time cap in the plan-versus-actual table reads with its unit, like the run screen: a
 * twelve-minute cap is minutes, not seven hundred twenty seconds, in both app languages.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DebriefDoseCaptionTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `time cap reads in minutes in Russian`() {
    render()

    compose.onNodeWithText("12 мин", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("1 мин 30 с", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("45 с", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("720 с", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun `time cap reads in minutes in English`() {
    render()

    compose.onNodeWithText("12 min", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("1 min 30 s", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("45 s", useUnmergedTree = true).assertExists()
    compose.onNodeWithText("720 s", useUnmergedTree = true).assertDoesNotExist()
  }

  private fun render() {
    val phase =
      DebriefUiState.Review(
        listOf(
          ReviewRow(
            key = "b:0",
            title = ReviewTitle.Text("AMRAP"),
            plan = ReviewValues(timeSec = 720),
            actual = ReviewValues(timeSec = 45, done = true),
          ),
          ReviewRow(
            key = "b:1",
            title = ReviewTitle.Text("For time"),
            plan = ReviewValues(timeSec = 90),
            actual = null,
          ),
        ),
      )
    compose.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase = phase,
            callbacks = DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}),
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    compose.waitForIdle()
  }
}
