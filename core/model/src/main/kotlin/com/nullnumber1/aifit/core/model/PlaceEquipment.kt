package com.nullnumber1.aifit.core.model

/**
 * Availability of the built-in items at a place, keyed by [Equipment] instead of [EquipmentRef].
 * Custom items are ignored here: they are not equipment options for a catalog exercise and only
 * appear by name in the prompt context. A carried built-in is forced to Available so a portable
 * item works even when the place does not list it or marks it as not checked.
 */
fun placeInventory(
  inventory: Map<EquipmentRef, EquipmentStatus>,
  carried: Set<EquipmentRef> = emptySet(),
): Map<Equipment, EquipmentStatus> = buildMap {
  inventory.forEach { (ref, status) ->
    if (ref is EquipmentRef.BuiltIn) put(ref.equipment, status)
  }
  carried.forEach { ref ->
    if (ref is EquipmentRef.BuiltIn) put(ref.equipment, EquipmentStatus.Available)
  }
}

/**
 * Built-in equipment marked Available at a place, plus carried built-ins. Bodyweight is implied.
 */
fun availableEquipmentAt(
  inventory: Map<EquipmentRef, EquipmentStatus>,
  carried: Set<EquipmentRef> = emptySet(),
): Set<Equipment> =
  placeInventory(inventory, carried).filterValues { it == EquipmentStatus.Available }.keys
