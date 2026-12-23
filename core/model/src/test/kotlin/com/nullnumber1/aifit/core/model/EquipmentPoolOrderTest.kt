package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class EquipmentPoolOrderTest {
  private val barbell = EquipmentRef.BuiltIn(Equipment.Barbell)
  private val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
  private val sandbag = EquipmentRef.Custom("sandbag")
  private val axle = EquipmentRef.Custom("axle")

  // Neither the alphabet nor the kind of an item gives this order.
  private val pool = listOf(kettlebell, sandbag, barbell, axle)

  @Test
  fun `items come back in the order of the pool`() {
    assertEquals(
      listOf(kettlebell, sandbag, barbell, axle),
      listOf(axle, barbell, sandbag, kettlebell).inPoolOrder(pool),
    )
  }

  @Test
  fun `items outside the pool come last in their own order`() {
    val tire = EquipmentRef.Custom("tire")
    val club = EquipmentRef.Custom("club")

    assertEquals(
      listOf(kettlebell, axle, tire, club),
      listOf(tire, axle, club, kettlebell).inPoolOrder(pool),
    )
  }

  @Test
  fun `an empty pool changes nothing`() {
    assertEquals(
      listOf(sandbag, kettlebell, axle, barbell),
      listOf(sandbag, kettlebell, axle, barbell).inPoolOrder(emptyList()),
    )
  }
}
