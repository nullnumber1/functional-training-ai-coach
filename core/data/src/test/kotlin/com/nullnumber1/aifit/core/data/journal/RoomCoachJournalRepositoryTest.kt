package com.nullnumber1.aifit.core.data.journal

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.workout.RoomWorkoutRepository
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** How long the combined read waits for a deletion that must not finish inside it. */
private const val HELD_DELETION_MS = 500L

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomCoachJournalRepositoryTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val repo = RoomCoachJournalRepository(db)

  private val workouts = RoomWorkoutRepository(db)

  @After fun close() = db.close()

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private fun entry(text: String, minute: Int, covered: Int) =
    CoachJournalEntry(text, at(minute), covered)

  @Test
  fun `latest follows created time while history stays in ascending order`() = runTest {
    val oldest = entry("oldest", 0, 1)
    val middle = entry("middle", 5, 2)
    val newest = entry("newest", 10, 3)

    repo.save(newest)
    repo.save(oldest)
    repo.save(middle)

    assertEquals(newest, repo.latest())
    assertEquals(newest, repo.observeLatest().first())
    assertEquals(listOf(oldest, middle, newest), repo.all())
  }

  @Test
  fun `save appends an entry instead of replacing the previous one`() = runTest {
    val first = entry("first", 0, 1)
    val second = entry("second", 10, 2)
    repo.save(first)
    repo.save(second)

    assertEquals(listOf(first, second), repo.all())
    assertEquals(second, repo.latest())
  }

  @Test
  fun `saveCovering counts only the given workouts that are still completed`() = runTest {
    val completed = List(4) { complete(it) }
    val generated = generate(4)
    workouts.delete(completed[1])
    val covered = completed.take(3).toSet() + generated + "unknown"

    repo.saveCovering(entry("rewritten", 10, 3), covered)

    assertEquals(listOf(entry("rewritten", 10, 2)), repo.all())
  }

  @Test
  fun `saveCovering keeps the earlier entries and stores zero when nothing is left`() = runTest {
    val earlier = entry("earlier", 0, 1)
    repo.save(earlier)
    val deleted = complete(0)
    workouts.delete(deleted)
    complete(1)

    repo.saveCovering(entry("rewritten", 10, 1), setOf(deleted))

    assertEquals(
      listOf(earlier.copy(coveredCompletedCount = 0), entry("rewritten", 10, 0)),
      repo.all(),
    )
  }

  @Test
  fun `saveCovering accepts more ids than a query can take as parameters`() = runTest {
    val completed = List(2) { complete(it) }
    val many = List(40_000) { "synthetic-$it" }.toSet() + completed

    repo.saveCovering(entry("rewritten", 10, many.size), many)

    assertEquals(2, repo.latest()?.coveredCompletedCount)
  }

  @Test
  fun `a deletion that starts during the combined read waits for its end`() = runTest {
    val completed = List(5) { complete(it) }
    repo.save(entry("covers three", 10, 3))
    val test = this

    // Real time: a deletion that is not held back has to finish before the entry is read.
    val (latest, history) =
      withContext(Dispatchers.Default) {
        repo.latestWith {
          val history = workouts.recent(Int.MAX_VALUE)
          val deletion = test.launch(Dispatchers.Default) { workouts.delete(completed[0]) }
          withTimeoutOrNull(HELD_DELETION_MS) { deletion.join() }
          history
        }
      }

    assertEquals(5 to 3, history.size to latest?.coveredCompletedCount)
    test.coroutineContext.job.children.forEach { it.join() }
    val (after, left) = repo.latestWith { workouts.recent(Int.MAX_VALUE) }
    assertEquals(4 to 2, left.size to after?.coveredCompletedCount)
  }

  @Test
  fun `the combined read never mixes two sides of concurrent deletions`() = runTest {
    val covered = List(30) { complete(it) }
    val waiting = List(6) { complete(30 + it) }
    repo.save(entry("covers the oldest", 60, covered.size))

    withContext(Dispatchers.Default) {
      val deletions = launch { covered.forEach { workouts.delete(it) } }
      do {
        val last = deletions.isCompleted
        val (latest, history) = repo.latestWith { workouts.recent(Int.MAX_VALUE) }
        assertEquals(waiting.size, history.size - (latest?.coveredCompletedCount ?: 0))
      } while (!last)
    }

    assertEquals(waiting.toSet(), workouts.recent(Int.MAX_VALUE).map { it.id }.toSet())
  }

  private suspend fun generate(minute: Int): String =
    workouts.createGenerated(
      WorkoutPlan("Synthetic session", "Synthetic plan.", 40, emptyList()),
      null,
      1,
      at(minute),
    )

  private suspend fun complete(minute: Int): String =
    generate(minute).also { workouts.complete(it, Feedback(6, null, emptyMap()), at(minute)) }

  @Test
  fun `replaceAll swaps the whole history and can clear it`() = runTest {
    repo.save(entry("old", 0, 1))
    val imported = listOf(entry("imported-first", 10, 2), entry("imported-last", 20, 3))

    repo.replaceAll(imported)

    assertEquals(imported, repo.all())
    assertEquals(imported.last(), repo.latest())
    assertEquals(imported.last(), repo.observeLatest().first())

    repo.replaceAll(emptyList())

    assertEquals(emptyList(), repo.all())
    assertNull(repo.latest())
    assertNull(repo.observeLatest().first())
  }
}
