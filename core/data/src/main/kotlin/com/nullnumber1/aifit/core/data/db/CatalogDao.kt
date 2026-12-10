package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Queries behind the custom part of `CatalogRepository` (#58). */
@Dao
interface CatalogDao {
  /**
   * `observeAll`: custom exercises; merging with assets and sorting is the repository's job. The
   * secondary id keeps the order deterministic for imports, which share one `created_at` value.
   */
  @Query("SELECT * FROM custom_exercise ORDER BY created_at ASC, id ASC")
  fun observeCustom(): Flow<List<CustomExerciseEntity>>

  /** `all`, `custom` (export); ties on `created_at` are broken by id. */
  @Query("SELECT * FROM custom_exercise ORDER BY created_at ASC, id ASC")
  suspend fun custom(): List<CustomExerciseEntity>

  /** `addCustom`: ids already taken by custom exercises, for collision suffixes. */
  @Query("SELECT id FROM custom_exercise") suspend fun ids(): List<String>

  /** `addCustom`, `replaceCustom`. */
  @Insert suspend fun insert(exercises: List<CustomExerciseEntity>)

  /** `replaceCustom` (import, F15): the swap is atomic, a failed insert keeps the old catalog. */
  @Transaction
  suspend fun replaceAll(exercises: List<CustomExerciseEntity>) {
    deleteAll()
    insert(exercises)
  }

  @Query("DELETE FROM custom_exercise") suspend fun deleteAll()
}
