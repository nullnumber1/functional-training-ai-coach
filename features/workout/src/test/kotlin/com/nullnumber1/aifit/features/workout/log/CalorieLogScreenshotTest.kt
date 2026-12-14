package com.nullnumber1.aifit.features.workout.log

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Log table rows of a cardio item dosed only in calories (F8). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CalorieLogScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun calorieTableLight() =
    capture("log_calorie_table_light", ThemeMode.Light) {
      SetLogTable(calorieRows(), onTap = {}, onLongPress = {})
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun calorieTableRuLight() =
    capture("log_calorie_table_ru_light", ThemeMode.Light) {
      SetLogTable(russianCalorieRows(), onTap = {}, onLongPress = {})
    }

  @Test
  fun `a calorie only row shows planned calories with the unit word`() {
    compose.setContent { AppTheme { SetLogTable(calorieRows(), onTap = {}, onLongPress = {}) } }

    compose.onAllNodesWithContentDescription("15 cal", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("20 cal", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithText("No data", useUnmergedTree = true).assertCountEquals(2)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a calorie only row shows planned calories with the russian unit`() {
    compose.setContent {
      AppTheme { SetLogTable(russianCalorieRows(), onTap = {}, onLongPress = {}) }
    }

    compose.onAllNodesWithContentDescription("15 ккал", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("20 ккал", useUnmergedTree = true).assertCountEquals(1)
  }

  private fun calorieRows() =
    listOf(
      SetRowUi(0, 0, "Air Bike (Calories)", null, null, null, null, true, plannedCalories = 15),
      SetRowUi(1, 0, "Row (Calories)", null, null, null, null, false, plannedCalories = 20),
    )

  private fun russianCalorieRows() =
    listOf(
      SetRowUi(
        0,
        0,
        "Велотренажёр (ассолтбайк)",
        null,
        null,
        null,
        null,
        true,
        plannedCalories = 15,
      ),
      SetRowUi(
        1,
        0,
        "Гребля на гребном тренажёре",
        null,
        null,
        null,
        null,
        false,
        plannedCalories = 20,
      ),
    )

  private fun capture(name: String, mode: ThemeMode, content: @Composable () -> Unit) {
    compose.setContent { AppTheme(ThemeSettings(mode = mode)) { Surface { content() } } }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks(useUnmergedTree = true)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
