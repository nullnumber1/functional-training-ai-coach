package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A review row built once keeps only the catalog id. The title must follow the configuration that
 * renders it, including after a retained state survives an app language change.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DebriefTitleLocaleTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a catalog title resolves to the Russian name under Russian configuration`() {
    render()

    compose.onNodeWithText("Приседание со штангой").assertExists()
  }

  @Test
  fun `the same catalog title resolves to the English name under English configuration`() {
    render()

    compose.onNodeWithText("Barbell squat").assertExists()
  }

  private fun render() {
    val phase =
      DebriefUiState.Review(
        listOf(
          ReviewRow(
            key = "s:0:0:0",
            title = ReviewTitle.Catalog("Barbell_Squat"),
            plan = ReviewValues(kg = 60.0, reps = 8),
            actual = ReviewValues(kg = 62.5, reps = 6, done = true),
            editableKg = true,
          ),
        ),
      )
    val reviewNames =
      mapOf(
        "Barbell_Squat" to
          ExerciseText("Приседание со штангой", "Barbell squat", emptyList(), TextLanguage.RU),
      )
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state = SummaryUiState(workoutTitle = "Synthetic session", effort = 8),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
            debrief = phase,
            reviewNames = reviewNames,
          )
        }
      }
    }
  }
}
