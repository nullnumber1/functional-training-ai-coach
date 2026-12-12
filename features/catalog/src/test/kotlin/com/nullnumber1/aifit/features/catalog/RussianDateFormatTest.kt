package com.nullnumber1.aifit.features.catalog

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailScreen
import com.nullnumber1.aifit.features.catalog.detail.SessionFacts
import com.nullnumber1.aifit.features.catalog.detail.sampleDetailContent
import java.time.LocalDate
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The exercise card follows the UI locale even when the process default stays English. The chart
 * caption is drawn on canvas, so its pattern is covered by the formatter unit test.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RussianDateFormatTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `session dates come from the configuration locale`() {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
      val state =
        sampleDetailContent.copy(
          lastSessions =
            listOf(SessionFacts(LocalDate.of(2026, 11, 30), emptyList())) +
              sampleDetailContent.lastSessions,
        )
      compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }
      compose.onNodeWithText("12 дек.").assertExists()
      compose.onNodeWithText("30 нояб.").assertExists()
      val allText = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().allText()
      check(!allText.contains("Dec") && !allText.contains("Nov")) {
        "English month in $allText"
      }
    } finally {
      Locale.setDefault(previous)
    }
  }

  private fun SemanticsNode.allText(): String = buildString {
    config.getOrNull(SemanticsProperties.Text)?.forEach { append(it.text) }
    children.forEach { append(it.allText()) }
  }
}
