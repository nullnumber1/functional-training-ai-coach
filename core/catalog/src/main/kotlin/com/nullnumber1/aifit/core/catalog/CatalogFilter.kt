package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import java.util.Locale

/**
 * An exercise is usable when every item of any one of its equipment options is available. A flat
 * entry has one option; an empty option needs no equipment. Bodyweight never needs inventory;
 * missing, unverified or unlisted equipment makes an option unusable.
 */
fun Exercise.available(equipmentStatus: Map<Equipment, EquipmentStatus>): Boolean =
  equipmentOptions
    .ifEmpty { listOf(equipment) }
    .any { option ->
      option.all { item ->
        item == Equipment.Bodyweight || equipmentStatus[item] == EquipmentStatus.Available
      }
    }

/** Keeps only the exercises that can be performed with the given inventory. */
fun List<Exercise>.available(equipmentStatus: Map<Equipment, EquipmentStatus>): List<Exercise> =
  filter {
    it.available(equipmentStatus)
  }

/** Case and `ё` insensitive key shared by the English and Russian catalog names. */
fun searchKey(value: String): String = value.lowercase(Locale.ROOT).replace('ё', 'е')
