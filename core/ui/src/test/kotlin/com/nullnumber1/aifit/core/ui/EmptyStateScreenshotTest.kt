package com.nullnumber1.aifit.core.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.EmptyStateTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EmptyStateScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "empty_state_light")

  @Test fun dark() = capture(ThemeMode.Dark, "empty_state_dark")

  @Test
  fun `icon variant renders the shaped anchor`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface {
          EmptyState(
            title = "No workouts yet",
            body = "Generate your first session.",
            icon = AppIcons.Dumbbell,
          )
        }
      }
    }
    compose.onNodeWithTag(EmptyStateTags.ROOT).assertIsDisplayed()
    compose.onNodeWithTag(EmptyStateTags.ICON, useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun `shape variant keeps the plain accent`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface {
          EmptyState(title = "No workouts yet", body = "Generate your first session.")
        }
      }
    }
    compose.onNodeWithTag(EmptyStateTags.ROOT).assertIsDisplayed()
    compose.onNodeWithTag(EmptyStateTags.ICON, useUnmergedTree = true).assertDoesNotExist()
  }

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          EmptyState(title = "No workouts yet", body = "Generate your first session.")
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
