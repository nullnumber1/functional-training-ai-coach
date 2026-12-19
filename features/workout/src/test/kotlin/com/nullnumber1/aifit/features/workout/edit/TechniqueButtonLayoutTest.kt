package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.then
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_INFO_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The technique button of the item sheet and the picker stays fully inside a 360 dp window and
 * never overlaps the exercise name at every required font scale in both languages.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi")
class TechniqueButtonLayoutTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `item sheet keeps the info button on screen`() {
    val state = mutableStateOf(Matrix())
    compose.setContent {
      val current = state.value
      Override(current) {
        AppTheme { Surface { ItemEditSheetContent(itemState(current.name), {}, {}, {}, {}, {}) } }
      }
    }
    forEachCase(state) {
      assertButton(name = it.name, textTag = "item_exercise_name")
      val button = compose.onNodeWithTag(TECHNIQUE_INFO_TAG).fetchSemanticsNode().boundsInRoot
      val dropdown =
        compose
          .onNodeWithTag("item_exercise_icon", useUnmergedTree = true)
          .fetchSemanticsNode()
          .boundsInRoot
      assertFalse(button.overlaps(dropdown), "button $button overlaps dropdown $dropdown")
    }
  }

  @Test
  fun `picker keeps the info button on screen`() {
    val state = mutableStateOf(Matrix())
    compose.setContent {
      val current = state.value
      Override(current) {
        AppTheme {
          Surface {
            ExercisePickerSheetContent(
              options = listOf(ExerciseOption("squat", current.name, MovementPattern.Squat)),
              query = "",
              onQueryChange = {},
              onPick = {},
            )
          }
        }
      }
    }
    forEachCase(state) {
      assertButton(name = it.name, textTag = null)
    }
  }

  private fun forEachCase(
    state: androidx.compose.runtime.MutableState<Matrix>,
    check: (Matrix) -> Unit,
  ) {
    for (locale in listOf("en", "ru")) {
      for (scale in SCALES) {
        val current = Matrix(scale, locale)
        compose.runOnIdle { state.value = current }
        compose.waitForIdle()
        check(current)
      }
    }
  }

  private fun assertButton(name: String, textTag: String?) {
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val button = compose.onNodeWithTag(TECHNIQUE_INFO_TAG).fetchSemanticsNode().boundsInRoot
    assertTrue(button.left >= root.left && button.right <= root.right, "button $button in $root")
    val text =
      if (textTag != null) {
        compose.onNodeWithTag(textTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      } else {
        compose.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      }
    assertFalse(button.overlaps(text), "button $button overlaps name $text")
  }

  @androidx.compose.runtime.Composable
  private fun Override(matrix: Matrix, content: @androidx.compose.runtime.Composable () -> Unit) {
    DeviceConfigurationOverride(
      DeviceConfigurationOverride.FontScale(matrix.fontScale) then
        DeviceConfigurationOverride.Locales(LocaleList(matrix.locale)),
    ) {
      content()
    }
  }

  private data class Matrix(val fontScale: Float = 1f, val locale: String = "en") {
    val name: String
      get() =
        if (locale == "ru") {
          "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
        } else {
          "Lying prone stretch with the bent leg pulled towards the opposite shoulder"
        }
  }

  private fun itemState(name: String) =
    ItemEditState(
      exerciseId = "squat",
      exerciseName = name,
      pattern = MovementPattern.Squat,
      sets = 4,
      reps = 8,
      kg = 60.0,
      calories = null,
      distanceM = null,
      timeSec = null,
      restSec = 90,
      original =
        Item(
          exerciseId = "squat",
          newExercise = null,
          sets = 4,
          reps = 8,
          timeSec = null,
          distanceM = null,
          calories = null,
          load = Load(kg = 60.0, rpe = null, percent1rm = null),
          restSec = 90,
          note = null,
        ),
    )

  private companion object {
    val SCALES = listOf(1.3f, 1.5f, 1.8f, 2f)
  }
}
