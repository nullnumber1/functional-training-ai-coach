package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DebriefUiTest {
  private val plan =
    WorkoutPlan(
      "Synthetic session",
      "Synthetic rationale.",
      40,
      listOf(
        Block(
          BlockKind.Strength,
          BlockFormat.Sets,
          TimerSpec(null, null, null, null, null, null),
          listOf(Item("Barbell_Squat", null, 1, 8, null, null, null, null, null, null)),
          null,
        ),
        Block(
          BlockKind.Metcon,
          BlockFormat.Amrap,
          TimerSpec(300, null, null, null, null, 5),
          emptyList(),
          null,
        ),
      ),
    )

  @Test
  fun `a catalog item keeps its id in the title and a score uses a localized label`() {
    val rows = buildReviewRows(plan, DebriefFacts(), mapOf("Barbell_Squat" to "Squat"))

    assertEquals(ReviewTitle.Catalog("Barbell_Squat"), rows.first().title)
    val scoreTitle = rows.last().title
    assertTrue(scoreTitle is ReviewTitle.Resource)
    assertEquals(BlockFormat.Amrap.labelRes(), scoreTitle.res)
    assertEquals(5, rows.last().plan.rounds)
    assertEquals(300, rows.last().plan.timeSec)
  }

  @Test
  fun `a catalog id survives a missing name instead of storing a resolved string`() {
    val rows = buildReviewRows(plan, DebriefFacts(), emptyMap())

    assertEquals(ReviewTitle.Catalog("Barbell_Squat"), rows.first().title)
  }

  @Test
  fun `a proposed exercise keeps its free text and an unnamed item keeps a resource`() {
    val proposed =
      Item(
        null,
        NewExercise("Burpee", MovementPattern.Cardio, emptyList(), ""),
        1,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
      )
    val unnamed = proposed.copy(newExercise = null)
    val withBoth = plan.copy(blocks = plan.blocks.copyWith(proposed).copyWith(unnamed))
    val rows = buildReviewRows(withBoth, DebriefFacts())

    assertEquals(ReviewTitle.Text("Burpee"), rows[1].title)
    assertEquals(ReviewTitle.Resource(R.string.summary_debrief_exercise_unknown), rows[2].title)
  }

  @Test
  fun `review rows resolve a catalog technique and a proposed exercise note`() {
    val catalogTechnique =
      TechniqueContent("Squat", listOf("squat.png"), listOf("Brace your core."))
    val proposed =
      Item(
        null,
        NewExercise("Burpee", MovementPattern.Cardio, emptyList(), "Coach note"),
        2,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
      )
    val withProposal = plan.copy(blocks = plan.blocks.copyWith(proposed))

    val rows =
      buildReviewRows(
        withProposal,
        DebriefFacts(),
        mapOf("Barbell_Squat" to "Squat"),
        mapOf("Barbell_Squat" to catalogTechnique),
      )

    assertEquals(catalogTechnique, rows[0].technique)
    assertEquals(TechniqueContent("Burpee", emptyList(), emptyList()), rows[1].technique)
    assertEquals("Coach note", rows[1].note)
    assertEquals(null, rows.last().technique)
  }

  private fun List<Block>.copyWith(proposed: Item): List<Block> = mapIndexed { index, block ->
    if (index == 0) block.copy(items = block.items + proposed) else block
  }

  @Test
  fun `a recorded run has no weight cell and a loaded carry keeps it`() {
    fun weightCell(exerciseId: String, distanceM: Int?): Boolean {
      val item = Item(exerciseId, null, 1, null, null, distanceM, null, null, null, null)
      val blocks = listOf(plan.blocks.first().copy(items = listOf(item)))
      val facts = DebriefFacts(setLogs = listOf(SetLog(0, 0, 0, null, null, 1_500, true, 5_000.0)))
      return buildReviewRows(plan.copy(blocks = blocks), facts).single().editableKg
    }

    assertEquals(false, weightCell("outdoor_run", distanceM = null))
    assertEquals(false, weightCell("outdoor_run", distanceM = 5_000))
    assertEquals(true, weightCell("farmers_carry", distanceM = 40))
  }

  @Test
  fun `review groups use plan position instead of a repeated exercise name`() {
    assertEquals("s:0:0", reviewGroupKey("s:0:0:0"))
    assertEquals("s:0:0", reviewGroupKey("s:0:0:1"))
    assertEquals("s:0:1", reviewGroupKey("s:0:1:0"))
    assertEquals("b:1", reviewGroupKey("b:1"))
  }
}
