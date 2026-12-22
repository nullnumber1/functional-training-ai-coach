package com.nullnumber1.aifit.features.history.progress

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_INFO_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The technique button after each lift chip stays reachable, fully inside a 360 dp window and clear
 * of the chip text at every required font scale in both languages.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi")
class ProgressTechniqueButtonLayoutTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `lift row keeps the info button on screen`() {
    val state = mutableStateOf(Matrix())
    compose.setContent {
      val current = state.value
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.FontScale(current.fontScale) then
          DeviceConfigurationOverride.Locales(LocaleList(current.locale)),
      ) {
        AppTheme {
          HistorySwitcherScreen(
            view = HistoryView.Progress,
            onSelectView = {},
            listState = HistoryListUiState.Loading,
            progressState = progress(current.name),
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    for (locale in listOf("en", "ru")) {
      for (scale in SCALES) {
        val current = Matrix(scale, locale)
        compose.runOnIdle { state.value = current }
        compose.waitForIdle()
        assertButton(current.name)
      }
    }
  }

  private fun assertButton(name: String) {
    val buttonNode = compose.onNodeWithTag(TECHNIQUE_INFO_TAG)
    buttonNode.performScrollTo()
    compose.waitForIdle()
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val button = buttonNode.fetchSemanticsNode().boundsInRoot
    assertTrue(button.left >= root.left && button.right <= root.right, "button $button in $root")
    val chip =
      compose.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    assertFalse(button.overlaps(chip), "button $button overlaps chip $chip")
  }

  private fun progress(name: String): ProgressUiState.Content =
    sampleProgress.copy(
      exercises = listOf(sampleProgress.exercises.first().copy(name = name)),
      selectedExerciseId = sampleProgress.exercises.first().exerciseId,
    )

  private data class Matrix(val fontScale: Float = 1f, val locale: String = "en") {
    val name: String
      get() =
        if (locale == "ru") {
          "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
        } else {
          "Lying prone stretch with the bent leg pulled towards the opposite shoulder"
        }
  }

  private companion object {
    val SCALES = listOf(1.3f, 1.5f, 1.8f, 2f)
  }
}
