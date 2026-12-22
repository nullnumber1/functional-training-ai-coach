package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class EquipmentRefTest {

  @Test
  fun `fromText accepts builtin and custom references`() {
    assertEquals(EquipmentRef.BuiltIn(Equipment.Barbell), EquipmentRef.fromText("builtin:barbell"))
    assertEquals(
      EquipmentRef.Custom("outdoor_press"),
      EquipmentRef.fromText("custom:outdoor_press"),
    )
    assertEquals("builtin:barbell", EquipmentRef.BuiltIn(Equipment.Barbell).asText())
    assertEquals("custom:outdoor_press", EquipmentRef.Custom("outdoor_press").asText())
  }

  @Test
  fun `fromText rejects a separator at position zero`() {
    val failure = assertFailsWith<IllegalArgumentException> { EquipmentRef.fromText(":x") }

    assertEquals("Invalid equipment reference: :x", failure.message)
    val empty = assertFailsWith<IllegalArgumentException> { EquipmentRef.fromText("") }
    assertTrue(empty.message.orEmpty().startsWith("Invalid equipment reference"))
  }
}
