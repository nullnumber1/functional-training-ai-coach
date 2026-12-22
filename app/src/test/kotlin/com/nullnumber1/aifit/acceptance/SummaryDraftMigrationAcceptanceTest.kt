package com.nullnumber1.aifit.acceptance

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val DRAFT_OLD_VERSION = 7
private const val DRAFT_OLD_ID = "synthetic-old-workout"
private const val DRAFT_OLD_MS = 1_796_000_000_000L
private const val DRAFT_SCHEMAS =
  "../core/data/schemas/com.nullnumber1.aifit.core.data.db.AifitDatabase"

/**
 * Acceptance test of #689, criterion 6: the app opens a database of version 7 with a workout in
 * progress. The old file is built from the exported schema, so the test knows no table of the
 * draft.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class SummaryDraftMigrationAcceptanceTest {

  @Test
  fun `a workout in progress of version 7 keeps its data and gets an empty form`() {
    createOldDatabase()
    val graph = draftGraph()

    assertEquals(oldRecord(), runBlocking { graph.workouts.get(DRAFT_OLD_ID) })
    assertEquals(emptyForm, DraftSummary(graph, DRAFT_OLD_ID).form)
  }

  @Test
  fun `a new draft can be stored after the migration`() {
    createOldDatabase()
    val graph = draftGraph()
    val summary = DraftSummary(graph, DRAFT_OLD_ID)
    summary.fill()
    summary.leave()
    val stored = draftEventually { draftTablesWith(DRAFT_NOTE).isNotEmpty() }
    assertTrue(stored, "the note of the unfinished summary is not in the database")
    draftSettle()

    assertEquals(draftForm, DraftSummary(graph, DRAFT_OLD_ID).form)
    assertEquals(oldRecord(), runBlocking { graph.workouts.get(DRAFT_OLD_ID) })
  }

  private fun oldRecord(): WorkoutRecord =
    draftRecord(DRAFT_OLD_ID, DRAFT_OLD_MS)
      .copy(
        startedAt = Instant.fromEpochMilliseconds(DRAFT_OLD_MS + 1_000),
        completedBlocks = setOf(0),
        setLogs = listOf(SetLog(0, 0, 0, 60.0, 8, null, true)),
        metconResults = listOf(MetconResult(1, 4, null, 540, false, FactSource.Timer)),
      )

  private fun createOldDatabase() {
    val file = ApplicationProvider.getApplicationContext<Application>().getDatabasePath(DRAFT_DB)
    checkNotNull(file.parentFile).mkdirs()
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
      oldSchema().forEach(db::execSQL)
      db.execSQL(
        "INSERT INTO `workout` (`id`, `created_at`, `status`, `checkin_json`, `plan_json`, " +
          "`prompt_version`, `completed_at`, `completed_blocks_json`, `started_at`, " +
          "`place_id`, `debrief_pending`) " +
          "VALUES (?, ?, 'in_progress', NULL, ?, 1, NULL, '[0]', ?, NULL, 0)",
        arrayOf<Any>(
          DRAFT_OLD_ID,
          DRAFT_OLD_MS,
          Json.encodeToString(WorkoutPlan.serializer(), draftPlan),
          DRAFT_OLD_MS + 1_000,
        ),
      )
      db.execSQL(
        "INSERT INTO `set_log` (`workout_id`, `block_index`, `item_index`, `set_index`, `kg`, " +
          "`reps`, `time_sec`, `done`, `distance_m`, `source`) " +
          "VALUES (?, 0, 0, 0, 60.0, 8, NULL, 1, NULL, 'manual')",
        arrayOf<Any>(DRAFT_OLD_ID),
      )
      db.execSQL(
        "INSERT INTO `metcon_result` (`workout_id`, `block_index`, `rounds`, `extra_reps`, " +
          "`time_sec`, `capped_out`, `source`) VALUES (?, 1, 4, NULL, 540, 0, 'timer')",
        arrayOf<Any>(DRAFT_OLD_ID),
      )
      db.version = DRAFT_OLD_VERSION
    }
  }

  /** Every statement that creates an empty database of the old version. */
  private fun oldSchema(): List<String> {
    val text = File("$DRAFT_SCHEMAS/$DRAFT_OLD_VERSION.json").readText()
    val database = Json.parseToJsonElement(text).jsonObject.getValue("database").jsonObject
    val tables =
      database.getValue("entities").jsonArray.flatMap { element ->
        val entity = element.jsonObject
        val name = entity.getValue("tableName").jsonPrimitive.content
        val indices = (entity["indices"] as? JsonArray).orEmpty().map { it.jsonObject }
        (listOf(entity) + indices).map { part ->
          part.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", name)
        }
      }
    val setup = database.getValue("setupQueries").jsonArray.map { it.jsonPrimitive.content }
    return tables + setup
  }
}
