package com.nullnumber1.aifit.core.ai.usecase.reworktest

import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.catalog
import com.nullnumber1.aifit.core.ai.usecase.lockedBlocksError
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private fun Block.withExercise(id: String) = copy(items = items.map { it.copy(exerciseId = id) })

/** [samplePlan] with block 0 on [exerciseId], as a manual edit from the full catalog leaves it. */
private fun planOpeningWith(exerciseId: String): WorkoutPlan {
  val base = samplePlan()
  return base.withBlocks(base.blocks[0].withExercise(exerciseId), base.blocks[1], base.blocks[2])
}

/** A valid rework of the open block 1; the other blocks stay as they are. */
private fun WorkoutPlan.withLighterStrength() =
  withBlocks(blocks[0], block(BlockKind.Strength, BlockFormat.Sets, reps = 5), blocks[2])

/**
 * Completed blocks are history: a rework returns them as they are, outside the generation rules.
 */
class ReworkLockedBlockRulesTest {
  @Test
  fun `a completed block with an exercise missing at the place does not fail the rework`() =
    runTest {
      // The catalog knows excluded_lift, but its rower is missing at the place.
      val original = planOpeningWith("excluded_lift")
      val reworked = original.withLighterStrength()
      val env =
        Env(
          record = stored(plan = original, completed = setOf(0)),
          answers = List(3) { answer(planJson(reworked)) },
        )

      assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "lighter"))

      assertEquals(1, env.client.calls.size)
      assertEquals(reworked, env.edits.single().second.after)
    }

  @Test
  fun `a completed partner block does not fail the rework of a solo check-in`() = runTest {
    val original = planOpeningWith("partner_lift")
    val reworked = original.withLighterStrength()
    val partnerLift =
      Exercise(
        ExerciseId("partner_lift"),
        "Partner Lift",
        MovementPattern.Hinge,
        listOf(Equipment.Barbell),
        requiresPartner = true,
      )
    val env =
      Env(
        record = stored(plan = original, completed = setOf(0)),
        exercises = catalog + partnerLift,
        answers = List(3) { answer(planJson(reworked)) },
      )

    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "lighter"))

    assertEquals(1, env.client.calls.size)
    assertEquals(reworked, env.edits.single().second.after)
  }

  @Test
  fun `an unavailable exercise in an open block is still rejected`() = runTest {
    val original = planOpeningWith("excluded_lift")
    val invalid =
      original.withBlocks(
        original.blocks[0],
        original.blocks[1].withExercise("excluded_lift"),
        original.blocks[2],
      )
    val env =
      Env(
        record = stored(plan = original, completed = setOf(0)),
        answers = List(3) { answer(planJson(invalid)) },
      )

    val outcome = env.reworker.rework(ID, "row instead")

    assertTrue(outcome is ReworkOutcome.Failed, "$outcome")
    assertEquals(AiFailureKind.InvalidAnswer, outcome.kind)
    // Only the open block is reported: the model cannot fix the completed one.
    assertEquals(
      listOf("blocks[1].items[0]: unknown exerciseId 'excluded_lift'"),
      outcome.errors,
    )
    assertEquals(3, env.client.calls.size)
    assertTrue(env.edits.isEmpty())
  }

  @Test
  fun `a changed or shifted completed block with an unavailable exercise is still rejected`() =
    runTest {
      val original = planOpeningWith("excluded_lift")
      val changed =
        original.withBlocks(
          original.blocks[0].copy(note = "edited"),
          original.blocks[1],
          original.blocks[2],
        )
      val shifted =
        original.withBlocks(
          block(BlockKind.Warmup, BlockFormat.Flow),
          *original.blocks.toTypedArray(),
        )
      listOf(changed, shifted).forEach { rejected ->
        val env =
          Env(
            record = stored(plan = original, completed = setOf(0)),
            answers = List(3) { answer(planJson(rejected)) },
          )
        val outcome = env.reworker.rework(ID, "change the warm-up")
        assertTrue(outcome is ReworkOutcome.Failed, "$outcome")
        assertEquals(AiFailureKind.InvalidAnswer, outcome.kind)
        assertTrue(lockedBlocksError(setOf(0)) in outcome.errors, "${outcome.errors}")
        assertEquals(3, env.client.calls.size)
        assertTrue(env.edits.isEmpty())
      }
    }
}
