package com.nullnumber1.aifit.core.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.data.catalog.RoomCatalogRepository
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.data.db.PlaceEntity
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentRepository
import com.nullnumber1.aifit.core.data.journal.RoomCoachJournalRepository
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.data.profile.RoomProfileRepository
import com.nullnumber1.aifit.core.data.workout.RoomWorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Import checks only structure and timer: history is not a fresh generation. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomBackupStructureImportTest {
  private val exportedAt = Instant.parse("2026-12-06T10:00:00Z")
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private var idCounter = 0
  private val workouts = RoomWorkoutRepository(db) { "w${++idCounter}" }
  private val assetExercise =
    Exercise(
      id = ExerciseId("asset_squat"),
      name = "Asset squat",
      pattern = MovementPattern.Squat,
      equipment = listOf(Equipment.Bodyweight),
    )
  private val catalog = catalogWith(assetExercise)
  private val equipment =
    // Tests still seed the gym inventory through the legacy bridge.
    @Suppress("DEPRECATION") RoomEquipmentRepository(RoomPlaceRepository(db.placeDao()))
  private val profile = RoomProfileRepository(db.profileDao())
  private val journal = RoomCoachJournalRepository(db.coachJournalDao())
  private val service =
    RoomBackupService(db, workouts, catalog, profile, journal, FixedClock(exportedAt))
  private val withoutAssets =
    RoomBackupService(
      db,
      workouts,
      catalogWith(),
      profile,
      journal,
      FixedClock(exportedAt),
    )

  @After fun close() = db.close()

  private class FixedClock(private val instant: Instant) : Clock {
    override fun now(): Instant = instant
  }

  private fun catalogWith(vararg assets: Exercise) =
    RoomCatalogRepository(
      listOf(
        CatalogSource(
          AssetOpener { DbJson.encodeToString(assets.toList()).byteInputStream() },
        ),
      ),
      db.catalogDao(),
      UnconfinedTestDispatcher(),
    )

  private fun plan(id: String = "asset_squat") =
    WorkoutPlan(
      title = "Session",
      rationale = "Synthetic plan.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(
            BlockKind.Strength,
            BlockFormat.Sets,
            TimerSpec(null, null, null, null, null, null),
            listOf(Item(id, null, 3, 8, null, null, null, null, null, null)),
            null,
          ),
          Block(
            BlockKind.Metcon,
            BlockFormat.Amrap,
            TimerSpec(600, null, null, null, null, null),
            listOf(Item(id, null, null, null, 60, null, null, null, null, null)),
            null,
          ),
        ),
    )

  private suspend fun seed(withBarbell: Boolean = false): String {
    workouts.createGenerated(plan(), Checkin(40, 4, emptyList(), null), 3, exportedAt)
    if (withBarbell) {
      val id =
        catalog.addCustom(
          NewExercise(
            "Probe barbell row",
            MovementPattern.PullHorizontal,
            listOf(Equipment.Barbell),
            "Synthetic description.",
          ),
        )
      workouts.createGenerated(plan(id.value), null, 3, exportedAt)
      equipment.setStatus(Equipment.Barbell, EquipmentStatus.Missing)
    }
    return service.export()
  }

  private fun changedWorkout(text: String, change: (JsonObject) -> JsonObject): String {
    val root = DbJson.parseToJsonElement(text).jsonObject
    val workouts = root.getValue("workouts").jsonArray
    return JsonObject(
        root.toMap() + ("workouts" to JsonArray(listOf(change(workouts[0].jsonObject)))),
      )
      .toString()
  }

  private fun JsonObject.changed(key: String, value: JsonElement): JsonObject =
    JsonObject(toMap() + (key to value))

  private fun invalidMessage(result: ImportResult): String =
    (result as? ImportResult.Invalid)?.message ?: error("Expected Invalid, got $result")

  @Test
  fun `a plan with an amrap timer of zero duration is rejected on import`() = runTest {
    val exported = seed()
    val zeroDuration =
      changedWorkout(exported) { record ->
        val workoutPlan = record.getValue("plan").jsonObject
        val blocks = workoutPlan.getValue("blocks").jsonArray
        val amrap = blocks[1].jsonObject
        val timer = amrap.getValue("timer").jsonObject
        record.changed(
          "plan",
          workoutPlan.changed(
            "blocks",
            JsonArray(
              listOf(
                blocks[0],
                amrap.changed("timer", timer.changed("durationSec", JsonPrimitive(0))),
              ),
            ),
          ),
        )
      }

    assertTrue(invalidMessage(service.import(zeroDuration)).contains("durationSec"))
    assertEquals(exported, service.export())
  }

  @Test
  fun `own export imports when equipment is missing and a catalog asset is gone`() = runTest {
    val exported = seed(withBarbell = true)
    val expected = ImportResult.Imported(workouts = 2, customExercises = 1, journalEntries = 0)

    assertEquals(expected, service.import(exported))
    // A later catalog may no longer bundle the exercise an old plan refers to.
    assertEquals(expected, withoutAssets.import(exported))
  }

  @Test
  fun `a 75 minute uncapped run survives backup export and import`() = runTest {
    val runPlan =
      WorkoutPlan(
        title = "Run",
        rationale = "",
        estimatedMinutes = 75,
        blocks =
          listOf(
            Block(
              BlockKind.Metcon,
              BlockFormat.ForTime,
              TimerSpec(null, null, null, null, null, null),
              listOf(Item("outdoor_run", null, 1, null, 4_500, null, null, null, null, null)),
              null,
            ),
          ),
      )
    db.placeDao().upsert(PlaceEntity(id = "park", name = "Park", type = PlaceType.Outdoors))
    val id = workouts.createRunSession(runPlan, "park", exportedAt)
    workouts.complete(id, Feedback(6, "Synthetic run.", emptyMap()), exportedAt)
    val exported = service.export()

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 0, journalEntries = 0),
      service.import(exported),
    )
    val stored = workouts.get(id)!!
    assertEquals(null, stored.plan.blocks.single().timer.timeCapSec)
    assertEquals(4_500, stored.plan.blocks.single().items.single().timeSec)
    assertEquals(WorkoutStatus.Completed, stored.status)
    assertEquals("park", stored.placeId)
  }

  @Test
  fun `import ignores rationale dose and duration rules of generation`() = runTest {
    val exported = seed()
    val historic =
      changedWorkout(exported) { record ->
        val workoutPlan = record.getValue("plan").jsonObject
        val blocks = workoutPlan.getValue("blocks").jsonArray
        val first = blocks[0].jsonObject
        val items = first.getValue("items").jsonArray
        val changedItems =
          JsonArray(
            items.mapIndexed { index, item ->
              if (index == 0) item.jsonObject.changed("reps", JsonPrimitive(0)) else item
            },
          )
        record.changed(
          "plan",
          workoutPlan
            .changed("rationale", JsonPrimitive(""))
            .changed("estimatedMinutes", JsonPrimitive(0))
            .changed("blocks", JsonArray(listOf(first.changed("items", changedItems), blocks[1]))),
        )
      }

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 0, journalEntries = 0),
      service.import(historic),
    )
  }
}
