package com.nullnumber1.aifit.core.model.acceptance

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Acceptance of the text form of [EquipmentRef] (#618): the separator must not be first. */
class EquipmentRefTextAcceptanceTest {

  @Test
  fun `a builtin reference is parsed from its text form`() {
    assertEquals(EquipmentRef.BuiltIn(Equipment.Barbell), EquipmentRef.fromText("builtin:barbell"))
  }

  @Test
  fun `a custom reference is parsed from its text form`() {
    assertEquals(
      EquipmentRef.Custom("outdoor_press"),
      EquipmentRef.fromText("custom:outdoor_press"),
    )
  }

  @Test
  fun `a separator at position zero is rejected`() {
    assertFailsWith<IllegalArgumentException> { EquipmentRef.fromText(":x") }
  }

  @Test
  fun `text without a separator is rejected`() {
    assertFailsWith<IllegalArgumentException> { EquipmentRef.fromText("barbell") }
  }
}
