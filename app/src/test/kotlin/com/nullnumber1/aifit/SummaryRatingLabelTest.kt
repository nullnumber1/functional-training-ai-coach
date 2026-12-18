package com.nullnumber1.aifit

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.R as HistoryR
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.R as SummaryR
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The middle block rating has a single name in the summary choice and in the history detail badge,
 * and the whole three-way choice stays readable at double font on a narrow screen.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
class SummaryRatingLabelTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `middle rating matches history and all choices fit without clipping`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ok = context.getString(SummaryR.string.summary_rating_ok)
    assertEquals(context.getString(HistoryR.string.history_detail_rating_ok), ok)

    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state =
              SummaryUiState(
                workoutTitle = context.getString(SummaryR.string.summary_preview_workout),
                blocks = listOf(BlockSummary("Warm-up", BlockRating.Easy, BlockKind.Warmup)),
                effort = 8,
              ),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
          )
        }
      }
    }
    compose.waitForIdle()

    val choices =
      listOf(
        context.getString(SummaryR.string.summary_rating_easy),
        ok,
        context.getString(SummaryR.string.summary_rating_hard),
      )
    choices.forEach { label ->
      val nodes = compose.onAllNodesWithText(label, useUnmergedTree = true)
      nodes.assertCountEquals(1)
      val node = nodes[0].fetchSemanticsNode()
      val layouts = mutableListOf<TextLayoutResult>()
      check(node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
      val layout = layouts.single()
      // hasVisualOverflow reports a false positive on button labels at fontScale 2; the
      // intrinsic width against the measured width is the clipping check used by the layout guards.
      assertFalse(
        "$label is clipped",
        layout.multiParagraph.intrinsics.maxIntrinsicWidth > layout.size.width + 1f,
      )
      assertFalse("$label overflows vertically", layout.didOverflowHeight)
      assertEquals("$label must not wrap inside a word", 1, layout.lineCount)
    }
  }
}
