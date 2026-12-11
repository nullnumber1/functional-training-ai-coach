package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.data.db.CustomEquipmentDao
import com.nullnumber1.aifit.core.data.db.CustomEquipmentEntity
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Bundled items plus user-defined ones (F2). Bodyweight is not an item. */
interface EquipmentPoolRepository {
  fun observe(): Flow<List<EquipmentRef>>

  suspend fun all(): List<EquipmentRef>

  suspend fun custom(): List<CustomEquipment>

  /** Adds an item named by the user and returns it with a stable id. */
  suspend fun add(name: String): CustomEquipment
}

class RoomEquipmentPoolRepository(private val dao: CustomEquipmentDao) : EquipmentPoolRepository {
  override fun observe(): Flow<List<EquipmentRef>> =
    dao.observe().map { rows ->
      builtIns() + rows.map { EquipmentRef.Custom(it.id) }
    }

  override suspend fun all(): List<EquipmentRef> =
    builtIns() + dao.all().map { EquipmentRef.Custom(it.id) }

  override suspend fun custom(): List<CustomEquipment> =
    dao.all().map { CustomEquipment(it.id, it.name) }

  override suspend fun add(name: String): CustomEquipment {
    require(name.isNotBlank()) { "Custom equipment name must not be blank" }
    val item =
      CustomEquipment(CustomEquipmentIds.unique(name, dao.all().map { it.id }.toSet()), name)
    dao.upsert(CustomEquipmentEntity(item.id, item.name))
    return item
  }

  private fun builtIns(): List<EquipmentRef> =
    Equipment.entries.filter { it != Equipment.Bodyweight }.map(EquipmentRef::BuiltIn)
}

/** Stable slugs from the name, with a suffix when the same name is added twice. */
internal object CustomEquipmentIds {
  private const val FALLBACK = "item"
  private val NOT_SLUG = Regex("[^a-z0-9]+")

  fun unique(name: String, taken: Set<String>): String {
    val base = name.lowercase(Locale.ROOT).replace(NOT_SLUG, "_").trim('_').ifEmpty { FALLBACK }
    var candidate = base
    var suffix = 2
    while (candidate in taken) {
      candidate = "${base}_$suffix"
      suffix++
    }
    return candidate
  }
}
