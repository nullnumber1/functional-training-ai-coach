package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The run hero's exercise column beside the technique button on a 360 dp screen at fontScale 2:
 * every dose chip shows its whole phrase, wraps only at word spaces (no exception for long words
 * here) and stays inside the column (#440).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
class RunHeroDoseChipTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `flow warm-up reps chip keeps its unit`() {
    render(
      kind = BlockKind.Warmup,
      format = BlockFormat.Flow,
      name = "Круговые вращения руками",
      item = Item("arm-circles", null, null, REPS, null, null, null, null, null, null),
      // A multi-item Flow block names no current exercise (#526), so the hero shows the card only
      // for a single-item block.
      itemCount = 1,
    )
    assertWholeChip("10 повторений")
  }

  @Test
  fun `sets rest chip keeps its unit`() {
    render(
      kind = BlockKind.Strength,
      format = BlockFormat.Sets,
      name = "Подтягивания на перекладине строгие",
      item = Item("pull-up", null, SETS, PULL_UP_REPS, null, null, null, null, REST_SEC, null),
    )
    assertWholeChip("1 мин 30 с отдыха")
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `english sets rest chip keeps its unit`() {
    render(
      kind = BlockKind.Strength,
      format = BlockFormat.Sets,
      name = "Strict pull-up on the bar",
      item = Item("pull-up", null, SETS, PULL_UP_REPS, null, null, null, null, REST_SEC, null),
    )
    assertWholeChip("1 min 30 s rest")
  }

  private fun render(
    kind: BlockKind,
    format: BlockFormat,
    name: String,
    item: Item,
    itemCount: Int = 2,
  ) {
    val base = sampleRunState()
    val state =
      base.copy(
        block =
          base.block.copy(
            kind = kind,
            format = format,
            items = List(itemCount) { index -> ItemUi(index, name, item, false) },
          ),
        itemIndex = 0,
        techniqueAvailable = true,
      )
    compose.setContent {
      AppTheme { WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {}) }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
  }

  private fun assertWholeChip(text: String) {
    val texts = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue(texts.isNotEmpty(), "no dose chip '$text'")
    texts.forEach { node ->
      val layouts = mutableListOf<TextLayoutResult>()
      val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)
      assertTrue(action(layouts))
      val layout = layouts.single()
      assertFalse(layout.breaksWord(), "'$text' wraps inside a word")
      assertEquals(
        layout.layoutInput.text.length,
        layout.getLineEnd(layout.lineCount - 1, visibleEnd = true),
        "'$text' loses its end",
      )
      assertFalse(layout.hasVisualOverflow, "'$text' is clipped")
    }
    val chips =
      compose
        .onAllNodesWithContentDescription(text, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .mapNotNull { chip -> chip.clickableAncestor()?.let { chip to it } }
    assertTrue(chips.isNotEmpty(), "no '$text' chip inside a tappable exercise column")
    chips.forEach { (chip, column) ->
      // Unclipped bounds: the hero may sit partly below the scrolled viewport at fontScale 2.
      val bounds = chip.unclippedBounds()
      val outer = column.unclippedBounds()
      assertTrue(
        bounds.left >= outer.left - TOLERANCE_PX &&
          bounds.right <= outer.right + TOLERANCE_PX &&
          bounds.top >= outer.top - TOLERANCE_PX &&
          bounds.bottom <= outer.bottom + TOLERANCE_PX,
        "'$text' chip $bounds lies outside its column $outer",
      )
    }
  }

  private fun SemanticsNode.unclippedBounds(): Rect = Rect(positionInRoot, size.toSize())

  private fun SemanticsNode.clickableAncestor(): SemanticsNode? {
    var current = parent
    while (current != null) {
      if (current.config.contains(SemanticsActions.OnClick)) return current
      current = current.parent
    }
    return null
  }
}

private const val REPS = 10
private const val SETS = 4
private const val PULL_UP_REPS = 6
private const val REST_SEC = 90
private const val TOLERANCE_PX = 1f
