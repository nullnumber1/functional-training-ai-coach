package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The stored debrief turns stay readable under "how it went"; nothing here is editable. */
@RunWith(AndroidJUnit4::class)
class HistoryDetailFollowUpTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h3600dp-xxhdpi")
  fun `follow-up questions and answers are shown under how it went`() {
    val turns =
      listOf(
        FollowUpTurn("How much weight?", "20 kg on the bar"),
        FollowUpTurn("Did anything hurt?", "No pain at all"),
      )
    val content = sampleDetailContent.copy(howItWent = "Felt strong.", followUp = turns)

    compose.setContent { AppTheme { Surface { HistoryDetailScreen(content, {}) } } }
    compose.waitForIdle()

    compose.onNodeWithText("Felt strong.", useUnmergedTree = true).assertExists()
    turns.forEach { turn ->
      compose.onNodeWithText(turn.question, useUnmergedTree = true).assertExists()
      compose.onNodeWithText(turn.answer, useUnmergedTree = true).assertExists()
    }
  }
}
