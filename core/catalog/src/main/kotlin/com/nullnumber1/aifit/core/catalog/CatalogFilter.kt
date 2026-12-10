package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import java.util.Locale

/**
 * An exercise is usable when all of its equipment is available. Bodyweight never needs inventory;
 * missing, unverified or unlisted equipment makes the exercise unusable.
 */
fun Exercise.available(equipmentStatus: Map<Equipment, EquipmentStatus>): Boolean =
  equipment.all { item ->
    item == Equipment.Bodyweight || equipmentStatus[item] == EquipmentStatus.Available
  }

/** Keeps only the exercises that can be performed with the given inventory. */
fun List<Exercise>.available(equipmentStatus: Map<Equipment, EquipmentStatus>): List<Exercise> =
  filter {
    it.available(equipmentStatus)
  }

/** Case and `ё` insensitive key shared by the English and Russian catalog names. */
fun searchKey(value: String): String = value.lowercase(Locale.ROOT).replace('ё', 'е')
