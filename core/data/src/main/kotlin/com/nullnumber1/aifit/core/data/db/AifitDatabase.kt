package com.nullnumber1.aifit.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The app database. The schema of every version is exported to `core/data/schemas/` and committed.
 * A schema change bumps [version][Database.version], adds its migration to [MIGRATIONS] and a case
 * to `AifitDatabaseMigrationTest`.
 */
@Database(
  entities =
    [
      WorkoutEntity::class,
      WorkoutEditEntity::class,
      SetLogEntity::class,
      MetconResultEntity::class,
      FeedbackEntity::class,
      CustomExerciseEntity::class,
      EquipmentStatusEntity::class,
      ProfileEntity::class,
      CoachJournalEntity::class,
    ],
  version = AifitDatabase.VERSION,
  exportSchema = true,
)
@TypeConverters(TimeConverters::class, EnumConverters::class, JsonConverters::class)
abstract class AifitDatabase : RoomDatabase() {
  abstract fun workoutDao(): WorkoutDao

  abstract fun workoutLogDao(): WorkoutLogDao

  abstract fun workoutEditDao(): WorkoutEditDao

  abstract fun catalogDao(): CatalogDao

  abstract fun equipmentDao(): EquipmentDao

  abstract fun profileDao(): ProfileDao

  abstract fun coachJournalDao(): CoachJournalDao

  companion object {
    const val VERSION = 2
    const val NAME = "aifit.db"

    /** Workouts saved before v2 have no measured start; the new column stays null for them. */
    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `workout` ADD COLUMN `started_at` INTEGER")
        }
      }

    /** Every migration, oldest first; the builder must add all of them. */
    val MIGRATIONS: List<Migration> = listOf(MIGRATION_1_2)
  }
}
