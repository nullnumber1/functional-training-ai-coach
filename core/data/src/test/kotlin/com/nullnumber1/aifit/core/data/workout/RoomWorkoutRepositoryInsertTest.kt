package com.nullnumber1.aifit.core.data.workout

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The legacy insertion path keeps child rows and truncates times like every other write. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomWorkoutRepositoryInsertTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val repo = RoomWorkoutRepository(db)

  @After fun close() = db.close()

  @Test
  fun `insertIfAbsent writes child rows once and never overwrites an existing id`() = runTest {
    val nanos = Instant.parse("2026-12-05T09:00:00.123456789Z")
    val edit = Edit(nanos, EditSource.Manual, "Synthetic feedback.", plan("before"), plan("after"))
    val record =
      WorkoutRecord(
        id = "legacy",
        createdAt = nanos,
        status = WorkoutStatus.Completed,
        checkin = null,
        plan = plan("after"),
        promptVersion = 0,
        edits = listOf(edit),
        setLogs = listOf(SetLog(0, 0, 0, 40.0, 5, null, true)),
        metconResults = listOf(MetconResult(1, 3, null, null, false)),
        feedback = Feedback(7, null, emptyMap()),
        completedAt = nanos,
      )
    val storedRecord =
      record.copy(
        createdAt = nanos.toStoredPrecision(),
        completedAt = nanos.toStoredPrecision(),
        edits = listOf(edit.copy(at = nanos.toStoredPrecision())),
      )

    assertTrue(repo.insertIfAbsent(record))
    assertEquals(storedRecord, repo.get("legacy"))
    assertEquals(listOf("legacy"), repo.recent(10).map { it.id })

    assertFalse(repo.insertIfAbsent(record.copy(plan = plan("overwrite"))))
    assertEquals(storedRecord, repo.get("legacy"))
  }

  @Test
  fun `generated workout stores the checkin place in its own row`() = runTest {
    val checkin = Checkin(60, null, emptyList(), null, "home")
    val id =
      repo.createGenerated(
        plan("generated"),
        checkin,
        1,
        Instant.parse("2026-12-14T10:00:00Z"),
      )

    assertEquals("home", db.workoutDao().get(id)!!.workout.placeId)
    assertEquals("home", repo.get(id)!!.checkin!!.placeId)
  }

  @Test
  fun `implicit generation stores the place without inventing a checkin`() = runTest {
    val id =
      repo.createGenerated(
        plan("implicit"),
        null,
        1,
        Instant.parse("2026-12-14T10:00:00Z"),
        placeId = "home",
      )

    assertNull(repo.get(id)!!.checkin)
    assertEquals("home", db.workoutDao().get(id)!!.workout.placeId)
  }

  @Test
  fun `an implicit place survives an export import round trip`() = runTest {
    val id =
      repo.createGenerated(
        plan("implicit"),
        null,
        1,
        Instant.parse("2026-12-14T10:00:00Z"),
        placeId = "home",
      )
    val exported = repo.all()

    repo.replaceAll(exported)

    assertEquals("home", repo.get(id)!!.placeId)
    assertNull(repo.get(id)!!.checkin)
    assertEquals("home", db.workoutDao().get(id)!!.workout.placeId)
  }

  @Test
  fun `a run session leaves an existing generated workout untouched`() = runTest {
    val at = Instant.parse("2026-12-14T10:00:00Z")
    val generated = repo.createGenerated(plan("generated"), null, 1, at)

    val run = repo.createRunSession(plan("run"), "park", at)

    assertEquals(WorkoutStatus.Generated, repo.get(generated)!!.status)
    val record = repo.get(run)!!
    assertEquals(WorkoutStatus.InProgress, record.status)
    assertEquals(0, record.promptVersion)
    assertEquals(at.toStoredPrecision(), record.startedAt)
    assertEquals("park", record.placeId)
    assertNull(record.checkin)
  }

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
            items = listOf(Item("synthetic_1", null, 3, 10, null, null, null, null, null, null)),
            note = null,
          ),
          Block(
            kind = BlockKind.Metcon,
            format = BlockFormat.Amrap,
            timer = TimerSpec(600, null, null, null, null, null),
            items = emptyList(),
            note = null,
          ),
        ),
    )
}
