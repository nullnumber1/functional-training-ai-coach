package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Every block heading keeps whole words at both font scales in both locales. */
@RunWith(AndroidJUnit4::class)
class HistoryBlockHeaderLineBreakTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun `Russian intervals format stays whole at double font`() {
    show(sampleDetailContent)
    val layout = layoutOf("Интервалы")
    assertEquals(1, layout.lineCount, "the Intervals label must not split at double font")
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun `Russian headings keep words whole at normal font`() = checkAllHeadings()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun `Russian headings keep words whole at double font`() = checkAllHeadings()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
  fun `English headings keep words whole at normal font`() = checkAllHeadings()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun `English headings keep words whole at double font`() = checkAllHeadings()

  /** One block per kind and format, each with a rating so the pill crowds the labels. */
  private fun checkAllHeadings() {
    show(allBlockKindsContent())
    compose.assertNoMidWordLineBreaks()
  }

  private fun show(state: HistoryDetailUiState.Content) {
    compose.setContent {
      AppTheme { Surface { HistoryDetailScreen(state, {}) } }
    }
    compose.waitForIdle()
  }

  private fun layoutOf(text: String): TextLayoutResult {
    val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $text",
    )
    return layouts.single()
  }

  private fun allBlockKindsContent(): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      rationale = "",
      checkin = null,
      edits = emptyList(),
      effort = null,
      howItWent = null,
      place = null,
      blocks =
        BlockKind.entries.flatMap { kind ->
          BlockFormat.entries.map { format ->
            DetailBlockUi(
              kind,
              format,
              TimerSpec(null, null, null, null, null, null),
              emptyList(),
              null,
              BlockRating.Ok,
              true,
            )
          }
        },
    )
}
