package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The preview uses the same stat row as the Today card: three equal columns at normal text size,
 * and the measured stacking fallback when a word cannot fit its share.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewStatRowTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `three tiles fill the content width in equal columns`() {
    setContent()
    compose.waitForIdle()

    // The tag marks the stat row itself, which fills the padded content column.
    val row = compose.onNodeWithTag(PREVIEW_CONTENT_COLUMN_TAG).fetchSemanticsNode().boundsInRoot
    val tiles =
      listOf("40 min", "4 blocks", "15 exercises").map { phrase ->
        compose.onNodeWithContentDescription(phrase).fetchSemanticsNode().boundsInRoot
      }
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val inset = with(compose.density) { AppTheme.spacing.l.toPx() }
    val gap = with(compose.density) { AppTheme.spacing.s.toPx() }

    assertClose(tiles[0].width, tiles[1].width, "first and second tile widths")
    assertClose(tiles[1].width, tiles[2].width, "second and third tile widths")
    assertClose(tiles[0].left, row.left, "first tile left edge")
    assertClose(tiles[2].right, row.right, "last tile right edge")
    assertClose(row.left, root.left + inset, "row left edge against the content gutter")
    assertClose(row.right, root.right - inset, "row right edge against the content gutter")
    assertClose(
      tiles.sumOf { it.width.toDouble() }.toFloat() + 2 * gap,
      row.width,
      "tiles and gaps span the row",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `double font on a narrow window keeps every number and unit whole`() {
    setContent()
    compose.waitForIdle()
    compose.assertScreenLayout()

    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    listOf("40", "4", "15", "мин", "блока", "упражнений").forEach { text ->
      val layout = textLayout(text)
      assertEquals(1, layout.lineCount, "wrapped: $text")
      assertFalse(layout.hasVisualOverflow, "clipped: $text")
      val bounds =
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      assertTrue(
        bounds.left >= root.left - 1f && bounds.right <= root.right + 1f,
        "outside the screen: $text ($bounds)",
      )
    }

    // With a word wider than its share, StatTileRow stacks the tiles and puts the unit inline.
    val tops =
      listOf("40 мин", "4 блока", "15 упражнений").map { phrase ->
        compose.onNodeWithContentDescription(phrase).fetchSemanticsNode().boundsInRoot.top
      }
    assertTrue(tops[0] < tops[1] && tops[1] < tops[2], "expected a column, got $tops")
  }

  private fun setContent() {
    compose.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewScreen(
            PreviewUiState.Content(
              title = "Full body strength",
              rationale = "A short plan for the test.",
              estimatedMinutes = 40,
              blocks = listOf(4, 4, 4, 3).mapIndexed { index, count -> block(index, count) },
              feedback = "",
              reworking = false,
              reworkError = null,
            ),
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ -> },
            rememberTextFieldState(),
            {},
            {},
          )
        }
      }
    }
  }

  private fun block(index: Int, itemCount: Int) =
    BlockUi(
      index = index,
      kind = BlockKind.Strength,
      format = BlockFormat.Sets,
      timer = TimerSpec(null, null, null, null, null, null),
      items =
        (0 until itemCount).map { itemIndex ->
          ItemUi(
            index = itemIndex,
            name = "Synthetic $index $itemIndex",
            item = Item(null, null, null, null, null, null, null, null, null, null),
            suggestion = false,
          )
        },
      note = null,
      completed = false,
      locked = false,
    )

  private fun textLayout(text: String): TextLayoutResult {
    val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult])
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(action.action)(layouts))
    return checkNotNull(layouts.firstOrNull())
  }

  private fun assertClose(actual: Float, expected: Float, what: String) {
    assertTrue(abs(actual - expected) <= 1f, "$what: $actual differs from $expected")
  }
}
