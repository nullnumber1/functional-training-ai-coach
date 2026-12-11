package com.nullnumber1.aifit.core.data.workout

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.data.db.MetconResultEntity
import com.nullnumber1.aifit.core.data.db.SetLogEntity
import com.nullnumber1.aifit.core.data.db.WorkoutEditEntity
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.FrozenBlockEditException
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomWorkoutRepositoryTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private var idCounter = 0
  private val clock = TestClock(at(0))
  private val repo = RoomWorkoutRepository(db, clock = clock) { "w${++idCounter}" }

  @After fun close() = db.close()

  @Test
  fun `place names come from the place repository`() = runTest {
    val places = RoomPlaceRepository(db.placeDao())
    places.upsert(Place("gym", "Gym", PlaceType.Gym))
    places.upsert(Place("park-1", "Outdoor park", PlaceType.OutdoorPark))
    val withPlaces = RoomWorkoutRepository(db, clock = clock, places = places)

    assertEquals(
      mapOf("gym" to "Gym", "park-1" to "Outdoor park"),
      withPlaces.observePlaceNames().first(),
    )
    assertEquals(emptyMap(), repo.observePlaceNames().first())
  }

  private class TestClock(var now: Instant) : Clock {
    override fun now(): Instant = now
  }

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private val checkin = Checkin(40, 4, listOf(BodyArea.Knees), "Synthetic note.")
  private val feedback = Feedback(7, "Synthetic session.", mapOf(0 to BlockRating.Ok))

  private fun item(id: String, reps: Int) =
    Item(id, null, 3, reps, null, null, null, null, null, null)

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
            items = listOf(item("synthetic_1", 10), item("synthetic_2", 8)),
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

  @Test
  fun `createGenerated stores a complete record and cancels the previous generated one`() =
    runTest {
      val firstPlan = plan("first")
      val first = repo.createGenerated(firstPlan, checkin, 3, at(0))

      assertEquals("w1", first)
      assertEquals(
        WorkoutRecord(
          id = first,
          createdAt = at(0),
          status = WorkoutStatus.Generated,
          checkin = checkin,
          plan = firstPlan,
          promptVersion = 3,
          edits = emptyList(),
          setLogs = emptyList(),
          metconResults = emptyList(),
          feedback = null,
          completedAt = null,
        ),
        repo.get(first),
      )

      val second = repo.createGenerated(plan("second"), null, 4, at(10))
      assertEquals(WorkoutStatus.Cancelled, repo.get(first)?.status)
      assertEquals(WorkoutStatus.Generated, repo.get(second)?.status)
      assertEquals(second, repo.observeNext().first()?.id)
    }

  @Test
  fun `observers read newest first and prefer an in progress workout`() = runTest {
    val older = repo.createGenerated(plan("older"), null, 1, at(0))
    repo.start(older)
    val newer = repo.createGenerated(plan("newer"), null, 1, at(10))

    assertEquals(older, repo.observeNext().first()?.id)
    assertEquals(listOf(newer, older), repo.observeAll().first().map { it.id })
    assertEquals(WorkoutStatus.InProgress, repo.observe(older).first()?.status)
    assertNull(repo.observe("missing").first())
    assertNull(repo.get("missing"))
  }

  @Test
  fun `start stamps startedAt once and later writes keep it`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    assertNull(repo.get(id)?.startedAt)

    clock.now = at(3)
    repo.start(id)
    assertEquals(at(3), repo.get(id)?.startedAt)

    clock.now = at(7)
    repo.start(id)
    repo.logSet(id, SetLog(0, 0, 0, 40.0, 5, null, true))
    assertEquals(at(3), repo.get(id)?.startedAt)

    repo.complete(id, feedback, at(20))
    assertEquals(at(3), repo.get(id)?.startedAt)
  }

  @Test
  fun `applyEdit keeps both plan snapshots and rejects stale or terminal edits`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    val secondPlan = plan("b")
    val edit = Edit(at(1), EditSource.Manual, null, plan("a"), secondPlan)
    repo.applyEdit(id, edit)

    assertEquals(secondPlan, repo.get(id)?.plan)
    assertEquals(listOf(edit), repo.get(id)?.edits)
    assertEquals(plan("a"), repo.get(id)?.edits?.first()?.before)

    assertFailsWith<IllegalStateException> { repo.applyEdit(id, edit) }
    val thirdPlan = plan("c")
    val aiEdit = Edit(at(2), EditSource.AiFeedback, "less", secondPlan, thirdPlan)
    repo.applyEdit(id, aiEdit)
    assertEquals(listOf(edit, aiEdit), repo.get(id)?.edits)

    repo.cancel(id)
    assertFailsWith<IllegalStateException> {
      repo.applyEdit(id, Edit(at(3), EditSource.Manual, null, thirdPlan, plan("d")))
    }
  }

  @Test
  fun `edits stay in insertion order when at goes backwards`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    val laterEdit = Edit(at(10), EditSource.Manual, null, plan("a"), plan("b"))
    repo.applyEdit(id, laterEdit)
    val earlierEdit = Edit(at(1), EditSource.Manual, null, plan("b"), plan("c"))
    repo.applyEdit(id, earlierEdit)

    val record = repo.get(id)!!
    assertEquals(listOf(laterEdit, earlierEdit), record.edits)
    assertEquals(plan("a"), record.edits.first().before)
    assertEquals(plan("c"), record.plan)
  }

  @Test
  fun `applyEdit cannot remove or reorder a completed block`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)
    repo.markBlockCompleted(id, 1)
    val before = plan("a")

    val removed =
      assertFailsWith<FrozenBlockEditException> {
        repo.applyEdit(
          id,
          Edit(at(1), EditSource.Manual, null, before, before.copy(blocks = before.blocks.drop(1))),
        )
      }
    val reordered =
      assertFailsWith<FrozenBlockEditException> {
        repo.applyEdit(
          id,
          Edit(
            at(1),
            EditSource.Manual,
            null,
            before,
            before.copy(blocks = before.blocks.reversed()),
          ),
        )
      }

    assertEquals(1, removed.blockIndex)
    assertEquals(1, reordered.blockIndex)
    val after = before.copy(title = "edited")
    repo.applyEdit(id, Edit(at(2), EditSource.Manual, null, before, after))
    assertEquals(after, repo.get(id)?.plan)
    assertEquals(setOf(1), repo.get(id)?.completedBlocks)
  }

  @Test
  fun `a metcon result freezes its block against reordering`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)
    repo.saveMetconResult(id, MetconResult(1, 3, 0, null, false))
    val before = plan("a")

    val error =
      assertFailsWith<FrozenBlockEditException> {
        repo.applyEdit(
          id,
          Edit(
            at(1),
            EditSource.Manual,
            null,
            before,
            before.copy(blocks = before.blocks.reversed()),
          ),
        )
      }

    assertEquals(1, error.blockIndex)
    assertEquals(before, repo.get(id)?.plan)
  }

  @Test
  fun `a logged set freezes its block against removal`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)
    val log = SetLog(0, 0, 0, 40.0, 5, null, true)
    repo.logSet(id, log)
    val before = plan("a")

    val error =
      assertFailsWith<FrozenBlockEditException> {
        repo.applyEdit(
          id,
          Edit(at(1), EditSource.Manual, null, before, before.copy(blocks = before.blocks.drop(1))),
        )
      }

    assertEquals(0, error.blockIndex)
    assertEquals(before, repo.get(id)?.plan)
    assertEquals(listOf(log), repo.get(id)?.setLogs)
  }

  @Test
  fun `a run set log keeps its measured distance and time`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)
    val log = SetLog(0, 0, 0, null, null, 690, true, 2_100.0)

    repo.logSet(id, log)

    assertEquals(listOf(log), repo.get(id)?.setLogs)
  }

  @Test
  fun `a block with a logged set is frozen as a whole`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)
    val log = SetLog(0, 0, 0, 40.0, 5, null, true)
    repo.logSet(id, log)
    val before = plan("a")
    val extra = item("synthetic_extra", 6)
    val appended =
      before.copy(
        blocks =
          listOf(
            before.blocks[0].copy(items = before.blocks[0].items + extra),
            before.blocks[1],
          ),
      )

    val error =
      assertFailsWith<FrozenBlockEditException> {
        repo.applyEdit(id, Edit(at(1), EditSource.Manual, null, before, appended))
      }
    assertEquals(0, error.blockIndex)
    assertEquals(before, repo.get(id)?.plan)
    assertEquals(listOf(log), repo.get(id)?.setLogs)

    val unlocked =
      before.copy(
        blocks =
          listOf(
            before.blocks[0],
            before.blocks[1].copy(timer = TimerSpec(null, 900, null, null, null, null)),
          ),
      )
    repo.applyEdit(id, Edit(at(2), EditSource.Manual, null, before, unlocked))

    assertEquals(unlocked, repo.get(id)?.plan)
  }

  @Test
  fun `a logged position and a completed block keep their items`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)
    val log = SetLog(0, 1, 2, 40.0, 5, null, true)
    repo.logSet(id, log)
    val before = plan("a")
    val items = before.blocks[0].items
    val retyped =
      before.copy(
        blocks =
          listOf(
            before.blocks[0].copy(
              items = listOf(items[0], items[1].copy(exerciseId = "synthetic_changed")),
            ),
            before.blocks[1],
          ),
      )

    val loggedError =
      assertFailsWith<FrozenBlockEditException> {
        repo.applyEdit(id, Edit(at(1), EditSource.Manual, null, before, retyped))
      }
    assertEquals(0, loggedError.blockIndex)
    assertEquals(before, repo.get(id)?.plan)

    repo.markBlockCompleted(id, 0)
    val doseChanged =
      before.copy(
        blocks =
          listOf(
            before.blocks[0].copy(items = listOf(items[0].copy(reps = 99), items[1])),
            before.blocks[1],
          ),
      )
    val completedError =
      assertFailsWith<FrozenBlockEditException> {
        repo.applyEdit(id, Edit(at(2), EditSource.Manual, null, before, doseChanged))
      }
    assertEquals(0, completedError.blockIndex)
    assertEquals(before, repo.get(id)?.plan)
  }

  @Test
  fun `status transitions guard illegal operations`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    assertFailsWith<IllegalStateException> { repo.markBlockCompleted(id, 0) }
    assertFailsWith<IllegalStateException> { repo.logSet(id, SetLog(0, 0, 0, 40.0, 5, null, true)) }
    assertFailsWith<IllegalStateException> {
      repo.saveMetconResult(id, MetconResult(1, 2, null, null, false))
    }

    repo.start(id)
    repo.start(id)
    assertEquals(WorkoutStatus.InProgress, repo.get(id)?.status)

    repo.complete(id, feedback, at(20))
    val done = repo.get(id)!!
    assertEquals(WorkoutStatus.Completed, done.status)
    assertEquals(at(20), done.completedAt)
    assertEquals(feedback, done.feedback)
    assertFailsWith<IllegalStateException> { repo.start(id) }
    assertFailsWith<IllegalStateException> { repo.cancel(id) }
    assertFailsWith<IllegalStateException> { repo.complete(id, feedback, at(21)) }
    assertFailsWith<IllegalStateException> { repo.logSet(id, SetLog(0, 0, 0, 40.0, 5, null, true)) }

    val cancelled = repo.createGenerated(plan("b"), null, 1, at(30))
    repo.cancel(cancelled)
    assertEquals(WorkoutStatus.Cancelled, repo.get(cancelled)?.status)
    assertFailsWith<IllegalStateException> { repo.start(cancelled) }
    assertFailsWith<IllegalStateException> { repo.complete(cancelled, feedback, at(40)) }
    assertFailsWith<IllegalStateException> { repo.start("missing") }
  }

  @Test
  fun `complete and cancel accept generated and in progress workouts`() = runTest {
    val generated = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.complete(generated, feedback, at(5))
    val completed = repo.get(generated)!!
    assertEquals(WorkoutStatus.Completed, completed.status)
    assertEquals(at(5), completed.completedAt)
    assertEquals(feedback, completed.feedback)

    val inProgress = repo.createGenerated(plan("b"), null, 1, at(10))
    repo.start(inProgress)
    repo.cancel(inProgress)
    assertEquals(WorkoutStatus.Cancelled, repo.get(inProgress)?.status)
    assertFailsWith<IllegalStateException> {
      repo.logSet(inProgress, SetLog(0, 0, 0, 40.0, 5, null, true))
    }
  }

  @Test
  fun `facts upsert by key and reject block indices outside the plan`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)

    repo.logSet(id, SetLog(0, 1, 2, 40.0, 5, null, false))
    repo.logSet(id, SetLog(0, 1, 2, 45.0, 6, null, true))
    repo.saveMetconResult(id, MetconResult(1, 3, null, null, false))
    repo.saveMetconResult(id, MetconResult(1, 4, 7, null, true))
    repo.markBlockCompleted(id, 0)
    repo.markBlockCompleted(id, 0)

    val record = repo.get(id)!!
    assertEquals(listOf(SetLog(0, 1, 2, 45.0, 6, null, true)), record.setLogs)
    assertEquals(listOf(MetconResult(1, 4, 7, null, true)), record.metconResults)
    assertEquals(setOf(0), record.completedBlocks)
    assertFailsWith<IllegalArgumentException> {
      repo.logSet(id, SetLog(9, 0, 0, null, 5, null, true))
    }
    assertFailsWith<IllegalArgumentException> {
      repo.saveMetconResult(id, MetconResult(9, null, null, 60, false))
    }
    assertFailsWith<IllegalArgumentException> { repo.markBlockCompleted(id, 9) }
  }

  @Test
  fun `logSet rejects item indices outside the block`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(id)

    assertFailsWith<IllegalArgumentException> {
      repo.logSet(id, SetLog(0, 2, 0, 40.0, 5, null, true))
    }
    assertFailsWith<IllegalArgumentException> {
      repo.logSet(id, SetLog(1, 0, 0, null, 5, null, true))
    }
    val valid = SetLog(0, 1, 0, 40.0, 5, null, true)
    repo.logSet(id, valid)
    assertEquals(listOf(valid), repo.get(id)?.setLogs)
  }

  @Test
  fun `recent and count use completion time while all uses creation time`() = runTest {
    val a = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(a)
    repo.complete(a, feedback, at(30))
    val b = repo.createGenerated(plan("b"), null, 1, at(10))
    repo.start(b)
    repo.complete(b, feedback, at(20))
    val c = repo.createGenerated(plan("c"), null, 1, at(40))

    assertEquals(listOf(a, b), repo.recent(2).map { it.id })
    assertEquals(2, repo.completedCount())
    assertEquals(listOf(a, b, c), repo.all().map { it.id })
  }

  @Test
  fun `a record with every field round trips through Room`() = runTest {
    val id = repo.createGenerated(plan("a"), checkin, 5, at(0))
    val edited = plan("edited")
    val edit = Edit(at(1), EditSource.Manual, null, plan("a"), edited)
    repo.applyEdit(id, edit)
    repo.start(id)
    repo.markBlockCompleted(id, 0)
    val setLog = SetLog(0, 1, 0, 50.0, 8, null, true)
    val metcon = MetconResult(1, 5, 3, null, false)
    repo.logSet(id, setLog)
    repo.saveMetconResult(id, metcon)
    repo.complete(id, feedback, at(25))

    assertEquals(
      WorkoutRecord(
        id = id,
        createdAt = at(0),
        status = WorkoutStatus.Completed,
        checkin = checkin,
        plan = edited,
        promptVersion = 5,
        edits = listOf(edit),
        setLogs = listOf(setLog),
        metconResults = listOf(metcon),
        feedback = feedback,
        completedAt = at(25),
        completedBlocks = setOf(0),
        startedAt = at(0),
      ),
      repo.get(id),
    )
  }

  @Test
  fun `delete removes one workout with all child rows and keeps the others`() = runTest {
    val kept = repo.createGenerated(plan("kept"), null, 1, at(0))
    repo.start(kept)
    val keptLog = SetLog(0, 0, 0, 30.0, 5, null, true)
    repo.logSet(kept, keptLog)

    val removed = repo.createGenerated(plan("removed"), null, 1, at(10))
    repo.start(removed)
    val edit = Edit(at(11), EditSource.Manual, null, plan("removed"), plan("edited"))
    repo.applyEdit(removed, edit)
    val log = SetLog(0, 1, 0, 40.0, 8, null, true)
    val metcon = MetconResult(1, 3, null, null, false)
    repo.logSet(removed, log)
    repo.saveMetconResult(removed, metcon)
    repo.complete(removed, feedback, at(20))

    val original = repo.get(removed)!!
    assertEquals(listOf(edit), original.edits)
    assertEquals(listOf(log), original.setLogs)
    assertEquals(listOf(metcon), original.metconResults)
    assertEquals(feedback, original.feedback)

    repo.delete(removed)

    assertNull(repo.get(removed))
    assertEquals(listOf(kept), repo.observeAll().first().map { it.id })
    val survivor = repo.get(kept)!!
    // The unrelated in-progress workout is not touched by creating a new generated one.
    assertEquals(WorkoutStatus.InProgress, survivor.status)
    assertEquals(listOf(keptLog), survivor.setLogs)
    val dbRows = db.openHelper.readableDatabase
    listOf("workout_edit", "set_log", "metcon_result", "feedback").forEach { table ->
      dbRows.query("SELECT COUNT(*) FROM $table WHERE workout_id = ?", arrayOf(removed)).use {
        it.moveToFirst()
        assertEquals(0, it.getInt(0), "$table must cascade on delete")
      }
    }
    dbRows.query("SELECT COUNT(*) FROM set_log WHERE workout_id = ?", arrayOf(kept)).use {
      it.moveToFirst()
      assertEquals(1, it.getInt(0))
    }
  }

  @Test
  fun `replaceAll swaps the whole history including child rows`() = runTest {
    val old = repo.createGenerated(plan("old"), null, 1, at(0))
    val edit = Edit(at(6), EditSource.AiFeedback, "note", plan("before"), plan("imported"))
    val imported =
      WorkoutRecord(
        id = "imported",
        createdAt = at(5),
        status = WorkoutStatus.Completed,
        checkin = checkin,
        plan = plan("imported"),
        promptVersion = 2,
        edits = listOf(edit),
        setLogs = listOf(SetLog(0, 0, 0, 30.0, 10, null, true)),
        metconResults = listOf(MetconResult(1, 4, 2, null, true)),
        feedback = feedback,
        completedAt = at(9),
        completedBlocks = setOf(0, 1),
      )
    val next =
      WorkoutRecord(
        id = "next",
        createdAt = at(10),
        status = WorkoutStatus.Generated,
        checkin = null,
        plan = plan("next"),
        promptVersion = 1,
        edits = emptyList(),
        setLogs = emptyList(),
        metconResults = emptyList(),
        feedback = null,
        completedAt = null,
      )

    repo.replaceAll(listOf(imported, next))

    assertEquals(listOf(imported, next), repo.all())
    assertEquals(listOf(next, imported), repo.observeAll().first())
    assertNull(repo.get(old))
    assertEquals(1, repo.completedCount())
    assertEquals(next, repo.observeNext().first())
  }

  @Test
  fun `replaceAll removes child rows of a workout with the same id`() = runTest {
    val id = repo.createGenerated(plan("a"), checkin, 1, at(0))
    val edit = Edit(at(1), EditSource.Manual, null, plan("a"), plan("b"))
    repo.applyEdit(id, edit)
    repo.start(id)
    val setLog = SetLog(0, 1, 0, 40.0, 8, null, true)
    val metcon = MetconResult(1, 3, null, null, false)
    repo.logSet(id, setLog)
    repo.saveMetconResult(id, metcon)
    repo.complete(id, feedback, at(20))

    val original = repo.get(id)!!
    assertEquals(listOf(edit), original.edits)
    assertEquals(listOf(setLog), original.setLogs)
    assertEquals(listOf(metcon), original.metconResults)
    assertEquals(feedback, original.feedback)

    val replacement =
      original.copy(
        edits = emptyList(),
        setLogs = emptyList(),
        metconResults = emptyList(),
      )
    repo.replaceAll(listOf(replacement))

    assertEquals(listOf(replacement), repo.all())
    assertEquals(replacement, repo.get(id))
  }

  @Test
  fun `relation child rows are sorted by their keys regardless of insertion order`() = runTest {
    val id = repo.createGenerated(plan("a"), null, 1, at(0))
    val edits = db.workoutEditDao()
    val logs = db.workoutLogDao()
    val before = plan("a")
    val after = plan("b")

    edits.insert(WorkoutEditEntity(0, id, at(2), EditSource.Manual, null, before, after))
    edits.insert(WorkoutEditEntity(0, id, at(0), EditSource.AiFeedback, "note", after, before))
    edits.insert(WorkoutEditEntity(0, id, at(1), EditSource.Manual, "first", before, after))
    edits.insert(WorkoutEditEntity(0, id, at(1), EditSource.Manual, "second", before, after))
    logs.upsertSetLog(SetLogEntity(id, 1, 0, 0, null, 5, null, true))
    logs.upsertSetLog(SetLogEntity(id, 0, 1, 1, 40.0, 5, null, true))
    logs.upsertSetLog(SetLogEntity(id, 0, 0, 2, 40.0, 5, null, true))
    logs.upsertMetconResult(MetconResultEntity(id, 1, 2, null, null, false))
    logs.upsertMetconResult(MetconResultEntity(id, 0, 4, null, null, false))

    val record = repo.get(id)!!
    // `set_log` and `metcon_result` have composite PKs on the columns the mapper sorts by
    // ((workout_id, block_index, item_index, set_index) and (workout_id, block_index)), so SQLite
    // already returns those rows in key order: their assertions cover the data, not the mapper's
    // sort. Edits have only an auto-generated id and were inserted at at(2), at(0), at(1), so the
    // chain order below is the real check that toRecord sorts the @Relation rows by id.
    assertEquals(
      listOf(at(2), at(0), at(1), at(1)),
      record.edits.map { it.at },
    )
    assertEquals(
      listOf("first", "second"),
      record.edits.filter { it.at == at(1) }.map { it.feedbackText },
    )
    assertEquals(
      listOf(Triple(0, 0, 2), Triple(0, 1, 1), Triple(1, 0, 0)),
      record.setLogs.map { Triple(it.blockIndex, it.itemIndex, it.setIndex) },
    )
    assertEquals(listOf(0, 1), record.metconResults.map { it.blockIndex })
  }

  @Test
  fun `import from json with nanoseconds exports millisecond timestamps`() = runTest {
    val source =
      WorkoutRecord(
        id = "nanos",
        createdAt = Instant.parse("2026-12-05T09:00:00Z"),
        status = WorkoutStatus.Completed,
        checkin = checkin,
        plan = plan("nanos"),
        promptVersion = 1,
        edits =
          listOf(
            Edit(
              Instant.parse("2026-12-05T09:10:00Z"),
              EditSource.Manual,
              null,
              plan("a"),
              plan("b"),
            ),
          ),
        setLogs = emptyList(),
        metconResults = emptyList(),
        feedback = feedback,
        completedAt = Instant.parse("2026-12-05T10:00:00Z"),
      )
    val withNanos =
      "[${DbJson.encodeToString(WorkoutRecord.serializer(), source)
        .replace("2026-12-05T09:00:00Z", "2026-12-05T09:00:00.123456789Z")
        .replace("2026-12-05T09:10:00Z", "2026-12-05T09:10:00.987654321Z")
        .replace("2026-12-05T10:00:00Z", "2026-12-05T10:00:00.111222333Z")}]"

    val imported = decodeImportedRecords(withNanos).single()
    assertEquals(Instant.parse("2026-12-05T09:00:00.123Z"), imported.createdAt)
    assertEquals(Instant.parse("2026-12-05T09:10:00.987Z"), imported.edits.single().at)

    repo.replaceAll(listOf(imported))

    val exported = DbJson.parseToJsonElement(DbJson.encodeToString(repo.all().single())).jsonObject
    assertEquals(
      "2026-12-05T09:00:00.123Z",
      exported.getValue("created_at").jsonPrimitive.content,
    )
    assertEquals(
      "2026-12-05T09:10:00.987Z",
      exported.getValue("edits").jsonArray[0].jsonObject.getValue("at").jsonPrimitive.content,
    )
    assertEquals(
      "2026-12-05T10:00:00.111Z",
      exported.getValue("completed_at").jsonPrimitive.content,
    )
    assertEquals(imported, repo.all().single())
  }
}
