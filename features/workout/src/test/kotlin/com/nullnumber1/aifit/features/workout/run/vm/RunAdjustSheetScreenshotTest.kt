package com.nullnumber1.aifit.features.workout.run.vm

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.R as UiR
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunAdjustSheetScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings())

  @Test fun adjustContentLight() = capture(ThemeMode.Light, "run_adjust_content_light")

  @Test fun adjustContentDark() = capture(ThemeMode.Dark, "run_adjust_content_dark")

  @Test
  fun `microphone is hidden when dictation is absent`() {
    setContent(adjustDraft.copy(dictationButton = null))
    compose
      .onNodeWithContentDescription(label(UiR.string.dictation_button_start))
      .assertDoesNotExist()
  }

  @Test
  fun `clicking the microphone sends a dictation toggle`() {
    val events = mutableListOf<RunAdjustEvent>()
    setContent(adjustDraft, onEvent = { events += it })

    compose.onNodeWithContentDescription(label(UiR.string.dictation_button_start)).performClick()
    assertEquals(listOf<RunAdjustEvent>(RunAdjustEvent.Dictation.Toggle), events)
  }

  @Test
  fun `dictation message is shown inside the sheet`() {
    setContent(adjustDraft, message = label(R.string.preview_no_speech))
    compose.waitForIdle()

    compose.onNodeWithText(label(R.string.preview_no_speech)).assertExists()
  }

  @Test
  fun `download failure in the sheet offers a reachable retry`() {
    val events = mutableListOf<RunAdjustEvent>()
    setContent(
      adjustDraft,
      message = label(R.string.preview_model_download_failed),
      actionLabel = label(R.string.preview_retry),
      onAction = { events += RunAdjustEvent.Dictation.Download },
    )
    compose.waitForIdle()

    compose.onNodeWithText(label(R.string.preview_retry)).performClick()
    assertEquals(listOf<RunAdjustEvent>(RunAdjustEvent.Dictation.Download), events)
  }

  @Test
  fun `positions are separate nodes without markup characters`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface { RunAdjustSheetContent(adjustDraft, {}, SnackbarHostState()) }
      }
    }
    compose.onNodeWithText("Cat cow").assertExists()
    // Owner's 07.12 rule: no markup symbols and no label treated as a text separator.
    listOf("→", "←", "↑", "↓", "·", "•", "|", "/", "×", "−", "+", "—", "…", ": ").forEach { symbol
      ->
      compose.onAllNodes(hasText(symbol, substring = true)).assertCountEquals(0)
    }
  }

  @Test
  fun `every block offers add exercise with a numbered description`() {
    setContent(twoBlockDraft)

    compose
      .onNodeWithContentDescription(label(R.string.preview_add_exercise_description, 1))
      .fetchSemanticsNode()
    compose
      .onNodeWithContentDescription(label(R.string.preview_add_exercise_description, 2))
      .fetchSemanticsNode()
  }

  @Test
  fun `add exercise is the last row of its block`() {
    setContent(twoBlockDraft)
    compose
      .onAllNodesWithText(label(R.string.preview_add_exercise), useUnmergedTree = true)
      .assertCountEquals(2)

    val firstItem = compose.onNodeWithText("Cat cow").fetchSemanticsNode().boundsInRoot.top
    val secondItem = compose.onNodeWithText("Back squat").fetchSemanticsNode().boundsInRoot.top
    val addRows =
      compose
        .onAllNodesWithText(label(R.string.preview_add_exercise), useUnmergedTree = true)
        .fetchSemanticsNodes()
    assertEquals(2, addRows.size)
    val firstAdd = addRows[0].boundsInRoot.top
    val secondAdd = addRows[1].boundsInRoot.top
    assertTrue(firstItem < firstAdd && firstAdd < secondItem && secondItem < secondAdd)
  }

  @Test
  fun `clicking add exercise sends one open picker event for that block`() {
    val events = mutableListOf<RunAdjustEvent>()
    setContent(twoBlockDraft, onEvent = { events += it })

    compose
      .onNodeWithContentDescription(label(R.string.preview_add_exercise_description, 2))
      .performScrollTo()
      .performClick()

    assertEquals(listOf<RunAdjustEvent>(RunAdjustEvent.OpenPicker(1)), events)
  }

  private fun setContent(
    draft: RunAdjustments,
    mode: ThemeMode = ThemeMode.Light,
    onEvent: (RunAdjustEvent) -> Unit = {},
    snackbarHostState: SnackbarHostState = SnackbarHostState(),
    message: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
  ) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          if (message != null) {
            LaunchedEffect(message) {
              val result = snackbarHostState.showSnackbar(message, actionLabel = actionLabel)
              if (result == SnackbarResult.ActionPerformed) onAction()
            }
          }
          RunAdjustSheetContent(draft, onEvent, snackbarHostState)
        }
      }
    }
  }

  private fun capture(mode: ThemeMode, name: String) {
    setContent(adjustDraft, mode)
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}

/** Synthetic blocks from the shared run fixture; the production source holds no test data. */
private fun draft(blockCount: Int) =
  RunAdjustments(
    blocks =
      PlanUiMapper.map(
        RunVmFixtures.plan.copy(blocks = RunVmFixtures.plan.blocks.take(blockCount)),
        mapOf("cat_cow" to "Cat cow", "back-squat" to "Back squat"),
        emptySet(),
        emptySet(),
      ),
    feedback = "Less pressing",
    // The screenshot fixture keeps the microphone that main captured (F11).
    dictationButton = DictationButtonState.Idle,
  )

private val adjustDraft = draft(1)
private val twoBlockDraft = draft(2)
