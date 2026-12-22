package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.history.detail.HistoryDetailUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** History marks a run session with or without a log; a workout of several blocks is not one. */
class FreeRunTitleMappingTest {
  private val runBlock =
    Block(
      BlockKind.Metcon,
      BlockFormat.ForTime,
      TimerSpec(null, null, null, null, null, null),
      listOf(Item("outdoor_run", null, 1, null, null, null, null, null, null, null)),
      null,
    )

  @Test
  fun `a run without a log is a run session in the list and in the detail`() {
    val record = recordOf(runBlock)

    assertTrue(row(record).isRunSession)
    assertTrue(detail(record).isRunSession)
  }

  @Test
  fun `a workout of several blocks with the title Run is not a run session`() {
    val record = recordOf(runBlock, runBlock)

    assertEquals(FREE_RUN_TITLE, row(record).title)
    assertFalse(row(record).isRunSession)
    assertEquals(FREE_RUN_TITLE, detail(record).title)
    assertFalse(detail(record).isRunSession)
  }

  private fun row(record: WorkoutRecord) = historyRows(listOf(record), historyZone).single()

  private fun detail(record: WorkoutRecord) =
    detailState(record, emptyMap(), historyZone).toUiState("Synthetic error text")
      as HistoryDetailUiState.Content

  private fun recordOf(vararg blocks: Block) =
    completedWorkout.copy(
      plan = completedWorkout.plan.copy(title = FREE_RUN_TITLE, blocks = blocks.toList()),
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
    )
}
