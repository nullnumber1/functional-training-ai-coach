package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class LockedBlocksTest {

  private fun planWith(vararg notes: String) =
    samplePlan("today").let { base ->
      base.copy(blocks = notes.map { base.blocks[0].copy(note = it) })
    }

  /** Blocks with distinct kinds and formats, so a reorder or retype is observable. */
  private fun distinctPlan() =
    samplePlan("today").let { base ->
      val template = base.blocks[0]
      base.copy(
        blocks =
          listOf(
            template.copy(kind = BlockKind.Warmup, format = BlockFormat.Flow),
            template.copy(kind = BlockKind.Strength, format = BlockFormat.Sets),
            template.copy(kind = BlockKind.Metcon, format = BlockFormat.Amrap),
          ),
      )
    }

  /** Same kind and format, different exercises: a reorder is not a type change. */
  private fun sameTypePlan() =
    samplePlan("today").let { base ->
      val template = base.blocks[0]
      base.copy(
        blocks =
          listOf(
            template.copy(note = "first"),
            template.copy(
              items = listOf(template.items[0].copy(exerciseId = "synthetic_other")),
              note = "second",
            ),
          ),
      )
    }

  private fun threeItemPlan() =
    samplePlan("today").let { base ->
      val template = base.blocks[0]
      base.copy(
        blocks =
          listOf(
            template.copy(
              items =
                listOf(
                  template.items[0].copy(exerciseId = "synthetic_a"),
                  template.items[0].copy(exerciseId = "synthetic_b"),
                  template.items[0].copy(exerciseId = "synthetic_c"),
                ),
            ),
          ),
      )
    }

  private fun retyped(plan: WorkoutPlan, block: Int) =
    plan.copy(
      blocks =
        plan.blocks.mapIndexed { index, value ->
          if (index == block) value.copy(kind = BlockKind.Mobility, format = BlockFormat.Flow)
          else value
        },
    )

  private fun record(
    completed: Set<Int> = emptySet(),
    logs: List<SetLog> = emptyList(),
    metcons: List<MetconResult> = emptyList(),
  ) =
    WorkoutRecord(
      id = "workout-1",
      createdAt = Instant.parse("2026-12-05T09:00:00Z"),
      status = WorkoutStatus.InProgress,
      checkin = null,
      plan = samplePlan("today"),
      promptVersion = 7,
      edits = emptyList(),
      setLogs = logs,
      metconResults = metcons,
      feedback = null,
      completedAt = null,
      completedBlocks = completed,
    )

  @Test
  fun `locked blocks combine all three sources without duplicates`() {
    val record =
      record(
        completed = setOf(0, 3),
        logs =
          listOf(
            SetLog(0, 0, 0, 40.0, 5, null, true),
            SetLog(1, 0, 0, 40.0, 5, null, true),
          ),
        metcons = listOf(MetconResult(1, 4, 2, null, false), MetconResult(2, 3, 0, null, false)),
      )

    assertEquals(setOf(0, 1, 2, 3), record.lockedBlocks())
  }

  @Test
  fun `locked blocks are empty when no facts were recorded`() {
    assertEquals(emptySet(), record().lockedBlocks())
  }

  @Test
  fun `canRestructure is true only strictly past every locked block`() {
    val record = record(completed = setOf(0, 1))

    assertTrue(record.canRestructure(2))
    assertFalse(record.canRestructure(1))
    assertFalse(record.canRestructure(0))
  }

  @Test
  fun `set logs and metcon results lock restructuring at their blocks`() {
    val record =
      record(
        logs = listOf(SetLog(2, 0, 0, 40.0, 5, null, true)),
        metcons = listOf(MetconResult(3, 4, 0, null, false)),
      )

    assertEquals(setOf(2, 3), record.lockedBlocks())
    assertFalse(record.canRestructure(3))
    assertTrue(record.canRestructure(4))
  }

  @Test
  fun `a record without facts can be restructured anywhere`() {
    assertTrue(record().canRestructure(0))
  }

  @Test
  fun `canEditBlock is false for every source of facts`() {
    val record =
      record(
        completed = setOf(0),
        logs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true)),
        metcons = listOf(MetconResult(2, 4, 0, null, false)),
      )

    assertFalse(record.canEditBlock(0))
    assertFalse(record.canEditBlock(1))
    assertFalse(record.canEditBlock(2))
    assertTrue(record.canEditBlock(3))
    assertTrue(record().canEditBlock(0))
  }

  @Test
  fun `acceptsRework is true when no facts are recorded`() {
    assertTrue(record().acceptsRework(samplePlan("reworked")))
  }

  @Test
  fun `acceptsRework allows edits of unlocked blocks`() {
    val plan = planWith("warmup", "strength", "metcon")
    val record = record(completed = setOf(1)).copy(plan = plan)
    val reworked =
      plan.copy(
        title = "reworked",
        blocks =
          listOf(
            plan.blocks[0].copy(note = "edited"),
            plan.blocks[1],
            plan.blocks[2].copy(note = "edited"),
          ),
      )

    assertTrue(record.acceptsRework(reworked))
  }

  @Test
  fun `acceptsRework freezes blocks with set logs and metcon results`() {
    val plan = planWith("warmup", "strength", "metcon")
    val record =
      record(
          logs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true)),
          metcons = listOf(MetconResult(2, 4, 0, null, false)),
        )
        .copy(plan = plan)
    val reworked =
      plan.copy(
        blocks =
          listOf(
            plan.blocks[0],
            plan.blocks[1].copy(note = "edited"),
            plan.blocks[2].copy(note = "edited"),
          ),
      )

    assertFalse(record.acceptsRework(reworked))
  }

  @Test
  fun `acceptsRework rejects a locked block shifted by an inserted block`() {
    val plan = planWith("warmup", "strength", "metcon")
    val record = record(completed = setOf(1)).copy(plan = plan)
    val reworked =
      plan.copy(
        blocks =
          listOf(
            plan.blocks[0],
            plan.blocks[0].copy(note = "extra"),
            plan.blocks[1],
            plan.blocks[2],
          ),
      )

    assertFalse(record.acceptsRework(reworked))
  }

  @Test
  fun `acceptsRework rejects a locked block moved by a removal`() {
    val plan = planWith("warmup", "strength", "metcon")
    val record = record(logs = listOf(SetLog(2, 0, 0, 40.0, 5, null, true))).copy(plan = plan)

    assertFalse(record.acceptsRework(plan.copy(blocks = listOf(plan.blocks[0], plan.blocks[2]))))
  }

  @Test
  fun `acceptsRework rejects a rework without a block at the locked index`() {
    val plan = planWith("warmup", "strength", "metcon")
    val record = record(completed = setOf(2)).copy(plan = plan)

    assertFalse(record.acceptsRework(plan.copy(blocks = plan.blocks.take(2))))
  }

  @Test
  fun `acceptsRework does not throw when a fact index is outside the stored plan`() {
    assertFalse(record(completed = setOf(3)).acceptsRework(samplePlan("reworked")))
  }

  @Test
  fun `a completed block alone freezes its index`() {
    val plan = distinctPlan()
    val error =
      assertFailsWith<FrozenBlockEditException> {
        record(completed = setOf(1)).copy(plan = plan).requirePlanReplacement(retyped(plan, 1))
      }

    assertEquals(1, error.blockIndex)
  }

  @Test
  fun `a set log alone freezes its block`() {
    val plan = distinctPlan()
    val error =
      assertFailsWith<FrozenBlockEditException> {
        record(logs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true)))
          .copy(plan = plan)
          .requirePlanReplacement(retyped(plan, 1))
      }

    assertEquals(1, error.blockIndex)
  }

  @Test
  fun `a metcon result alone freezes its block`() {
    val plan = distinctPlan()
    val error =
      assertFailsWith<FrozenBlockEditException> {
        record(metcons = listOf(MetconResult(1, 4, 0, null, false)))
          .copy(plan = plan)
          .requirePlanReplacement(retyped(plan, 1))
      }

    assertEquals(1, error.blockIndex)
  }

  @Test
  fun `plan replacement rejects removal and reorder of a locked block`() {
    val plan = distinctPlan()
    val record = record(metcons = listOf(MetconResult(2, 4, 0, null, false))).copy(plan = plan)

    val removed =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(plan.copy(blocks = plan.blocks.take(2)))
      }
    val reordered =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(plan.copy(blocks = plan.blocks.reversed()))
      }

    assertEquals(2, removed.blockIndex)
    assertEquals(2, reordered.blockIndex)
  }

  @Test
  fun `a logged block is frozen as a whole`() {
    val plan = threeItemPlan()
    val record = record(logs = listOf(SetLog(0, 0, 0, 40.0, 5, null, true))).copy(plan = plan)
    val items = plan.blocks[0].items
    val withBlock = { updated: Block -> plan.copy(blocks = listOf(updated)) }
    val appended =
      withBlock(
        plan.blocks[0].copy(
          items = items + items[0].copy(exerciseId = "synthetic_appended"),
        ),
      )
    val redosed =
      withBlock(plan.blocks[0].copy(items = listOf(items[0], items[1].copy(reps = 12), items[2])))
    val retimed = withBlock(plan.blocks[0].copy(timer = plan.blocks[0].timer.copy(restSec = 90)))
    val noted = withBlock(plan.blocks[0].copy(note = "changed"))

    assertEquals(
      0,
      assertFailsWith<FrozenBlockEditException> {
          record.requirePlanReplacement(appended)
        }
        .blockIndex,
    )
    assertEquals(
      0,
      assertFailsWith<FrozenBlockEditException> {
          record.requirePlanReplacement(redosed)
        }
        .blockIndex,
    )
    assertEquals(
      0,
      assertFailsWith<FrozenBlockEditException> {
          record.requirePlanReplacement(retimed)
        }
        .blockIndex,
    )
    assertEquals(
      0,
      assertFailsWith<FrozenBlockEditException> {
          record.requirePlanReplacement(noted)
        }
        .blockIndex,
    )
    assertFalse(record.acceptsRework(appended))
  }

  @Test
  fun `plan replacement and rework may edit unlocked blocks`() {
    val plan = distinctPlan()
    val record = record(logs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true))).copy(plan = plan)
    val after =
      plan.copy(
        blocks =
          plan.blocks.mapIndexed { index, block ->
            if (index == 2) {
              block.copy(
                note = "edited",
                items = block.items + block.items[0].copy(exerciseId = "synthetic_extra"),
              )
            } else block
          },
      )

    record.requirePlanReplacement(after)
    assertTrue(record.acceptsRework(after))
  }

  @Test
  fun `reordering same type blocks with the same logged positions is rejected`() {
    val plan = planWith("first", "second")
    val record = record(logs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true))).copy(plan = plan)

    val error =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(plan.copy(blocks = plan.blocks.reversed()))
      }

    assertEquals(1, error.blockIndex)
  }

  @Test
  fun `reordering or removing a same type block with a logged set is rejected`() {
    val plan = sameTypePlan()
    val record = record(logs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true))).copy(plan = plan)

    val reordered =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(plan.copy(blocks = plan.blocks.reversed()))
      }
    val removed =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(plan.copy(blocks = plan.blocks.take(1)))
      }

    assertEquals(1, reordered.blockIndex)
    assertEquals(1, removed.blockIndex)
  }

  @Test
  fun `a logged position keeps its exercise and recorded set count`() {
    val plan = threeItemPlan()
    val record = record(logs = listOf(SetLog(0, 1, 2, 40.0, 5, null, true))).copy(plan = plan)
    val items = plan.blocks[0].items
    val withBlock = { updated: List<Item> ->
      plan.copy(blocks = listOf(plan.blocks[0].copy(items = updated)))
    }

    val removed =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(withBlock(listOf(items[0], items[2])))
      }
    val retyped =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(
          withBlock(listOf(items[0], items[1].copy(exerciseId = "synthetic_changed"), items[2])),
        )
      }
    val shortened =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(
          withBlock(listOf(items[0], items[1].copy(sets = 2), items[2])),
        )
      }
    val redosed =
      assertFailsWith<FrozenBlockEditException> {
        record.requirePlanReplacement(
          withBlock(listOf(items[0], items[1].copy(reps = 6), items[2])),
        )
      }

    assertEquals(0, removed.blockIndex)
    assertEquals(0, retyped.blockIndex)
    assertEquals(0, shortened.blockIndex)
    assertEquals(0, redosed.blockIndex)
  }

  @Test
  fun `a completed block keeps its items`() {
    val plan = threeItemPlan()
    val record = record(completed = setOf(0)).copy(plan = plan)
    val items = plan.blocks[0].items
    val edited =
      plan.copy(
        blocks =
          listOf(plan.blocks[0].copy(items = listOf(items[0].copy(reps = 8), items[1], items[2]))),
      )

    assertEquals(
      0,
      assertFailsWith<FrozenBlockEditException> {
          record.requirePlanReplacement(edited)
        }
        .blockIndex,
    )
  }

  @Test
  fun `a metcon result freezes the block timer`() {
    val plan = distinctPlan()
    val record = record(metcons = listOf(MetconResult(2, 4, 0, null, false))).copy(plan = plan)
    val edited =
      plan.copy(
        blocks =
          plan.blocks.mapIndexed { index, block ->
            if (index == 2) block.copy(timer = block.timer.copy(durationSec = 300)) else block
          },
      )

    assertEquals(
      2,
      assertFailsWith<FrozenBlockEditException> {
          record.requirePlanReplacement(edited)
        }
        .blockIndex,
    )
  }
}
