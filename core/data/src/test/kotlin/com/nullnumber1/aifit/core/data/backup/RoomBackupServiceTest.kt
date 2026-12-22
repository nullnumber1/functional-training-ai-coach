package com.nullnumber1.aifit.core.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.data.catalog.RoomCatalogRepository
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.CustomExerciseEntity
import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.journal.RoomCoachJournalRepository
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.profile.RoomProfileRepository
import com.nullnumber1.aifit.core.data.workout.DebriefDraft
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
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomBackupServiceTest {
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

  private fun exercise(id: String, name: String) =
    Exercise(
      id = ExerciseId(id),
      name = name,
      pattern = MovementPattern.Core,
      equipment = listOf(Equipment.Bodyweight),
    )

  private fun serviceWith(vararg assets: Exercise) =
    RoomBackupService(
      db,
      workouts,
      RoomCatalogRepository(
        listOf(
          CatalogSource(
            AssetOpener { DbJson.encodeToString(assets.toList()).byteInputStream() },
          ),
        ),
        db.catalogDao(),
        UnconfinedTestDispatcher(),
      ),
      profile,
      journal,
      FixedClock(exportedAt),
    )

  private val catalog =
    RoomCatalogRepository(
      listOf(
        CatalogSource(
          AssetOpener { DbJson.encodeToString(listOf(assetExercise)).byteInputStream() },
        ),
      ),
      db.catalogDao(),
      UnconfinedTestDispatcher(),
    )
  private val equipment =
    // Tests still seed the gym inventory through the legacy bridge.
    @Suppress("DEPRECATION") RoomEquipmentRepository(RoomPlaceRepository(db.placeDao()))
  private val profile = RoomProfileRepository(db.profileDao())
  private val journal = RoomCoachJournalRepository(db)
  private val capturingJournal = CapturingJournal(journal)
  private val service =
    RoomBackupService(db, workouts, catalog, profile, journal, FixedClock(exportedAt))
  private val capturingService =
    RoomBackupService(
      db,
      workouts,
      catalog,
      profile,
      capturingJournal,
      FixedClock(exportedAt),
    )

  @After fun close() = db.close()

  private class FixedClock(private val instant: Instant) : Clock {
    override fun now(): Instant = instant
  }

  private data class Snapshot(
    val workouts: List<WorkoutRecord>,
    val exercises: List<Exercise>,
    val equipment: Map<Equipment, EquipmentStatus>,
    val profile: Profile?,
    val journal: List<CoachJournalEntry>,
  )

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private fun plan(title: String) =
    WorkoutPlan(
      title = title,
      rationale = "Synthetic plan.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(
            kind = BlockKind.Strength,
            format = BlockFormat.Sets,
            timer = TimerSpec(null, null, null, null, null, null),
            items = listOf(Item("asset_squat", null, 3, 8, null, null, null, null, null, null)),
            note = null,
          ),
          Block(
            kind = BlockKind.Metcon,
            format = BlockFormat.Amrap,
            timer = TimerSpec(600, null, null, null, null, null),
            items = listOf(Item("asset_squat", null, null, null, 60, null, null, null, null, null)),
            note = null,
          ),
        ),
    )

  private fun planWithCustom(id: String, title: String = "Uses custom") =
    plan(title).let { source ->
      source.copy(
        blocks =
          source.blocks.map { block ->
            block.copy(items = block.items.map { it.copy(exerciseId = id) })
          },
      )
    }

  private suspend fun seedData(): Snapshot {
    val id =
      workouts.createGenerated(
        plan("original"),
        Checkin(40, 4, listOf(BodyArea.Knees), null),
        3,
        at(0),
      )
    workouts.applyEdit(id, Edit(at(1), EditSource.Manual, "note", plan("original"), plan("edited")))
    workouts.start(id)
    workouts.markBlockCompleted(id, 0)
    workouts.logSet(id, SetLog(0, 0, 0, 40.0, 8, null, true))
    workouts.saveMetconResult(id, MetconResult(1, 4, 2, null, true))
    workouts.complete(
      id,
      Feedback(
        7,
        "Synthetic session.",
        mapOf(0 to BlockRating.Ok),
        listOf(FollowUpTurn("How much weight?", "40 kg")),
      ),
      at(20),
    )
    catalog.addCustom(
      NewExercise(
        "Synthetic sled push",
        MovementPattern.Locomotion,
        listOf(Equipment.Box),
        "Push.",
      ),
    )
    equipment.setStatus(Equipment.Barbell, EquipmentStatus.Missing)
    equipment.setStatus(Equipment.Rings, EquipmentStatus.Available)
    profile.save(Profile("Synthetic seed.", 2))
    journal.save(CoachJournalEntry("Synthetic summary.", at(10), 1))
    journal.save(CoachJournalEntry("Later summary.", at(30), 2))
    return snapshot()
  }

  private suspend fun snapshot() =
    Snapshot(workouts.all(), catalog.custom(), equipment.current(), profile.get(), journal.all())

  private suspend fun clearData() {
    workouts.replaceAll(emptyList())
    catalog.replaceCustom(emptyList())
    equipment.replaceAll(emptyMap())
    journal.replaceAll(emptyList())
    profile.save(Profile("Cleared seed.", 3))
  }

  private suspend fun assertInvalidAndUnchanged(before: Snapshot, text: String) {
    assertTrue(invalidMessage(service.import(text)).isNotBlank())
    assertEquals(before, snapshot())
  }

  @Test
  fun `top level keys are exactly the contract with no settings or AI key`() = runTest {
    seedData()
    val root = rootOf(service.export())

    assertEquals(
      setOf(
        "schema_version",
        "exported_at",
        "profile",
        "places",
        "custom_equipment",
        "carried_equipment",
        "custom_exercises",
        "workouts",
        "journal",
      ),
      root.keys,
    )
    assertEquals("3", root.getValue("schema_version").toString())
    assertEquals("\"$exportedAt\"", root.getValue("exported_at").toString())
  }

  @Test
  fun `export clear import restores every store and reports counts`() = runTest {
    val before = seedData()
    val exported = service.export()
    clearData()
    assertTrue(snapshot() != before)

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 2),
      service.import(exported),
    )
    assertEquals(before, snapshot())
    assertEquals(
      listOf(FollowUpTurn("How much weight?", "40 kg")),
      workouts.all().single().feedback!!.followUp,
    )
    assertEquals(exported, service.export())
  }

  @Test
  fun `a version 2 backup without follow-up turns imports with an empty list`() = runTest {
    seedData()
    val exported = service.export()
    val withoutTurns =
      withChangedEntry(exported, "workouts") { record ->
        val feedback = record.getValue("feedback").jsonObject
        record.changed("feedback", JsonObject(feedback.toMap() - "follow_up"))
      }
    val version2 = withField(withoutTurns, "schema_version", JsonPrimitive(2))
    clearData()

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 2),
      service.import(version2),
    )
    assertTrue(workouts.all().single().feedback!!.followUp.isEmpty())
  }

  @Test
  fun `an export does not contain the unsaved debrief form`() = runTest {
    val id = workouts.createGenerated(plan("running"), null, 3, at(0))
    workouts.start(id)
    val exported = service.export()

    workouts.saveDebriefDraft(id, DebriefDraft(8, "Unsaved note.", mapOf(0 to BlockRating.Hard)))

    assertEquals(exported, service.export())
  }

  @Test
  fun `import is rejected while a workout is in progress and set logging keeps working`() =
    runTest {
      val activeId = workouts.createGenerated(plan("running"), null, 3, at(0))
      workouts.start(activeId)
      val exported = service.export()
      val files =
        listOf(
          withArray(exported, "workouts", JsonArray(emptyList())),
          oldGeneratedExport(exported),
        )
      val before = snapshot()

      files.forEach { text ->
        val result = service.import(text)
        assertEquals(ImportResult.ActiveWorkout, result)
        assertEquals(before, snapshot())
      }

      workouts.logSet(activeId, SetLog(0, 0, 0, 40.0, 8, null, true))
      assertEquals(1, requireNotNull(workouts.get(activeId)).setLogs.size)
    }

  @Test
  fun `unsupported version and malformed version field import nothing`() = runTest {
    val before = seedData()
    val exported = service.export()

    assertEquals(
      ImportResult.UnsupportedVersion(4),
      service.import(withField(exported, "schema_version", JsonPrimitive(4))),
    )
    assertTrue(
      invalidMessage(service.import(withoutField(exported, "schema_version"))).isNotBlank(),
    )
    assertTrue(
      invalidMessage(service.import(withField(exported, "schema_version", JsonNull))).isNotBlank(),
    )
    assertTrue(
      invalidMessage(service.import(withField(exported, "schema_version", JsonPrimitive("one"))))
        .isNotBlank(),
    )
    assertEquals(before, snapshot())
  }

  @Test
  fun `bad json and unknown fields are invalid and leave every store untouched`() = runTest {
    val before = seedData()
    val exported = service.export()

    assertTrue(invalidMessage(service.import("{")).isNotBlank())
    assertTrue(
      invalidMessage(service.import(withField(exported, "workouts", JsonPrimitive("broken"))))
        .isNotBlank(),
    )
    assertTrue(
      invalidMessage(
          service.import(withField(exported, "ai_key", JsonPrimitive("synthetic-value"))),
        )
        .contains("ai_key"),
    )
    assertTrue(
      invalidMessage(service.import(withField(exported, "theme", JsonPrimitive("dark"))))
        .contains("theme"),
    )
    assertEquals(before, snapshot())
  }

  @Test
  fun `null profile keeps the stored profile and imports the rest`() = runTest {
    seedData()
    val exported = service.export()
    val kept = Profile("Kept seed.", 3)
    profile.save(kept)

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 2),
      service.import(withField(exported, "profile", JsonNull)),
    )
    assertEquals(kept, profile.get())
    assertEquals(1, workouts.all().size)
    assertEquals(1, catalog.custom().size)
    assertEquals(2, journal.all().size)
  }

  @Test
  fun `files breaking repository invariants are invalid and leave every store untouched`() =
    runTest {
      val before = seedData()
      val exported = service.export()
      val root = rootOf(exported)
      val places = root.getValue("places").jsonArray
      val exercises = root.getValue("custom_exercises").jsonArray
      val workouts = root.getValue("workouts").jsonArray
      val withBodyweight =
        places[0].jsonObject.let { place ->
          val inventory = place.getValue("inventory").jsonObject
          place.changed(
            "inventory",
            JsonObject(inventory.toMap() + ("builtin:bodyweight" to JsonPrimitive("available"))),
          )
        }
      listOf(
          withArray(exported, "places", JsonArray(listOf(withBodyweight))),
          withArray(exported, "places", places + places[0]),
          withArray(exported, "custom_exercises", exercises + exercises[0]),
          withArray(exported, "workouts", workouts + workouts[0]),
          withChangedEntry(exported, "workouts") {
            it.changed("place_id", JsonPrimitive("missing-place"))
          },
        )
        .forEach { text ->
          assertTrue(invalidMessage(service.import(text)).isNotBlank())
          assertEquals(before, snapshot())
        }
    }

  @Test
  fun `asset id stored as a custom exercise is renamed and its references are kept`() = runTest {
    // A backup made before the asset appeared in the catalog may have that id as a custom row.
    db
      .catalogDao()
      .insert(
        listOf(
          CustomExerciseEntity(
            id = "asset_squat",
            name = "Old asset copy",
            pattern = MovementPattern.Squat,
            equipment = listOf(Equipment.Bodyweight),
            description = "Synthetic description.",
            createdAt = at(0),
          ),
        ),
      )
    val created = planWithCustom("asset_squat")
    val edited = planWithCustom("asset_squat", "Edited")
    val workoutId = workouts.createGenerated(created, null, 3, at(0))
    workouts.applyEdit(workoutId, Edit(at(1), EditSource.Manual, null, created, edited))
    val exported = service.export()

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 0),
      service.import(exported),
    )
    val custom = catalog.custom().single()
    assertEquals("custom_old_asset_copy", custom.id.value)
    assertEquals("Old asset copy", custom.name)
    assertEquals(listOf("Synthetic description."), custom.instructions)
    val restored = workouts.all().single()
    assertEquals("custom_old_asset_copy", restored.plan.blocks[0].items[0].exerciseId)
    assertEquals(
      "custom_old_asset_copy",
      restored.edits.single().before.blocks[0].items[0].exerciseId,
    )
    assertEquals(
      "custom_old_asset_copy",
      restored.edits.single().after.blocks[0].items[0].exerciseId,
    )

    // The renamed id is stable: re-importing the new export does not change it.
    val reExported = service.export()
    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 0),
      service.import(reExported),
    )
    assertEquals(reExported, service.export())
  }

  @Test
  fun `legacy custom id gets the reserved prefix on import`() = runTest {
    db
      .catalogDao()
      .insert(
        listOf(
          CustomExerciseEntity(
            id = "legacy_move",
            name = "Legacy Move",
            pattern = MovementPattern.Core,
            equipment = listOf(Equipment.Bodyweight),
            description = "Synthetic description.",
            createdAt = at(0),
          ),
        ),
      )
    workouts.createGenerated(planWithCustom("legacy_move"), null, 3, at(0))
    val exported = service.export()

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 0),
      service.import(exported),
    )
    assertEquals("custom_legacy_move", catalog.custom().single().id.value)
    assertEquals(
      "custom_legacy_move",
      workouts.all().single().plan.blocks[0].items[0].exerciseId,
    )
  }

  @Test
  fun `custom id taken by a new catalog asset imports without loss`() = runTest {
    // Before the catalog update the generated custom id is free.
    val original =
      catalog.addCustom(
        NewExercise(
          "Wall Ball",
          MovementPattern.Core,
          listOf(Equipment.Bodyweight),
          "Synthetic instruction.",
        ),
      )
    assertEquals(ExerciseId("custom_wall_ball"), original)
    workouts.createGenerated(planWithCustom(original.value), null, 3, at(0))
    val exported = service.export()

    // The new catalog version adds an asset with the same id.
    val updatedService =
      serviceWith(assetExercise, exercise("custom_wall_ball", "Catalog Wall Ball"))
    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 0),
      updatedService.import(exported),
    )
    assertEquals("custom_wall_ball_2", catalog.custom().single().id.value)
    assertEquals("Wall Ball", catalog.custom().single().name)
    assertEquals(
      "custom_wall_ball_2",
      workouts.all().single().plan.blocks[0].items[0].exerciseId,
    )
  }

  @Test
  fun `journal entries with blank text or a negative covered count are rejected`() = runTest {
    val before = seedData()
    val exported = service.export()
    listOf(
        withChangedEntry(exported, "journal") { it.changed("text", JsonPrimitive(" ")) },
        withChangedEntry(exported, "journal") {
          it.changed("covered_completed_count", JsonPrimitive(-1))
        },
      )
      .forEach { assertInvalidAndUnchanged(before, it) }
  }

  @Test
  fun `custom exercises with blank id, blank name or empty equipment are rejected`() = runTest {
    val before = seedData()
    val exported = service.export()
    listOf(
        withChangedEntry(exported, "custom_exercises") { it.changed("id", JsonPrimitive("")) },
        withChangedEntry(exported, "custom_exercises") { it.changed("name", JsonPrimitive("")) },
        withChangedEntry(exported, "custom_exercises") {
          it.changed("equipment", JsonArray(emptyList()))
        },
      )
      .forEach { assertInvalidAndUnchanged(before, it) }
  }

  @Test
  fun `workouts with a blank id or an empty plan are rejected`() = runTest {
    val before = seedData()
    val exported = service.export()
    listOf(
        withChangedEntry(exported, "workouts") { it.changed("id", JsonPrimitive("")) },
        withChangedEntry(exported, "workouts") { record ->
          val plan = record.getValue("plan").jsonObject.changed("blocks", JsonArray(emptyList()))
          record.changed("plan", plan)
        },
      )
      .forEach { assertInvalidAndUnchanged(before, it) }
  }

  @Test
  fun `out of range indices in a workout are rejected`() = runTest {
    val before = seedData()
    val exported = service.export()
    listOf(
        withChangedEntry(exported, "workouts") {
          it.changed("completed_blocks", JsonArray(listOf(JsonPrimitive(7))))
        },
        withChangedEntry(exported, "workouts") {
          it.changedFirstInArray("set_logs") { log ->
            log.changed("block_index", JsonPrimitive(7))
          }
        },
        withChangedEntry(exported, "workouts") {
          it.changedFirstInArray("set_logs") { log ->
            log.changed("item_index", JsonPrimitive(5))
          }
        },
        withChangedEntry(exported, "workouts") {
          it.changedFirstInArray("metcon_results") { result ->
            result.changed("block_index", JsonPrimitive(7))
          }
        },
        withChangedEntry(exported, "workouts") { record ->
          val rating =
            JsonObject(
              mapOf<String, JsonElement>(
                "index" to JsonPrimitive(7),
                "rating" to JsonPrimitive("ok"),
              ),
            )
          val feedback =
            record
              .getValue("feedback")
              .jsonObject
              .changed(
                "block_ratings",
                JsonArray(listOf(rating)),
              )
          record.changed("feedback", feedback)
        },
      )
      .forEach { assertInvalidAndUnchanged(before, it) }
  }

  @Test
  fun `duplicate set log keys and metcon result blocks are rejected`() = runTest {
    val before = seedData()
    val exported = service.export()
    listOf(
        withChangedEntry(exported, "workouts") { record ->
          val logs = record.getValue("set_logs").jsonArray
          record.changed("set_logs", JsonArray(logs + logs[0]))
        },
        withChangedEntry(exported, "workouts") { record ->
          val results = record.getValue("metcon_results").jsonArray
          record.changed("metcon_results", JsonArray(results + results[0]))
        },
      )
      .forEach { assertInvalidAndUnchanged(before, it) }
  }

  @Test
  fun `generated workouts carrying facts are rejected`() = runTest {
    val before = seedData()
    val exported = service.export()
    listOf("set_logs", "metcon_results", "completed_blocks").forEach { key ->
      assertInvalidAndUnchanged(before, oldGeneratedExport(exported, key))
    }
  }

  @Test
  fun `old generated export with a stale start stamp imports without it`() = runTest {
    seedData()
    val result = service.import(oldGeneratedExport(service.export()))

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 2),
      result,
    )
    assertNull(workouts.all().single().startedAt)
  }

  @Test
  fun `journal nanoseconds normalize to milliseconds and exports stay stable`() = runTest {
    seedData()
    val exported = service.export()
    val withNanos = at(10).toString().removeSuffix("Z") + ".123456789Z"
    val expected = Instant.fromEpochMilliseconds(Instant.parse(withNanos).toEpochMilliseconds())
    val file =
      withChangedEntry(exported, "journal") { it.changed("created_at", JsonPrimitive(withNanos)) }

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 1, journalEntries = 2),
      capturingService.import(file),
    )
    assertEquals(expected, capturingJournal.imported[0].createdAt)
    val first = rootOf(capturingService.export())
    assertEquals(
      JsonPrimitive(expected.toString()),
      first.getValue("journal").jsonArray[0].jsonObject.getValue("created_at"),
    )
    assertEquals(first, rootOf(capturingService.export()))
  }

  @Test
  fun `a delete after an import lowers the restored journal count`() = runTest {
    val ids =
      List(3) { index ->
        workouts.createGenerated(plan("session $index"), null, 3, at(index)).also {
          workouts.complete(it, Feedback(7, null, emptyMap()), at(index))
        }
      }
    journal.save(CoachJournalEntry("Synthetic summary.", at(10), 2))
    val exported = service.export()
    clearData()
    assertTrue(service.import(exported) is ImportResult.Imported)

    workouts.delete(ids[2])
    assertEquals(2, journal.latest()?.coveredCompletedCount)
    workouts.delete(ids[0])
    assertEquals(1, journal.latest()?.coveredCompletedCount)
    workouts.delete(ids[1])
    assertEquals(0, journal.latest()?.coveredCompletedCount)
  }
}

/** Sees the entries the import hands to the store, before Room truncates their timestamps. */
private class CapturingJournal(private val delegate: CoachJournalRepository) :
  CoachJournalRepository {
  var imported: List<CoachJournalEntry> = emptyList()
    private set

  override fun observeLatest() = delegate.observeLatest()

  override suspend fun latest() = delegate.latest()

  override suspend fun <T> latestWith(read: suspend () -> T) = delegate.latestWith(read)

  override suspend fun save(entry: CoachJournalEntry) = delegate.save(entry)

  override suspend fun saveCovering(entry: CoachJournalEntry, workoutIds: Set<String>) =
    delegate.saveCovering(entry, workoutIds)

  override suspend fun all() = delegate.all()

  override suspend fun replaceAll(entries: List<CoachJournalEntry>) {
    imported = entries
    delegate.replaceAll(entries)
  }
}

private fun rootOf(text: String): JsonObject = DbJson.parseToJsonElement(text).jsonObject

private fun withField(text: String, key: String, value: JsonElement): String =
  JsonObject(rootOf(text).toMap() + (key to value)).toString()

private fun withoutField(text: String, key: String): String =
  JsonObject(rootOf(text).toMap() - key).toString()

private fun withArray(text: String, key: String, values: List<JsonElement>): String =
  JsonObject(rootOf(text).toMap() + (key to JsonArray(values))).toString()

private fun invalidMessage(result: ImportResult): String =
  (result as? ImportResult.Invalid)?.message ?: error("Expected Invalid, got $result")

private fun JsonObject.changed(key: String, value: JsonElement): JsonObject =
  JsonObject(toMap() + (key to value))

private fun JsonObject.changedFirstInArray(
  key: String,
  change: (JsonObject) -> JsonObject,
): JsonObject = changed(key, JsonArray(getValue(key).jsonArray.replaced(0, change)))

private fun JsonArray.replaced(index: Int, change: (JsonObject) -> JsonObject): JsonArray =
  JsonArray(mapIndexed { i, element -> if (i == index) change(element.jsonObject) else element })

private fun withChangedEntry(
  text: String,
  key: String,
  change: (JsonObject) -> JsonObject,
): String = withArray(text, key, rootOf(text).getValue(key).jsonArray.replaced(0, change))

/** A completed export rewritten into an old-style generated one, optionally keeping a fact. */
private fun oldGeneratedExport(text: String, factKey: String? = null): String =
  withChangedEntry(text, "workouts") { record ->
    val generated =
      record
        .changed("status", JsonPrimitive("generated"))
        .changed("feedback", JsonNull)
        .changed("completed_at", JsonNull)
        .changed("set_logs", JsonArray(emptyList()))
        .changed("metcon_results", JsonArray(emptyList()))
        .changed("completed_blocks", JsonArray(emptyList()))
    factKey?.let { generated.changed(it, record.getValue(it)) } ?: generated
  }
