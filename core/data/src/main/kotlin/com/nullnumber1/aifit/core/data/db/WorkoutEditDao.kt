package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Insert

/** Edits of `WorkoutRepository` (#57); read back through [WorkoutDao.get]. */
@Dao
interface WorkoutEditDao {
  /** `applyEdit`, `replaceAll`. */
  @Insert suspend fun insert(edit: WorkoutEditEntity)
}
