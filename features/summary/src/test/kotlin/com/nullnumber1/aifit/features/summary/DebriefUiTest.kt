package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.ui.label.labelRes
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
  fun `review titles use resolved names and localized format labels`() {
    val rows = buildReviewRows(plan, DebriefFacts(), mapOf("Barbell_Squat" to "Присед со штангой"))

    assertEquals(ReviewTitle.Text("Присед со штангой"), rows.first().title)
    val scoreTitle = rows.last().title
    assertTrue(scoreTitle is ReviewTitle.Resource)
    assertEquals(BlockFormat.Amrap.labelRes(), scoreTitle.res)
    assertEquals(5, rows.last().plan.rounds)
    assertEquals(300, rows.last().plan.timeSec)
  }

  @Test
  fun `a missing catalog name falls back to a label instead of a raw id`() {
    val rows = buildReviewRows(plan, DebriefFacts(), emptyMap())

    assertEquals(
      ReviewTitle.Resource(R.string.summary_debrief_exercise_unknown),
      rows.first().title,
    )
  }
}
