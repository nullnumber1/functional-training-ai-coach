package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class PlaceTest {

  private val json = Json

  @Test
  fun `new equipment uses snake case serial names`() {
    val added =
      listOf(
        Equipment.ParallelBars,
        Equipment.MonkeyBars,
        Equipment.LowBar,
        Equipment.Treadmill,
        Equipment.RunningRoute,
      )

    assertEquals(
      listOf("parallel_bars", "monkey_bars", "low_bar", "treadmill", "running_route"),
      added.map { Json.parseToJsonElement(json.encodeToString(it)).jsonPrimitive.content },
    )
  }

  @Test
  fun `equipment references round trip as text`() {
    val refs =
      listOf(
        EquipmentRef.BuiltIn(Equipment.Barbell),
        EquipmentRef.BuiltIn(Equipment.RunningRoute),
        EquipmentRef.Custom("outdoor_leg_press"),
      )

    assertEquals(
      listOf("builtin:barbell", "builtin:running_route", "custom:outdoor_leg_press"),
      refs.map(EquipmentRef::asText),
    )
    assertEquals(refs, refs.map { EquipmentRef.fromText(it.asText()) })
  }

  @Test
  fun `an unknown equipment reference is rejected`() {
    assertFailsWith<IllegalArgumentException> { EquipmentRef.fromText("unsupported:barbell") }
    assertFailsWith<IllegalArgumentException> { EquipmentRef.fromText("barbell") }
  }

  @Test
  fun `carried equipment and place survive checkin json round trip`() {
    val checkin =
      com.nullnumber1.aifit.core.model.history.Checkin(
        60,
        3,
        emptyList(),
        null,
        "home-1",
        setOf(
          EquipmentRef.BuiltIn(Equipment.Kettlebell),
          EquipmentRef.Custom("outdoor_leg_press"),
        ),
      )

    assertEquals(checkin, json.decodeFromString(json.encodeToString(checkin)))
    assertEquals(
      setOf(
        EquipmentRef.BuiltIn(Equipment.Kettlebell),
        EquipmentRef.Custom("outdoor_leg_press"),
      ),
      Json.parseToJsonElement(json.encodeToString(checkin))
        .jsonObject
        .getValue("carried")
        .jsonArray
        .map { EquipmentRef.fromText(it.jsonPrimitive.content) }
        .toSet(),
    )
  }

  @Test
  fun `suggestions follow the place type from the requirements`() {
    fun names(type: PlaceType) = suggestionsFor(type).map(EquipmentRef::asText)

    assertEquals(
      listOf(
        "builtin:barbell",
        "builtin:dumbbell",
        "builtin:kettlebell",
        "builtin:pull_up_bar",
        "builtin:rower",
      ),
      names(PlaceType.Gym),
    )
    assertEquals(
      listOf(
        "builtin:dumbbell",
        "builtin:kettlebell",
        "builtin:band",
        "builtin:pull_up_bar",
        "builtin:jump_rope",
      ),
      names(PlaceType.Home),
    )
    assertEquals(
      listOf(
        "builtin:running_route",
        "builtin:pull_up_bar",
        "builtin:parallel_bars",
        "builtin:band",
        "builtin:kettlebell",
      ),
      names(PlaceType.Outdoors),
    )
    assertEquals(
      listOf(
        "builtin:pull_up_bar",
        "builtin:parallel_bars",
        "builtin:monkey_bars",
        "builtin:low_bar",
        "builtin:bench",
      ),
      names(PlaceType.OutdoorPark),
    )
  }

  @Test
  fun `an inventory note keeps its text up to the cap and a blank is null`() {
    assertEquals("One 28 kg kettlebell", "One 28 kg kettlebell".inventoryNoteOrNull())
    assertNull("   ".inventoryNoteOrNull())
    assertNull((null as String?).inventoryNoteOrNull())
    assertEquals(
      INVENTORY_NOTE_MAX_LENGTH,
      "x".repeat(INVENTORY_NOTE_MAX_LENGTH + 1).inventoryNoteOrNull()!!.length,
    )
  }

  @Test
  fun `place keeps its inventory location and weather flag`() {
    val place =
      Place(
        id = "park-1",
        name = "Summer park",
        type = PlaceType.OutdoorPark,
        inventory = mapOf(EquipmentRef.BuiltIn(Equipment.LowBar) to EquipmentStatus.Available),
        location = GeoPoint(55.751244, 37.618423),
        weatherMatters = true,
      )

    assertEquals(place, json.decodeFromString(json.encodeToString(place)))
  }
}
