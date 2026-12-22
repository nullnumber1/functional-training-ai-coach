package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The block sheet opens the technique of the tapped exercise above itself (#627). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockSheetHostTest {
  @get:Rule val compose = createComposeRule()

  private var target by mutableStateOf<BlockSheetTarget?>(null)

  @Test
  fun `the technique shows the dose and the note that the list leaves out`() {
    show(sheetTarget(sheetExercise("Back squat"), sheetExercise("Push-up", note = "Slow tempo")))
    compose.onNode(hasText("Slow tempo")).assertDoesNotExist()

    open("Push-up")

    compose.onNode(inTechnique("Push-up")).assertExists()
    compose.onNode(inTechnique("3 sets, 8 reps")).assertExists()
    compose.onNode(inTechnique("Slow tempo")).assertExists()
    compose.onNodeWithTag(BLOCK_SHEET_SCROLL_TAG).assertExists()
  }

  @Test
  fun `an open technique follows the names of a new language`() {
    show(sheetTarget(sheetExercise("Back squat")))
    open("Back squat")

    compose.runOnIdle { target = sheetTarget(sheetExercise("Приседание со штангой")) }
    compose.waitForIdle()

    compose.onNode(inTechnique("Приседание со штангой")).assertExists()
  }

  @Test
  fun `an exercise without a name keeps its row and its technique`() {
    show(sheetTarget(sheetExercise("")))

    open("Exercise")

    compose.onNode(inTechnique("Exercise")).assertExists()
  }

  @Test
  fun `closing the block closes its technique too`() {
    show(sheetTarget(sheetExercise("Back squat")))
    open("Back squat")

    compose.runOnIdle { target = null }
    compose.waitForIdle()

    compose.onNodeWithTag(BLOCK_SHEET_SCROLL_TAG).assertDoesNotExist()
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertDoesNotExist()
  }

  private fun show(open: BlockSheetTarget) {
    target = open
    compose.setContent { AppTheme { BlockSheetHost(target, onDismiss = { target = null }) } }
    compose.waitForIdle()
    compose.onNodeWithTag(BLOCK_SHEET_SCROLL_TAG).assertIsDisplayed()
  }

  private fun open(name: String) {
    compose
      .onNode(hasText(name) and hasClickAction())
      .performSemanticsAction(SemanticsActions.OnClick)
    compose.waitForIdle()
  }

  private fun inTechnique(text: String): SemanticsMatcher =
    hasText(text) and hasAnyAncestor(hasTestTag(TECHNIQUE_SCROLL_TAG))
}
