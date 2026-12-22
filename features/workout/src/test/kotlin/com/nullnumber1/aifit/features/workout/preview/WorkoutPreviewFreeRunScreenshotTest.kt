package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The preview of a free run in both languages and font scales (#635). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewFreeRunScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun english() = capture("workout_preview_free_run_en")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun englishDoubleFont() = capture("workout_preview_free_run_en_double_font")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russian() = capture("workout_preview_free_run_ru")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFont() = capture("workout_preview_free_run_ru_double_font")

  private fun capture(name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          WorkoutPreviewScreen(
            state = content,
            onBack = {},
            onStart = {},
            onItemClick = { _, _ -> },
            onTimerClick = {},
            onAddItem = {},
            onConfirmSuggestion = { _, _ -> },
            feedbackField = rememberTextFieldState(),
            onRework = {},
            onDismissConfirmError = {},
          )
        }
      }
    }
    for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
      theme.value = ThemeSettings(mode = mode)
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
  }

  private val run = Item("outdoor_run", null, 1, null, null, null, null, null, null, null)

  private val content =
    PreviewUiState.Content(
      title = FREE_RUN_TITLE,
      rationale = "",
      estimatedMinutes = 60,
      blocks =
        listOf(
          BlockUi(
            index = 0,
            kind = BlockKind.Metcon,
            format = BlockFormat.ForTime,
            timer = TimerSpec(null, null, null, null, null, null),
            items = listOf(ItemUi(index = 0, name = "Outdoor Run", item = run, suggestion = false)),
            note = null,
            completed = false,
            locked = false,
          ),
        ),
      feedback = "",
      reworking = false,
      reworkError = null,
      isRunSession = true,
    )
}
