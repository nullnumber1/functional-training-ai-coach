package com.nullnumber1.aifit.features.history.detail

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.ui.component.BlockSummary
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HYPHENATED_RU_TITLE
import com.nullnumber1.aifit.features.history.LONG_RU_ERROR
import com.nullnumber1.aifit.features.history.LONG_RU_TITLE
import com.nullnumber1.aifit.features.history.PlaceLabel
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The detail header must keep its layout invariants across the worst font, locale and width mix.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  companion object {
    private const val DETAIL_FOOTER = "Heavy squats, finisher felt fast."
    private const val RU_DETAIL_FOOTER = "Тяжёлые приседания, финиш прошёл быстро"
    private const val RAW_TITLE_TAG = "raw-title"
    private const val TITLE_WIDTH_DP = 48
    private const val LONG_TITLE =
      "Upper body push and pull with a long interval finisher, mobility and an extended stretch"
    /** The longest Russian name in the catalog, used as a stored item name. */
    private const val LONG_EXERCISE =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    private const val LONG_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
    private const val LONG_RATIONALE =
      "Толчок и тяга в балансе с коротким интервальным финишем перед растяжкой и дыханием"

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()
  }

  @Test
  fun expandedHeader() {
    render()
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  @Test
  fun collapsedHeader() {
    render()
    compose.onNodeWithText(DETAIL_FOOTER).performScrollTo()
    compose.waitForIdle()
    compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).assertExists()
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  /** A hyphenated Russian compound in the title breaks after its hyphens in the expanded bar. */
  @Test
  fun expandedHyphenatedTitle() {
    render(sampleDetailContent.copy(title = HYPHENATED_RU_TITLE))
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  /** The collapsed bar wraps the same title at large fonts; it must not split inside a word. */
  @Test
  fun collapsedHyphenatedTitle() {
    render(sampleDetailContent.copy(title = HYPHENATED_RU_TITLE))
    compose.onNodeWithText(DETAIL_FOOTER).performScrollTo()
    compose.waitForIdle()
    compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).assertExists()
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  /**
   * A title that cannot fit proves the faded-overflow marking, not a short sample, keeps it green.
   */
  @Test
  fun collapsedLongTitle() {
    render(sampleDetailContent.copy(title = LONG_TITLE))
    compose.onNodeWithText(DETAIL_FOOTER).performScrollTo()
    compose.waitForIdle()
    val title = compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED, useUnmergedTree = true)
    val layouts = mutableListOf<TextLayoutResult>()
    val getLayout = title.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
    check(getLayout.action!!.invoke(layouts))
    check(layouts.single().hasVisualOverflow) { "the long title must overflow the collapsed bar" }
    compose.assertLayoutInvariants(compose.onNodeWithTag(DETAIL_TOP_BAR_TAG))
  }

  /**
   * The local mutation behind the collapsed-title pilot, kept as a guard: the same title without a
   * FadedOverflow marking fails the overflow check in every matrix case.
   */
  @Test
  fun collapsedLongTitleWithoutFadeIsRejected() {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            Text(
              LONG_TITLE,
              maxLines = 1,
              modifier = Modifier.testTag(RAW_TITLE_TAG).width(TITLE_WIDTH_DP.dp),
            )
          }
        }
      }
    }
    compose.waitForIdle()
    val title = compose.onNodeWithTag(RAW_TITLE_TAG, useUnmergedTree = true)
    val layouts = mutableListOf<TextLayoutResult>()
    val getLayout = title.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
    check(getLayout.action!!.invoke(layouts))
    check(layouts.single().hasVisualOverflow) { "the unmarked title must overflow its box" }
    val failure = runCatching {
      compose.assertLayoutInvariants(compose.onNodeWithTag(RAW_TITLE_TAG))
    }
      .exceptionOrNull()
    check(failure?.message?.contains("visual overflow") == true) {
      "an unmarked long title must fail the overflow guard: $failure"
    }
  }

  @Test
  fun fullContentKeepsLayoutInvariants() {
    render(longContent())
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(LONG_EXERCISE))
  }

  /** Added and removed blocks are summaries, so the invariants require them to open (#627). */
  @Test
  fun editedBlocksKeepLayoutInvariants() {
    val block = BlockSheetTarget(BlockKind.Mobility, BlockFormat.Sets, emptyList())
    val edit = longContent().edits.single()
    render(
      longContent()
        .copy(
          checkin = null,
          blocks = emptyList(),
          edits =
            listOf(
              edit.copy(
                changes = listOf(EditChangeUi.BlockAdded(block), EditChangeUi.BlockRemoved(block)),
              ),
            ),
        ),
    )
    compose.onAllNodes(SemanticsMatcher.keyIsDefined(BlockSummary)).assertCountEquals(2)
    compose.onNodeWithTag(editBlockTag(0, 1)).performScrollTo()
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun scrolledContentKeepsLayoutInvariants() {
    render(longContent())
    compose.onNodeWithText(RU_DETAIL_FOOTER).performScrollTo()
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf(LONG_EXERCISE))
  }

  /** The full card with the longest name, three-digit weights and a long place name. */
  private fun longContent(): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      title = LONG_RU_TITLE,
      rationale = LONG_RATIONALE,
      checkin = CheckinUi(60, 3, listOf(BodyArea.Shoulders), LONG_PLACE),
      blocks =
        sampleDetailContent.blocks.map { block ->
          block.copy(
            items =
              block.items.map { item ->
                item.copy(
                  name = LONG_EXERCISE,
                  nameEnglish = null,
                  sets =
                    listOf(
                      SetFact(123.0, 5, null),
                      SetFact(145.5, 4, 240),
                      SetFact(187.0, 3, 300),
                    ),
                )
              },
          )
        },
      edits =
        listOf(
          EditUi(
            LocalDateTime.of(2026, 12, 28, 9, 12),
            EditSource.AiFeedback,
            LONG_RU_ERROR,
            listOf(EditChangeUi.ItemRemoved(LONG_EXERCISE)),
          ),
        ),
      howItWent = RU_DETAIL_FOOTER,
      place = PlaceLabel.Named(LONG_PLACE),
    )

  private fun render(content: HistoryDetailUiState.Content = sampleDetailContent) {
    compose.setContent {
      matrix.Content { AppTheme { Surface { HistoryDetailScreen(content, onBack = {}) } } }
    }
    compose.waitForIdle()
  }
}
