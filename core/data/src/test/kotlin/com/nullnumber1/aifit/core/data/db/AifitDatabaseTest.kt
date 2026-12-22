package com.nullnumber1.aifit.core.data.db

import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AifitDatabaseTest {

  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val workouts = db.workoutDao()
  private val logs = db.workoutLogDao()
  private val edits = db.workoutEditDao()

  @After fun close() = db.close()

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private fun plan(title: String) =
    WorkoutPlan(
      title = title,
      rationale = "Synthetic plan.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(
            kind = BlockKind.Metcon,
            format = BlockFormat.Amrap,
            timer = TimerSpec(600, null, null, null, null, null),
            items = emptyList(),
            note = null,
          ),
        ),
    )

  private fun workout(id: String, status: WorkoutStatus, minute: Int) =
    WorkoutEntity(
      id = id,
      createdAt = at(minute),
      status = status,
      checkin = null,
      plan = plan(id),
      promptVersion = 1,
      completedAt = if (status == WorkoutStatus.Completed) at(minute + 50) else null,
      completedBlocks = emptySet(),
    )

  @Test
  fun `workout with every child row round trips`() = runTest {
    val workout =
      workout("w1", WorkoutStatus.Completed, 0)
        .copy(checkin = Checkin(40, 3, listOf(BodyArea.Knees), "note"), completedBlocks = setOf(0))
    val edit =
      WorkoutEditEntity(1, "w1", at(5), EditSource.AiFeedback, "less", plan("a"), plan("b"))
    val setLog = SetLogEntity("w1", 0, 1, 2, 42.5, 5, null, true)
    val metcon = MetconResultEntity("w1", 0, 4, 7, null, false)
    val feedback =
      FeedbackEntity(
        "w1",
        8,
        "fine",
        mapOf(0 to BlockRating.Hard),
        listOf(FollowUpTurn("How much weight?", "42.5 kg")),
      )

    workouts.insert(workout)
    edits.insert(edit)
    logs.upsertSetLog(setLog)
    logs.upsertMetconResult(metcon)
    logs.upsertFeedback(feedback)

    assertEquals(
      WorkoutWithDetails(workout, listOf(edit), listOf(setLog), listOf(metcon), feedback),
      workouts.get("w1"),
    )
  }

  @Test
  fun `columns hold epoch millis, serial names and json`() = runTest {
    workouts.insert(workout("w1", WorkoutStatus.InProgress, 0).copy(completedBlocks = setOf(1, 0)))

    db.openHelper.readableDatabase
      .query("SELECT status, created_at, completed_blocks_json FROM workout")
      .use { cursor ->
        cursor.moveToFirst()
        assertEquals("in_progress", cursor.getString(0))
        assertEquals(at(0).toEpochMilliseconds(), cursor.getLong(1))
        assertEquals(setOf(0, 1), DbJson.decodeFromString<Set<Int>>(cursor.getString(2)))
      }
  }

  @Test
  fun `next prefers in progress and generated workouts collapse to one`() = runTest {
    workouts.insert(workout("old", WorkoutStatus.Generated, 0))
    workouts.insert(workout("new", WorkoutStatus.Generated, 10))
    assertEquals("new", workouts.observeNext().first()?.workout?.id)

    workouts.insert(workout("active", WorkoutStatus.InProgress, 5))
    assertEquals("active", workouts.observeNext().first()?.workout?.id)

    workouts.cancelGeneratedExcept("new")
    assertEquals(WorkoutStatus.Cancelled, workouts.get("old")?.workout?.status)
    assertEquals(WorkoutStatus.Generated, workouts.get("new")?.workout?.status)
  }

  @Test
  fun `recent lists completed by completion time and counts them`() = runTest {
    workouts.insert(workout("a", WorkoutStatus.Completed, 0))
    workouts.insert(workout("b", WorkoutStatus.Completed, 100))
    workouts.insert(workout("c", WorkoutStatus.Cancelled, 200))

    assertEquals(listOf("b"), workouts.recent(1).map { it.workout.id })
    assertEquals(2, workouts.completedCount())
    assertEquals(listOf("a", "b", "c"), workouts.all().map { it.workout.id })
    assertEquals(listOf("c", "b", "a"), workouts.observeAll().first().map { it.workout.id })
  }

  @Test
  fun `set log and metcon result are upserted by their keys`() = runTest {
    workouts.insert(workout("w1", WorkoutStatus.InProgress, 0))
    logs.upsertSetLog(SetLogEntity("w1", 0, 0, 0, 40.0, 5, null, false))
    logs.upsertSetLog(SetLogEntity("w1", 0, 0, 0, 45.0, 5, null, true))
    logs.upsertMetconResult(MetconResultEntity("w1", 0, 3, null, null, false))
    logs.upsertMetconResult(MetconResultEntity("w1", 0, 4, 2, null, false))

    val details = workouts.get("w1")
    assertEquals(listOf(SetLogEntity("w1", 0, 0, 0, 45.0, 5, null, true)), details?.setLogs)
    assertEquals(listOf(MetconResultEntity("w1", 0, 4, 2, null, false)), details?.metconResults)
  }

  @Test
  fun `deleting workouts deletes their child rows`() = runTest {
    workouts.insert(workout("w1", WorkoutStatus.Completed, 0))
    edits.insert(
      WorkoutEditEntity(0, "w1", at(1), EditSource.Manual, null, plan("a"), plan("b")),
    )
    logs.upsertSetLog(SetLogEntity("w1", 0, 0, 0, null, 10, null, true))
    logs.upsertMetconResult(MetconResultEntity("w1", 0, null, null, 300, true))
    logs.upsertFeedback(FeedbackEntity("w1", 5, null, emptyMap()))

    workouts.deleteAll()

    val tables = listOf("workout_edit", "set_log", "metcon_result", "feedback")
    tables.forEach { table ->
      db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
        it.moveToFirst()
        assertEquals(0, it.getInt(0), table)
      }
    }
  }

  @Test
  fun `custom exercises round trip`() = runTest {
    val dao = db.catalogDao()
    val exercise =
      CustomExerciseEntity(
        id = "custom_sled_push",
        name = "Sled push",
        pattern = MovementPattern.Locomotion,
        equipment = listOf(Equipment.Bodyweight, Equipment.Box),
        description = "Push the sled.",
        createdAt = at(0),
      )

    dao.insert(listOf(exercise))

    assertEquals(listOf(exercise), dao.custom())
    assertEquals(listOf(exercise), dao.observeCustom().first())
    assertEquals(listOf("custom_sled_push"), dao.ids())
    dao.deleteAll()
    assertEquals(emptyList(), dao.custom())
  }

  @Test
  fun `custom exercises with equal created_at are ordered by id`() = runTest {
    val dao = db.catalogDao()
    fun row(id: String, name: String) =
      CustomExerciseEntity(
        id = id,
        name = name,
        pattern = MovementPattern.Core,
        equipment = listOf(Equipment.Bodyweight),
        description = "Synthetic instruction.",
        createdAt = at(0),
      )
    // Insertion order is b then a; only the id tie-breaker makes the read order stable.
    dao.insert(listOf(row("custom_b", "B"), row("custom_a", "A")))

    assertEquals(listOf("custom_a", "custom_b"), dao.custom().map { it.id })
    assertEquals(listOf("custom_a", "custom_b"), dao.observeCustom().first().map { it.id })
  }

  @Test
  fun `a fresh database starts with one gym and the full default inventory`() = runTest {
    val fresh =
      Room.inMemoryDatabaseBuilder(
          ApplicationProvider.getApplicationContext(),
          AifitDatabase::class.java,
        )
        .addCallback(AifitDatabase.CREATE_GYM)
        .allowMainThreadQueries()
        .build()
    try {
      val dao = fresh.placeDao()
      val gym = dao.all().single()
      val expected: Map<EquipmentRef, EquipmentStatus> =
        DefaultInventory.statuses.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) }

      assertEquals(DefaultInventory.GYM_ID, gym.id)
      assertEquals("Gym", gym.name)
      assertEquals(PlaceType.Gym, gym.type)
      assertNull(gym.lat)
      assertNull(gym.lon)
      assertEquals(false, gym.weatherMatters)
      assertEquals(expected, dao.items(gym.id).associate { it.ref to it.status })

      val observed = RoomPlaceRepository(dao).observeAll().first()
      assertEquals(listOf(gym.id), observed.map { it.id })
      assertEquals(expected, observed.single().inventory)
    } finally {
      fresh.close()
    }
  }

  @Test
  fun `place equipment is upserted by place and reference`() = runTest {
    val dao = db.placeDao()
    val place = PlaceEntity(id = "gym", name = "Gym", type = PlaceType.Gym)
    dao.upsert(place)
    val item =
      PlaceEquipmentEntity("gym", EquipmentRef.BuiltIn(Equipment.Rings), EquipmentStatus.Unverified)
    dao.upsertItem(item)
    val updated = item.copy(status = EquipmentStatus.Available)
    dao.upsertItem(updated)

    assertEquals(listOf(updated), dao.items("gym"))
    assertEquals(listOf(updated), dao.observeItems().first())
    dao.deleteItems("gym")
    assertEquals(emptyList(), dao.items("gym"))
  }

  @Test
  fun `place replacement rolls back when an insert conflicts`() = runTest {
    val dao = db.placeDao()
    val place = PlaceEntity(id = "gym", name = "Gym", type = PlaceType.Gym)
    val old =
      PlaceEquipmentEntity("gym", EquipmentRef.BuiltIn(Equipment.Rings), EquipmentStatus.Available)
    dao.replace(place, listOf(old))

    // A duplicate key would be absorbed by upsert; this synthetic trigger fails one insert for
    // real.
    db.openHelper.writableDatabase.execSQL(
      "CREATE TRIGGER reject_barbell BEFORE INSERT ON `place_equipment` " +
        "WHEN NEW.equipment_ref = 'builtin:barbell' " +
        "BEGIN SELECT RAISE(ABORT, 'synthetic conflict'); END",
    )

    assertFailsWith<SQLiteException> {
      dao.replace(
        place,
        listOf(
          PlaceEquipmentEntity(
            "gym",
            EquipmentRef.BuiltIn(Equipment.Dumbbell),
            EquipmentStatus.Available,
          ),
          PlaceEquipmentEntity(
            "gym",
            EquipmentRef.BuiltIn(Equipment.Barbell),
            EquipmentStatus.Missing,
          ),
        ),
      )
    }

    assertEquals(listOf(old), dao.items("gym"))
  }

  @Test
  fun `profile is a single overwritten row`() = runTest {
    val dao = db.profileDao()
    assertNull(dao.get())

    dao.upsert(ProfileEntity(seed = "first", frequencyPerWeek = 2))
    dao.upsert(ProfileEntity(seed = "second", frequencyPerWeek = 3))

    assertEquals(ProfileEntity(ProfileEntity.ID, "second", 3), dao.get())
    assertEquals(dao.get(), dao.observe().first())
  }

  @Test
  fun `coach journal keeps history and reports the newest entry`() = runTest {
    val dao = db.coachJournalDao()
    dao.insert(
      listOf(
        CoachJournalEntity(text = "later", createdAt = at(10), coveredCompletedCount = 2),
        CoachJournalEntity(text = "first", createdAt = at(0), coveredCompletedCount = 1),
      ),
    )

    assertEquals("later", dao.latest()?.text)
    assertEquals("later", dao.observeLatest().first()?.text)
    assertEquals(listOf("first", "later"), dao.all().map { it.text })
    dao.deleteAll()
    assertNull(dao.latest())
  }
}
