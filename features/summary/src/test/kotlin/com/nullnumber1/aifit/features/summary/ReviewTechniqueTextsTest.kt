package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import kotlin.test.assertEquals
import org.junit.Test

/** Which catalog text a block sheet gets for each stored position (#627). */
class ReviewTechniqueTextsTest {
  private val treadmill = TechniqueContent("Treadmill run", emptyList(), listOf("Start slowly"))
  private val texts =
    ReviewTechniqueTexts(
      names = mapOf("treadmill_run" to "Treadmill run", "Running_Treadmill" to "Treadmill run"),
      techniques = mapOf("treadmill_run" to treadmill),
    )

  @Test
  fun `a merged id opens the technique of the kept exercise`() {
    assertEquals(treadmill, techniqueOf(item("Running_Treadmill")))
  }

  @Test
  fun `a proposed exercise keeps its own name`() {
    val sled = NewExercise("Sled push", MovementPattern.Locomotion, emptyList(), "Synthetic sled")

    assertEquals("Sled push", techniqueOf(item(null, sled)).name)
  }

  @Test
  fun `an id outside the catalog has no name of its own`() {
    assertEquals("", techniqueOf(item("ghost_lift")).name)
  }

  private fun techniqueOf(item: Item): TechniqueContent =
    texts
      .blockSheets(
        listOf(
          Block(
            BlockKind.Strength,
            BlockFormat.Sets,
            TimerSpec(null, null, null, null, null, null),
            listOf(item),
            null,
          ),
        ),
      )
      .single()
      .exercises
      .single()
      .technique

  private fun item(id: String?, proposed: NewExercise? = null) =
    Item(id, proposed, 3, 8, null, null, null, null, null, null)
}
