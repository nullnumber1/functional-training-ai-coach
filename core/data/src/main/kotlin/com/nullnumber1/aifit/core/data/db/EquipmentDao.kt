package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Queries behind `EquipmentRepository` (#58). Missing rows mean the default inventory. */
@Dao
interface EquipmentDao {
  /** `observe`. */
  @Query("SELECT * FROM equipment_status") fun observe(): Flow<List<EquipmentStatusEntity>>

  /** `current`. */
  @Query("SELECT * FROM equipment_status") suspend fun all(): List<EquipmentStatusEntity>

  /** `setStatus`, `replaceAll`. */
  @Upsert suspend fun upsert(statuses: List<EquipmentStatusEntity>)

  /** `replaceAll` (import, F15): overrides are swapped in one transaction. */
  @Transaction
  suspend fun replaceAll(statuses: List<EquipmentStatusEntity>) {
    deleteAll()
    upsert(statuses)
  }

  @Query("DELETE FROM equipment_status") suspend fun deleteAll()
}
