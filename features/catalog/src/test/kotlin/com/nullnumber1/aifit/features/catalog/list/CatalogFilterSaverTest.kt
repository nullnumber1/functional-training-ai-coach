package com.nullnumber1.aifit.features.catalog.list

import androidx.compose.runtime.saveable.SaverScope
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.MovementPattern
import kotlin.test.assertEquals
import org.junit.Test

/** What the saved state holds of the catalog filter (#712). */
class CatalogFilterSaverTest {

  @Test
  fun `the text, the patterns and the equipment come back`() {
    val filter =
      CatalogFilter(
        "press",
        setOf(MovementPattern.PushVertical, MovementPattern.Squat),
        setOf(Equipment.Dumbbell),
      )

    assertEquals(filter, restore(save(filter)))
    assertEquals(CatalogFilter(), restore(save(CatalogFilter())))
  }

  @Test
  fun `enum values are saved by name`() {
    assertEquals(
      listOf("press", listOf("Squat"), listOf("Dumbbell")),
      save(CatalogFilter("press", setOf(MovementPattern.Squat), setOf(Equipment.Dumbbell))),
    )
  }

  @Test
  fun `an unknown name is ignored and the rest is restored`() {
    val saved = listOf("press", listOf("Gone", "Squat"), listOf("Dumbbell", "Gone"))

    assertEquals(
      CatalogFilter("press", setOf(MovementPattern.Squat), setOf(Equipment.Dumbbell)),
      restore(saved),
    )
  }

  @Test
  fun `a value of another shape restores an empty filter`() {
    assertEquals(CatalogFilter(), restore("press"))
    assertEquals(CatalogFilter(), restore(listOf(1, "Squat")))
  }

  @Test
  fun `only the saved text is cut`() {
    val filter = CatalogFilter("a".repeat(FREE_TEXT_MAX_LENGTH + 1))

    assertEquals("a".repeat(FREE_TEXT_MAX_LENGTH), restore(save(filter)).query)
  }

  private fun save(filter: CatalogFilter): Any =
    checkNotNull(with(CatalogFilter.Saver) { SaverScope { true }.save(filter) })

  private fun restore(saved: Any): CatalogFilter = checkNotNull(CatalogFilter.Saver.restore(saved))
}
