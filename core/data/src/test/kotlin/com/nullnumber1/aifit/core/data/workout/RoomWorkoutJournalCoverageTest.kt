package com.nullnumber1.aifit.core.data.workout

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.journal.RoomCoachJournalRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The coach journal covers the oldest completed workouts; deleting one keeps its count true. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomWorkoutJournalCoverageTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private var idCounter = 0
  private val repo = RoomWorkoutRepository(db) { "w${++idCounter}" }
  private val journal = RoomCoachJournalRepository(db.coachJournalDao())

  @After fun close() = db.close()

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private fun plan() =
    WorkoutPlan(
      title = "Synthetic session",
      rationale = "Synthetic plan.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(
            kind = BlockKind.Strength,
            format = BlockFormat.Sets,
            timer = TimerSpec(null, null, null, null, null, null),
            items = listOf(Item("synthetic_1", null, 3, 8, null, null, null, null, null, null)),
            note = null,
          ),
        ),
    )

  private suspend fun generate(): String = repo.createGenerated(plan(), null, 1, at(idCounter))

  private suspend fun complete(): String {
    val id = generate()
    repo.complete(id, Feedback(6, null, emptyMap()), at(idCounter))
    return id
  }

  private suspend fun completeMany(count: Int): List<String> = List(count) { complete() }

  private suspend fun cover(count: Int) =
    journal.save(CoachJournalEntry("Synthetic journal.", at(1_000), count))

  private suspend fun covered(): Int? = journal.latest()?.coveredCompletedCount

  /** Completed workouts the next journal update would send, oldest first. */
  private suspend fun uncovered(): List<String> {
    val completed = repo.recent(Int.MAX_VALUE).map { it.id }
    return completed.take(completed.size - (covered() ?: 0)).asReversed()
  }

  @Test
  fun `deleting covered workouts leaves exactly the new ones uncovered`() = runTest {
    val old = completeMany(10)
    cover(10)

    listOf(old[0], old[4], old[9]).forEach { repo.delete(it) }
    assertEquals(7, covered())
    val new = completeMany(5)

    assertEquals(new, uncovered())
  }

  @Test
  fun `deleting an uncovered workout does not cover another one`() = runTest {
    val old = completeMany(5)
    cover(5)
    val new = completeMany(4)

    repo.delete(new[0])
    assertEquals(5, covered())
    assertEquals(new.drop(1), uncovered())

    // The newest covered workout is the boundary: it does lower the count.
    repo.delete(old.last())
    assertEquals(4, covered())
    assertEquals(new.drop(1), uncovered())
  }

  @Test
  fun `deleting a generated a cancelled or an unknown workout keeps the count`() = runTest {
    completeMany(5)
    cover(5)
    val cancelled = generate()
    repo.cancel(cancelled)
    val generated = generate()

    listOf(cancelled, generated, "unknown").forEach { id ->
      repo.delete(id)
      assertNull(repo.get(id))
      assertEquals(5, covered())
    }
  }

  @Test
  fun `a delete repairs a count above the number of completed workouts`() = runTest {
    val old = completeMany(6)
    cover(10)

    repo.delete(old[2])

    assertEquals(5, covered())
  }

  @Test
  fun `a delete changes only the current journal entry`() = runTest {
    val old = completeMany(10)
    val first = CoachJournalEntry("First journal.", at(500), 5)
    journal.save(first)
    cover(10)

    repo.delete(old[0])

    assertEquals(
      listOf(first, CoachJournalEntry("Synthetic journal.", at(1_000), 9)),
      journal.all(),
    )
  }

  @Test
  fun `a delete without a journal removes the workout`() = runTest {
    val old = completeMany(2)

    repo.delete(old[0])

    assertNull(journal.latest())
    assertEquals(listOf(old[1]), repo.recent(Int.MAX_VALUE).map { it.id })
  }
}
