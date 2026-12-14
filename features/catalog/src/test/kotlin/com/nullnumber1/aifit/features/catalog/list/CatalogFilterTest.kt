package com.nullnumber1.aifit.features.catalog.list

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogFilterTest {

  private fun row(
    id: String,
    name: String,
    pattern: MovementPattern,
    vararg equipment: Equipment,
    available: Boolean = true,
  ) = ExerciseRowUi(id, name, pattern, equipment.toList(), false, available)

  private val squat = row("squat", "Back Squat", MovementPattern.Squat, Equipment.Barbell)
  private val goblet = row("goblet", "Goblet Squat", MovementPattern.Squat, Equipment.Dumbbell)
  private val dip =
    row("dip", "Ring Dip", MovementPattern.PushVertical, Equipment.Rings, available = false)
  private val mobility = row("mobility", "Hip stretch", MovementPattern.Mobility)
  private val rows = listOf(squat, goblet, dip, mobility)

  @Test
  fun `empty filter keeps every row in order`() {
    assertEquals(rows, applyFilter(rows, CatalogFilter()))
  }

  @Test
  fun `query is a case-insensitive substring`() {
    assertEquals(listOf(squat, goblet), applyFilter(rows, CatalogFilter(query = "SQUAT")))
    assertEquals(listOf(mobility), applyFilter(rows, CatalogFilter(query = "p str")))
    assertEquals(emptyList(), applyFilter(rows, CatalogFilter(query = "squats")))
  }

  @Test
  fun `empty patterns mean all and selected ones combine`() {
    assertEquals(rows, applyFilter(rows, CatalogFilter(patterns = emptySet())))
    assertEquals(
      listOf(squat, goblet),
      applyFilter(rows, CatalogFilter(patterns = setOf(MovementPattern.Squat))),
    )
    assertEquals(
      listOf(squat, goblet, dip),
      applyFilter(
        rows,
        CatalogFilter(patterns = setOf(MovementPattern.Squat, MovementPattern.PushVertical)),
      ),
    )
  }

  @Test
  fun `equipment filter keeps any intersection`() {
    assertEquals(
      listOf(squat),
      applyFilter(rows, CatalogFilter(equipment = setOf(Equipment.Barbell))),
    )
    assertEquals(
      listOf(squat, goblet),
      applyFilter(rows, CatalogFilter(equipment = setOf(Equipment.Barbell, Equipment.Dumbbell))),
    )
    assertEquals(emptyList(), applyFilter(rows, CatalogFilter(equipment = setOf(Equipment.Rower))))
  }

  @Test
  fun `query pattern and equipment are combined`() {
    assertEquals(
      listOf(goblet),
      applyFilter(
        rows,
        CatalogFilter(
          query = "goblet",
          patterns = setOf(MovementPattern.Squat),
          equipment = setOf(Equipment.Dumbbell),
        ),
      ),
    )
  }

  @Test
  fun `search finds Russian and English names ignoring case and yo`() {
    val thruster =
      row("thruster", "Трастеры", MovementPattern.Squat, Equipment.Barbell)
        .copy(nameEnglish = "Thruster")
    val hedgehog = row("hedgehog", "Ёжик", MovementPattern.Mobility).copy(nameEnglish = "Hedgehog")
    val localized = listOf(thruster, hedgehog)

    assertEquals(listOf(thruster), applyFilter(localized, CatalogFilter(query = "трастер")))
    assertEquals(listOf(thruster), applyFilter(localized, CatalogFilter(query = "Thruster")))
    assertEquals(listOf(hedgehog), applyFilter(localized, CatalogFilter(query = "ежик")))
    assertEquals(listOf(hedgehog), applyFilter(localized, CatalogFilter(query = "ЁЖ")))
  }

  @Test
  fun `search finds a normalised English name in either casing`() {
    val stretch =
      row("stretch", "Chest and Front of Shoulder Stretch", MovementPattern.Mobility)
        .copy(nameEnglish = "Chest and Front of Shoulder Stretch")
    val rows = listOf(stretch)

    assertEquals(listOf(stretch), applyFilter(rows, CatalogFilter(query = "chest and front")))
    assertEquals(listOf(stretch), applyFilter(rows, CatalogFilter(query = "Chest And Front")))
  }

  @Test
  fun `filtering keeps unavailable rows and custom rows`() {
    assertEquals(
      listOf(dip),
      applyFilter(rows, CatalogFilter(patterns = setOf(MovementPattern.PushVertical))),
    )
    assertEquals(listOf(mobility), applyFilter(rows, CatalogFilter(query = "hip")))
  }
}
