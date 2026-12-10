package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Queries behind `ProfileRepository` (#59): one row with id [ProfileEntity.ID]. */
@Dao
interface ProfileDao {
  /** `observe`: null until saved. */
  @Query("SELECT * FROM profile WHERE id = ${ProfileEntity.ID}") fun observe(): Flow<ProfileEntity?>

  /** `get`. */
  @Query("SELECT * FROM profile WHERE id = ${ProfileEntity.ID}") suspend fun get(): ProfileEntity?

  /** `save`: overwrites the single row. */
  @Upsert suspend fun upsert(profile: ProfileEntity)
}
