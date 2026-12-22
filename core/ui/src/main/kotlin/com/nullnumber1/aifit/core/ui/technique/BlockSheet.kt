package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.doseText
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Test hook: the vertical scroller of the block sheet. */
const val BLOCK_SHEET_SCROLL_TAG = "block_sheet_scroll"

/** One exercise of a block sheet. A blank technique name is shown as a generic exercise label. */
data class BlockSheetExercise(val technique: TechniqueContent, val item: Item)

/** What an open block sheet shows: the exercises of one block, fixed by the caller. */
data class BlockSheetTarget(
  val kind: BlockKind,
  val format: BlockFormat,
  val exercises: List<BlockSheetExercise>,
)

/** The sheet content of this block; [technique] resolves the catalog text of one position. */
fun Block.sheetTarget(technique: (Item) -> TechniqueContent): BlockSheetTarget =
  BlockSheetTarget(kind, format, items.map { BlockSheetExercise(technique(it), it) })

/**
 * Read-only list of a block's exercises for the places that name a block without listing it
 * (`BlockSummary`). An exercise opens its technique above this sheet, so Back returns here first.
 */
@Composable
fun BlockSheetHost(
  target: BlockSheetTarget?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val open = target ?: return
  // An index, not the content: the open technique follows a target resolved in a new language.
  var exercise by remember { mutableStateOf<Int?>(null) }
  AppModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
    BlockSheetContent(open, onExerciseClick = { exercise = it })
  }
  TechniqueSheetHost(
    target =
      exercise?.let(open.exercises::getOrNull)?.let {
        TechniqueSheetTarget(
          content = it.technique.copy(name = it.displayName()),
          doseText = doseText(it.item),
          note = it.item.note ?: it.item.newExercise?.description,
        )
      },
    onDismiss = { exercise = null },
  )
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
fun BlockSheetContent(
  target: BlockSheetTarget,
  onExerciseClick: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .testTag(BLOCK_SHEET_SCROLL_TAG)
      .padding(bottom = AppTheme.spacing.m)
      .sheetBottomInset(),
  ) {
    BlockHeader(kind = target.kind, format = target.format, timerParts = emptyList())
    IslandGroup(title = null, modifier = Modifier.padding(horizontal = AppTheme.spacing.l)) {
      target.exercises.forEachIndexed { index, exercise ->
        row("exercise:$index") { ExerciseRow(exercise, onClick = { onExerciseClick(index) }) }
      }
    }
  }
}

@Composable
private fun ExerciseRow(exercise: BlockSheetExercise, onClick: () -> Unit) {
  val dose = doseParts(exercise.item)
  IslandRow(
    headline = exercise.displayName(),
    headlineStyle = MaterialTheme.typography.titleMedium,
    supportingContent = if (dose.isEmpty()) null else ({ DoseChipRow(dose) }),
    onClick = onClick,
  )
}

@Composable
private fun BlockSheetExercise.displayName(): String =
  technique.name.ifBlank { stringResource(R.string.block_sheet_exercise_unknown) }

private fun previewExercise(name: String, sets: Int, reps: Int) =
  BlockSheetExercise(
    techniqueContent(null, name),
    Item("preview", null, sets, reps, null, null, null, null, null, null),
  )

private val previewTarget =
  BlockSheetTarget(
    BlockKind.Strength,
    BlockFormat.Sets,
    listOf(previewExercise("Back squat", 4, 6), previewExercise("Push-up", 3, 12)),
  )

@Preview(name = "Block sheet content")
@Composable
private fun BlockSheetContentPreview() {
  AppTheme { Surface { BlockSheetContent(previewTarget, onExerciseClick = {}) } }
}

@Preview(name = "Block sheet")
@Composable
private fun BlockSheetHostPreview() {
  AppTheme { BlockSheetHost(previewTarget, onDismiss = {}) }
}
