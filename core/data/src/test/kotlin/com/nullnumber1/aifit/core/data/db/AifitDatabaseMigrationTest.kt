package com.nullnumber1.aifit.core.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nullnumber1.aifit.core.data.workout.toRecord
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
