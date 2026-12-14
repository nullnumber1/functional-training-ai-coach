package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nullnumber1.aifit.core.model.EquipmentRef
import kotlinx.coroutines.flow.Flow

/** Queries behind the place, equipment-pool and carried-equipment repositories (F2, F17). */
@Dao interface PlaceDao : PlaceRows

/** Creation-order allocation is separate from the row and item queries. */
interface PlaceCreation {
  /**
   * Next monotonic creation ordinal; a deleted place never reuses the ordinal of a surviving one.
   */
  @Query("SELECT COALESCE(MAX(`created_order`), -1) + 1 FROM `place`")
  suspend fun nextCreatedOrder(): Long
}

interface PlaceRows : PlaceItems, PlaceCreation {
  @Query("SELECT * FROM `place` ORDER BY `created_order`, `id`")
  fun observeAll(): Flow<List<PlaceEntity>>

  @Query("SELECT * FROM `place` ORDER BY `created_order`, `id`")
  suspend fun all(): List<PlaceEntity>

  @Query("SELECT * FROM `place` WHERE `id` = :id") suspend fun get(id: String): PlaceEntity?

  @Query("SELECT * FROM `place` WHERE `type` = 'gym' ORDER BY `created_order`, `id` LIMIT 1")
  fun observeFirstGym(): Flow<PlaceEntity?>

  @Query("SELECT * FROM `place` WHERE `type` = 'gym' ORDER BY `created_order`, `id` LIMIT 1")
  suspend fun firstGym(): PlaceEntity?

  @Query("SELECT COUNT(*) FROM `place`") suspend fun count(): Int

  @Upsert suspend fun upsert(place: PlaceEntity)

  @Query("UPDATE `workout` SET `place_id` = NULL WHERE `place_id` = :placeId")
  suspend fun clearWorkoutPlace(placeId: String)

  @Query("DELETE FROM `place` WHERE `id` = :id") suspend fun delete(id: String)

  /**
   * F17: the last-place check and all writes share one transaction; a workout never keeps a
   * reference to a place that has been removed.
   */
  @Transaction
  suspend fun deleteWithWorkouts(id: String) {
    check(count() > 1) { "At least one place must remain" }
    check(get(id) != null) { "Unknown place: $id" }
    clearWorkoutPlace(id)
    deleteItems(id)
    delete(id)
  }

  /** Replaces the place and its whole inventory in one transaction. */
  @Transaction
  suspend fun replace(place: PlaceEntity, items: List<PlaceEquipmentEntity>) {
    upsert(place)
    deleteItems(place.id)
    if (items.isNotEmpty()) upsertItems(items)
  }
}

interface PlaceItems {
  @Query("SELECT * FROM `place_equipment` ORDER BY `place_id`, `equipment_ref`")
  fun observeItems(): Flow<List<PlaceEquipmentEntity>>

  @Query("SELECT * FROM `place_equipment` WHERE `place_id` = :placeId")
  suspend fun items(placeId: String): List<PlaceEquipmentEntity>

  @Upsert suspend fun upsertItems(items: List<PlaceEquipmentEntity>)

  @Upsert suspend fun upsertItem(item: PlaceEquipmentEntity)

  @Query(
    "DELETE FROM `place_equipment` WHERE `place_id` = :placeId AND `equipment_ref` = :ref",
  )
  suspend fun deleteItem(placeId: String, ref: EquipmentRef)

  @Query("DELETE FROM `place_equipment` WHERE `place_id` = :placeId")
  suspend fun deleteItems(placeId: String)
}

@Dao
interface CustomEquipmentDao {
  /** Insertion order, so custom items keep their creation order in the shared equipment pool. */
  @Query("SELECT * FROM `custom_equipment` ORDER BY `rowid`")
  fun observe(): Flow<List<CustomEquipmentEntity>>

  @Query("SELECT * FROM `custom_equipment` ORDER BY `rowid`")
  suspend fun all(): List<CustomEquipmentEntity>

  @Upsert suspend fun upsert(item: CustomEquipmentEntity)

  /** An import replaces the whole custom pool, including items no longer in the file. */
  @Query("DELETE FROM `custom_equipment`") suspend fun deleteAll()
}

@Dao
interface CarriedEquipmentDao {
  @Query("SELECT * FROM `carried_equipment` ORDER BY `equipment_ref`")
  fun observe(): Flow<List<CarriedEquipmentEntity>>

  @Query("SELECT * FROM `carried_equipment` ORDER BY `equipment_ref`")
  suspend fun all(): List<CarriedEquipmentEntity>

  @Upsert suspend fun upsert(item: CarriedEquipmentEntity)

  @Query("DELETE FROM `carried_equipment` WHERE `equipment_ref` = :ref")
  suspend fun delete(ref: String)

  /** An import replaces the whole selection in one transaction. */
  @Transaction
  suspend fun replaceAll(refs: List<CarriedEquipmentEntity>) {
    deleteAll()
    if (refs.isNotEmpty()) upsertAll(refs)
  }

  @Query("DELETE FROM `carried_equipment`") suspend fun deleteAll()

  @Upsert suspend fun upsertAll(items: List<CarriedEquipmentEntity>)
}
