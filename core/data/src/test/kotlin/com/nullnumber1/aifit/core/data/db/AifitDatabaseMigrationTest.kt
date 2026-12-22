package com.nullnumber1.aifit.core.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentRepository
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.data.workout.DebriefDraft
import com.nullnumber1.aifit.core.data.workout.RoomWorkoutRepository
import com.nullnumber1.aifit.core.data.workout.toRecord
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Migration harness. A new schema version adds its migration to [AifitDatabase.MIGRATIONS] and one
 * test here that fills the previous version with rows and checks them after the step; the checks
 * below then cover the new version without changes.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AifitDatabaseMigrationTest {

  private val context: Context = ApplicationProvider.getApplicationContext()

  @get:Rule
  val helper =
    MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AifitDatabase::class.java)

  @Test
  fun `every version up to the current one has an exported schema`() {
    (1..AifitDatabase.VERSION).forEach { version ->
      context.assets.open("${AifitDatabase::class.java.name}/$version.json").use {
        assertEquals(true, it.read() >= 0, "schema $version is empty")
      }
    }
  }

  @Test
  fun `migrations form one chain from version 1 to the current version`() {
    assertEquals(
      (1 until AifitDatabase.VERSION).map { it to it + 1 },
      AifitDatabase.MIGRATIONS.map { it.startVersion to it.endVersion },
    )
  }

  @Test
  fun `each migration step yields its exported schema`() {
    AifitDatabase.MIGRATIONS.forEach { migration ->
      val name = "step-${migration.startVersion}.db"
      helper.createDatabase(name, migration.startVersion).close()
      helper.runMigrationsAndValidate(name, migration.endVersion, true, migration).close()
    }
  }

  @Test
  fun `a version 1 workout migrates with a null started at`() = runTest {
    val name = "v1-with-workout.db"
    val planJson =
      DbJson.encodeToString(
        WorkoutPlan.serializer(),
        WorkoutPlan("Legacy session", "Synthetic rationale.", 40, emptyList()),
      )
    helper.createDatabase(name, 1).use { db ->
      db.execSQL(
        "INSERT INTO `workout` (`id`, `created_at`, `status`, `checkin_json`, `plan_json`, " +
          "`prompt_version`, `completed_at`, `completed_blocks_json`) " +
          "VALUES ('legacy', 1796000000000, 'completed', NULL, ?, 1, 1796003000000, '[]')",
        arrayOf(planJson),
      )
      db.execSQL(
        "INSERT INTO `feedback` (`workout_id`, `effort`, `how_it_went`, `block_ratings_json`) " +
          "VALUES ('legacy', 7, 'Synthetic session.', '[]')",
      )
    }
    helper
      .runMigrationsAndValidate(
        name,
        AifitDatabase.VERSION,
        true,
        *AifitDatabase.MIGRATIONS.toTypedArray(),
      )
      .close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    try {
      val record = db.workoutDao().get("legacy")!!.toRecord()
      assertEquals(WorkoutStatus.Completed, record.status)
      assertEquals(40, record.plan.estimatedMinutes)
      assertNull(record.startedAt)
    } finally {
      db.close()
    }
  }

  @Test
  fun `a version 2 inventory migrates into one gym place with every workout assigned to it`() {
    val name = "v2-inventory.db"
    val planJson =
      DbJson.encodeToString(
        WorkoutPlan.serializer(),
        WorkoutPlan("Migrated session", "Synthetic rationale.", 40, emptyList()),
      )
    helper.createDatabase(name, 2).use { db ->
      val overrides =
        mapOf(
          Equipment.Barbell to EquipmentStatus.Missing,
          Equipment.Rings to EquipmentStatus.Available,
        )
      DefaultInventory.statuses.forEach { (equipment, default) ->
        db.execSQL(
          "INSERT INTO `equipment_status` (`equipment`, `status`) VALUES (?, ?)",
          arrayOf(enumText(equipment), enumText(overrides[equipment] ?: default)),
        )
      }
      db.execSQL(
        "INSERT INTO `workout` (`id`, `created_at`, `status`, `checkin_json`, `plan_json`, " +
          "`prompt_version`, `completed_at`, `completed_blocks_json`, `started_at`) " +
          "VALUES ('migrated', 1796000000000, 'completed', NULL, ?, 1, 1796003000000, '[]', NULL)",
        arrayOf(planJson),
      )
    }
    helper.runMigrationsAndValidate(name, 3, true, AifitDatabase.MIGRATION_2_3).close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    val fresh =
      Room.inMemoryDatabaseBuilder(context, AifitDatabase::class.java)
        .addCallback(AifitDatabase.CREATE_GYM)
        .allowMainThreadQueries()
        .build()
    try {
      assertMigratedRows(db.openHelper.writableDatabase)
      assertEquals(
        inventoryRefs(fresh.openHelper.writableDatabase),
        inventoryRefs(db.openHelper.writableDatabase),
      )
    } finally {
      db.close()
      fresh.close()
    }
  }

  @Test
  fun `a version 3 workout keeps its set logs and gains fact sources`() = runTest {
    val name = "v3-facts.db"
    val planJson =
      DbJson.encodeToString(
        WorkoutPlan.serializer(),
        WorkoutPlan("Migrated session", "Synthetic rationale.", 40, emptyList()),
      )
    helper.createDatabase(name, 3).use { db ->
      db.execSQL(
        "INSERT INTO `workout` (`id`, `created_at`, `status`, `checkin_json`, `plan_json`, " +
          "`prompt_version`, `completed_at`, `completed_blocks_json`, `started_at`, `place_id`) " +
          "VALUES ('old', 1796000000000, 'in_progress', NULL, ?, 1, NULL, '[]', NULL, 'gym')",
        arrayOf(planJson),
      )
      db.execSQL(
        "INSERT INTO `set_log` (`workout_id`, `block_index`, `item_index`, `set_index`, " +
          "`kg`, `reps`, `time_sec`, `done`, `distance_m`) " +
          "VALUES ('old', 0, 1, 2, 45.0, 6, NULL, 1, NULL)",
      )
      db.execSQL(
        "INSERT INTO `metcon_result` (`workout_id`, `block_index`, `rounds`, `extra_reps`, " +
          "`time_sec`, `capped_out`) VALUES ('old', 0, 5, 2, NULL, 0)",
      )
    }
    helper
      .runMigrationsAndValidate(
        name,
        AifitDatabase.VERSION,
        true,
        *AifitDatabase.MIGRATIONS.toTypedArray(),
      )
      .close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    try {
      val record = db.workoutDao().get("old")!!.toRecord()
      assertEquals(1, record.setLogs.size)
      assertEquals(45.0, record.setLogs.single().kg)
      assertEquals(FactSource.Manual, record.setLogs.single().source)
      assertEquals(5, record.metconResults.single().rounds)
      assertEquals(FactSource.Manual, record.metconResults.single().source)
      assertTrue(!record.debriefPending)
      db.openHelper.writableDatabase.query("SELECT `debrief_pending` FROM `workout`").use { cursor
        ->
        check(cursor.moveToFirst())
        assertEquals(0, cursor.getInt(0))
      }
    } finally {
      db.close()
    }
  }

  @Test
  fun `onboarding a fresh database matches a migrated v2 gym`() = runTest {
    val name = "v2-onboarded.db"
    val statuses = buildMap {
      DefaultInventory.statuses.forEach { (equipment, status) ->
        put(
          equipment,
          when (equipment) {
            Equipment.Barbell -> EquipmentStatus.Missing
            Equipment.Rings -> EquipmentStatus.Available
            else -> status
          },
        )
      }
      // A pool item introduced after v2; both paths must agree about it.
      put(Equipment.Treadmill, EquipmentStatus.Available)
    }
    helper.createDatabase(name, 2).use { db ->
      statuses.forEach { (equipment, status) ->
        db.execSQL(
          "INSERT INTO `equipment_status` (`equipment`, `status`) VALUES (?, ?)",
          arrayOf(enumText(equipment), enumText(status)),
        )
      }
    }
    helper.runMigrationsAndValidate(name, 3, true, AifitDatabase.MIGRATION_2_3).close()

    val migrated =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    val fresh =
      Room.inMemoryDatabaseBuilder(context, AifitDatabase::class.java)
        .addCallback(AifitDatabase.CREATE_GYM)
        .allowMainThreadQueries()
        .build()
    try {
      val migratedEquipment = legacyEquipment(migrated)
      val freshEquipment = legacyEquipment(fresh)
      freshEquipment.replaceAll(statuses)

      assertEquals(gymInventory(migrated), gymInventory(fresh))
      assertEquals(migratedEquipment.current(), freshEquipment.current())
      assertEquals(statuses - Equipment.Treadmill, freshEquipment.current())
    } finally {
      migrated.close()
      fresh.close()
    }
  }

  private fun legacyEquipment(db: AifitDatabase): EquipmentRepository =
    // The legacy bridge is the API onboarding uses; this test compares it on both paths.
    @Suppress("DEPRECATION") RoomEquipmentRepository(RoomPlaceRepository(db.placeDao()))

  private suspend fun gymInventory(db: AifitDatabase): Map<EquipmentRef, EquipmentStatus> =
    db.placeDao().items(DefaultInventory.GYM_ID).associate { it.ref to it.status }

  private fun inventoryRefs(sql: SupportSQLiteDatabase): Set<String> {
    val refs = mutableSetOf<String>()
    sql.query("SELECT `equipment_ref` FROM `place_equipment`").use { cursor ->
      while (cursor.moveToNext()) refs += cursor.getString(0)
    }
    return refs
  }

  private fun assertMigratedRows(sql: SupportSQLiteDatabase) {
    sql.query("SELECT `id`, `name`, `type`, `lat`, `lon`, `weather_matters` FROM `place`").use {
      cursor ->
      check(cursor.moveToFirst())
      assertEquals("gym", cursor.getString(0))
      assertEquals("Gym", cursor.getString(1))
      assertEquals("gym", cursor.getString(2))
      assertEquals(null, if (cursor.isNull(3)) null else cursor.getDouble(3))
      assertEquals(null, if (cursor.isNull(4)) null else cursor.getDouble(4))
      assertEquals(0, cursor.getInt(5))
      check(!cursor.moveToNext())
    }
    sql
      .query("SELECT `equipment_ref`, `status` FROM `place_equipment` ORDER BY `equipment_ref`")
      .use { cursor ->
        val rows = mutableMapOf<String, String>()
        while (cursor.moveToNext()) rows[cursor.getString(0)] = cursor.getString(1)
        val expected = buildMap {
          DefaultInventory.statuses.forEach { (equipment, default) ->
            val status =
              when (equipment) {
                Equipment.Barbell -> EquipmentStatus.Missing
                Equipment.Rings -> EquipmentStatus.Available
                else -> default
              }
            put(EquipmentRef.BuiltIn(equipment).asText(), enumText(status))
          }
        }
        assertEquals(expected, rows)
      }
    sql.query("SELECT `place_id` FROM `workout` WHERE `id` = 'migrated'").use { cursor ->
      check(cursor.moveToFirst())
      assertEquals("gym", cursor.getString(0))
    }
    sql.query("SELECT COUNT(*) FROM `sqlite_master` WHERE `name` = 'equipment_status'").use { cursor
      ->
      check(cursor.moveToFirst())
      assertEquals(0, cursor.getInt(0))
    }
  }

  @Test
  fun `a version 4 place list gains a creation order from its row order`() = runTest {
    val name = "v4-places.db"
    // Ids sort differently from the order the rows were inserted in.
    val ids = listOf("zulu", "alpha", "mike")
    helper.createDatabase(name, 4).use { db ->
      ids.forEach { id ->
        db.execSQL(
          "INSERT INTO `place` (`id`, `name`, `type`, `lat`, `lon`, `weather_matters`) " +
            "VALUES (?, ?, 'gym', NULL, NULL, 0)",
          arrayOf(id, "Place $id"),
        )
      }
    }
    helper.runMigrationsAndValidate(name, 5, true, AifitDatabase.MIGRATION_4_5).close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    try {
      val rows = db.placeDao().all()
      assertEquals(ids, rows.map { it.id })
      assertEquals(listOf(1L, 2L, 3L), rows.map { it.createdOrder })
    } finally {
      db.close()
    }
  }

  @Test
  fun `a version 5 feedback keeps its text and gains an empty follow-up list`() = runTest {
    val name = "v5-feedback.db"
    val planJson =
      DbJson.encodeToString(
        WorkoutPlan.serializer(),
        WorkoutPlan("Debrief session", "Synthetic rationale.", 40, emptyList()),
      )
    helper.createDatabase(name, 5).use { db ->
      db.execSQL(
        "INSERT INTO `workout` (`id`, `created_at`, `status`, `checkin_json`, `plan_json`, " +
          "`prompt_version`, `completed_at`, `completed_blocks_json`, `started_at`, `place_id`, " +
          "`debrief_pending`) " +
          "VALUES ('legacy', 1796000000000, 'completed', NULL, ?, 1, 1796003000000, '[]', " +
          "NULL, 'gym', 1)",
        arrayOf(planJson),
      )
      db.execSQL(
        "INSERT INTO `feedback` (`workout_id`, `effort`, `how_it_went`, `block_ratings_json`) " +
          "VALUES ('legacy', 7, 'Synthetic session.', '[]')",
      )
    }
    helper.runMigrationsAndValidate(name, 6, true, AifitDatabase.MIGRATION_5_6).close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    try {
      val feedback = db.workoutDao().get("legacy")!!.toRecord().feedback!!
      assertEquals(7, feedback.effort)
      assertEquals("Synthetic session.", feedback.howItWent)
      assertTrue(feedback.followUp.isEmpty())
    } finally {
      db.close()
    }
  }

  @Test
  fun `a version 6 place gains a nullable inventory note`() = runTest {
    val name = "v6-note.db"
    helper.createDatabase(name, 6).use { db ->
      db.execSQL(
        "INSERT INTO `place` (`id`, `name`, `type`, `lat`, `lon`, `weather_matters`, " +
          "`created_order`) VALUES ('gym', 'Gym', 'gym', NULL, NULL, 0, 1)",
      )
    }
    helper.runMigrationsAndValidate(name, 7, true, AifitDatabase.MIGRATION_6_7).close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    try {
      val place = db.placeDao().get("gym")!!
      assertNull(place.inventoryNote)
      db.placeDao().upsert(place.copy(inventoryNote = "One 28 kg kettlebell"))
      assertEquals("One 28 kg kettlebell", db.placeDao().get("gym")!!.inventoryNote)
    } finally {
      db.close()
    }
  }

  @Test
  fun `a version 7 workout in progress keeps its facts and can store a debrief draft`() = runTest {
    val name = "v7-draft.db"
    val planJson =
      DbJson.encodeToString(
        WorkoutPlan.serializer(),
        WorkoutPlan("Unfinished session", "Synthetic rationale.", 40, emptyList()),
      )
    helper.createDatabase(name, 7).use { db ->
      db.execSQL(
        "INSERT INTO `workout` (`id`, `created_at`, `status`, `checkin_json`, `plan_json`, " +
          "`prompt_version`, `completed_at`, `completed_blocks_json`, `started_at`, `place_id`, " +
          "`debrief_pending`) " +
          "VALUES ('open', 1796000000000, 'in_progress', NULL, ?, 1, NULL, '[0]', " +
          "1796000060000, 'gym', 0)",
        arrayOf(planJson),
      )
      db.execSQL(
        "INSERT INTO `set_log` (`workout_id`, `block_index`, `item_index`, `set_index`, " +
          "`kg`, `reps`, `time_sec`, `done`, `distance_m`, `source`) " +
          "VALUES ('open', 0, 1, 2, 45.0, 6, NULL, 1, NULL, 'manual')",
      )
      db.execSQL(
        "INSERT INTO `metcon_result` (`workout_id`, `block_index`, `rounds`, `extra_reps`, " +
          "`time_sec`, `capped_out`, `source`) VALUES ('open', 0, 5, 2, 540, 0, 'timer')",
      )
    }
    helper.runMigrationsAndValidate(name, 8, true, AifitDatabase.MIGRATION_7_8).close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, name)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    try {
      val record = db.workoutDao().get("open")!!.toRecord()
      assertEquals(WorkoutStatus.InProgress, record.status)
      assertEquals("Unfinished session", record.plan.title)
      assertEquals(setOf(0), record.completedBlocks)
      assertEquals(1_796_000_060_000L, record.startedAt?.toEpochMilliseconds())
      assertEquals(listOf(SetLog(0, 1, 2, 45.0, 6, null, true)), record.setLogs)
      assertEquals(
        listOf(MetconResult(0, 5, 2, 540, false, FactSource.Timer)),
        record.metconResults,
      )

      val repo = RoomWorkoutRepository(db)
      assertNull(repo.debriefDraft("open"))
      val draft = DebriefDraft(8, "Synthetic note.", mapOf(0 to BlockRating.Hard))
      repo.saveDebriefDraft("open", draft)
      assertEquals(draft, repo.debriefDraft("open"))
    } finally {
      db.close()
    }
  }

  @Test
  fun `a database created at version 1 opens at the current version`() {
    helper.createDatabase(AifitDatabase.NAME, 1).close()

    val db =
      Room.databaseBuilder(context, AifitDatabase::class.java, AifitDatabase.NAME)
        .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
        .build()
    try {
      // Opening validates the on-disk schema against the entities of the current version.
      assertEquals(AifitDatabase.VERSION, db.openHelper.writableDatabase.version)
    } finally {
      db.close()
    }
  }
}
