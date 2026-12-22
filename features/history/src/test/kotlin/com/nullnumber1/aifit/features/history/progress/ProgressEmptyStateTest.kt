package com.nullnumber1.aifit.features.history.progress

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertEmptyStateIcon
import com.nullnumber1.aifit.core.ui.testing.assertEmptyStateScrollsToEnd
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Progress without data has an icon and stays readable at the double font size. The English goldens
 * at the default font size belong to the screenshot tests of the screens.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ProgressEmptyStateTest {

  @get:Rule val compose = createComposeRule()

  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test fun empty() = check(ProgressUiState.Empty, R.string.progress_empty_body)

  @Test
  @Config(fontScale = 2f)
  fun emptyDoubleFont() =
    check(ProgressUiState.Empty, R.string.progress_empty_body, "progress_empty_en_font_2")

  @Test
  @Config(qualifiers = RU)
  fun emptyRussian() =
    check(ProgressUiState.Empty, R.string.progress_empty_body, "progress_empty_ru_font_1")

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun emptyRussianDoubleFont() =
    check(ProgressUiState.Empty, R.string.progress_empty_body, "progress_empty_ru_font_2")

  private fun check(state: ProgressUiState, @StringRes body: Int, golden: String? = null) {
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Progress,
            onSelectView = {},
            listState = HistoryListUiState.Loading,
            progressState = state,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    compose.assertEmptyStateIcon()
    compose.assertScreenLayout()
    if (golden != null) {
      listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark").forEach { (mode, suffix) ->
        settings.value = ThemeSettings(mode = mode)
        compose.waitForIdle()
        compose.assertContrastGuard()
        compose.onRoot().captureRoboImage("src/test/screenshots/${golden}_$suffix.png")
      }
      compose.assertContrastGuardAcrossThemes(settings)
    }
    val context: Context = ApplicationProvider.getApplicationContext()
    compose.assertEmptyStateScrollsToEnd(context.getString(body))
  }

  private companion object {
    const val RU = "ru-w360dp-h800dp-xxhdpi"
  }
}
