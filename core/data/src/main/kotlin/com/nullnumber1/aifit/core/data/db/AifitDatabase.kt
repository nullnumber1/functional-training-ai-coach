package com.nullnumber1.aifit.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.history.FactSource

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
      DebriefDraftEntity::class,
      CustomExerciseEntity::class,
      PlaceEntity::class,
      PlaceEquipmentEntity::class,
      CustomEquipmentEntity::class,
      CarriedEquipmentEntity::class,
      ProfileEntity::class,
      CoachJournalEntity::class,
    ],
  version = AifitDatabase.VERSION,
  exportSchema = true,
)
@TypeConverters(
  TimeConverters::class,
  EnumConverters::class,
  FactConverters::class,
  JsonConverters::class,
  FollowUpConverters::class,
  PlaceTypeConverters::class,
  EquipmentRefConverters::class,
)
abstract class AifitDatabase : RoomDatabase() {
  abstract fun workoutDao(): WorkoutDao

  abstract fun workoutLogDao(): WorkoutLogDao

  abstract fun workoutEditDao(): WorkoutEditDao

  abstract fun catalogDao(): CatalogDao

  abstract fun placeDao(): PlaceDao

  abstract fun customEquipmentDao(): CustomEquipmentDao

  abstract fun carriedEquipmentDao(): CarriedEquipmentDao

  abstract fun profileDao(): ProfileDao

  abstract fun coachJournalDao(): CoachJournalDao

  companion object {
    const val VERSION = 8
    const val NAME = "aifit.db"

    /**
     * F17: every database created at the current version starts with the one gym place required by
     * that feature. Builders that create a fresh database must add this callback; upgrades run
     * [MIGRATION_2_3] instead, so a user's removals are never restored on open.
     */
    val CREATE_GYM =
      object : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) = seedGym(db)
      }

    /** Workouts saved before v2 have no measured start; the new column stays null for them. */
    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `workout` ADD COLUMN `started_at` INTEGER")
        }
      }

    /**
     * F17/F18: the global equipment table becomes one gym place with its own inventory, and facts
     * gain a place and a measured distance. The place starts from the same gym set as a fresh
     * database, overlaid with stored rows of that set; later changes to the defaults do not rewrite
     * migrated rows. Pool items introduced after v2 are not part of the gym inventory (F2).
     */
    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `place` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
              "`type` TEXT NOT NULL, `lat` REAL, `lon` REAL, `weather_matters` INTEGER NOT NULL, " +
              "PRIMARY KEY(`id`))",
          )
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `place_equipment` (`place_id` TEXT NOT NULL, " +
              "`equipment_ref` TEXT NOT NULL, `status` TEXT NOT NULL, " +
              "PRIMARY KEY(`place_id`, `equipment_ref`), " +
              "FOREIGN KEY(`place_id`) REFERENCES `place`(`id`) " +
              "ON UPDATE NO ACTION ON DELETE CASCADE )",
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_place_equipment_place_id` " +
              "ON `place_equipment` (`place_id`)",
          )
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_equipment` (`id` TEXT NOT NULL, " +
              "`name` TEXT NOT NULL, PRIMARY KEY(`id`))",
          )
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `carried_equipment` (`equipment_ref` TEXT NOT NULL, " +
              "PRIMARY KEY(`equipment_ref`))",
          )
          db.execSQL("ALTER TABLE `workout` ADD COLUMN `place_id` TEXT")
          db.execSQL("ALTER TABLE `set_log` ADD COLUMN `distance_m` REAL")
          seedGym(db)
          // Stored overrides replace the default row for the same reference. Rows for items added
          // to the pool after v2 are ignored, so the migrated gym matches one written at
          // onboarding.
          db.query("SELECT `equipment`, `status` FROM `equipment_status`").use { cursor ->
            while (cursor.moveToNext()) {
              val equipment = DbJson.decodeFromString<Equipment>("\"${cursor.getString(0)}\"")
              if (equipment in DefaultInventory.statuses) {
                insertGymItem(db, EquipmentRef.BuiltIn(equipment).asText(), cursor.getString(1))
              }
            }
          }
          db.execSQL("UPDATE `workout` SET `place_id` = ?", arrayOf(DefaultInventory.GYM_ID))
          db.execSQL("DROP TABLE `equipment_status`")
        }
      }

    /**
     * F8/F19: facts gain an origin, and a workout can be completed with its debrief still pending.
     * Rows written before the debrief flow were entered by hand, so they keep their values and are
     * marked [FactSource.Manual]; no fact is dropped.
     */
    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          val manual = enumText(FactSource.Manual)
          db.execSQL(
            "ALTER TABLE `workout` ADD COLUMN `debrief_pending` INTEGER NOT NULL DEFAULT 0",
          )
          db.execSQL("ALTER TABLE `set_log` ADD COLUMN `source` TEXT NOT NULL DEFAULT '$manual'")
          db.execSQL(
            "ALTER TABLE `metcon_result` ADD COLUMN `source` TEXT NOT NULL DEFAULT '$manual'",
          )
        }
      }

    /**
     * F17: places gain a creation ordinal. Existing rows keep their relative order by receiving
     * their rowid, which is the order in which they were inserted; new rows take MAX + 1, so they
     * always sort after them. The id remains the stable tie-break.
     */
    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `place` ADD COLUMN `created_order` INTEGER NOT NULL DEFAULT 0")
          db.execSQL("UPDATE `place` SET `created_order` = `rowid`")
        }
      }

    /**
     * F19: feedback keeps the debrief follow-up turns as JSON. Rows written before the turns were
     * stored separately start with none; their text stays in `how_it_went`.
     */
    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE `feedback` ADD COLUMN `follow_up_json` TEXT NOT NULL DEFAULT '[]'",
          )
        }
      }

    /** F2: a place gains one optional note about its equipment; existing places keep none. */
    val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `place` ADD COLUMN `inventory_note` TEXT")
        }
      }

    /** F19: the unsaved form of a debrief is kept with its workout; existing workouts have none. */
    val MIGRATION_7_8 =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `debrief_draft` (`workout_id` TEXT NOT NULL, " +
              "`effort` INTEGER, `how_it_went` TEXT NOT NULL, " +
              "`block_ratings_json` TEXT NOT NULL, `revision` INTEGER NOT NULL, " +
              "PRIMARY KEY(`workout_id`), " +
              "FOREIGN KEY(`workout_id`) REFERENCES `workout`(`id`) " +
              "ON UPDATE NO ACTION ON DELETE CASCADE )",
          )
        }
      }

    /** Every migration, oldest first; the builder must add all of them. */
    val MIGRATIONS: List<Migration> =
      listOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
      )

    /** The one place of a fresh install, with the starting inventory of F2. */
    private fun seedGym(db: SupportSQLiteDatabase) {
      db.execSQL(
        "INSERT INTO `place` (`id`, `name`, `type`, `lat`, `lon`, `weather_matters`) " +
          "VALUES (?, 'Gym', 'gym', NULL, NULL, 0)",
        arrayOf(DefaultInventory.GYM_ID),
      )
      DefaultInventory.statuses.forEach { (equipment, status) ->
        insertGymItem(db, EquipmentRef.BuiltIn(equipment).asText(), enumText(status))
      }
    }

    private fun insertGymItem(db: SupportSQLiteDatabase, ref: String, status: String) {
      db.execSQL(
        "INSERT OR REPLACE INTO `place_equipment` (`place_id`, `equipment_ref`, `status`) " +
          "VALUES (?, ?, ?)",
        arrayOf(DefaultInventory.GYM_ID, ref, status),
      )
    }
  }
}
