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
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.actualDurationMinutes
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Restart (#372) in a separate class to keep the main repository test within the detekt limit.
 * Mutation checks: dropping the fact deletion or the status and completed-blocks reset fails the
 * success case; the rejection case keeps the completed record untouched.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomWorkoutRepositoryRestartTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private var counter = 0
  private var now = at(0)
  private val clock =
    object : Clock {
      override fun now(): Instant = now
    }
  private val repo = RoomWorkoutRepository(db, clock) { "w${++counter}" }

  @After fun close() = db.close()

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private fun plan(title: String): WorkoutPlan {
    val timer = TimerSpec(null, null, null, null, null, null)
    val item = Item("synthetic", null, 3, 10, null, null, null, null, null, null)
    return WorkoutPlan(
      title,
      "Synthetic rationale.",
      40,
      listOf(
        Block(BlockKind.Strength, BlockFormat.Sets, timer, listOf(item), null),
        Block(BlockKind.Metcon, BlockFormat.Amrap, timer, emptyList(), null),
      ),
    )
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
  fun `restart clears facts and completed blocks but keeps the plan and edits`() = runTest {
    val id = repo.createGenerated(plan("base"), null, 1, at(0))
    val edited = plan("edited")
    val edit = Edit(at(1), EditSource.Manual, null, plan("base"), edited)
    repo.applyEdit(id, edit)
    repo.start(id)
    val setLog = SetLog(0, 0, 0, 40.0, 5, null, true)
    repo.logSet(id, setLog)
    repo.saveMetconResult(id, MetconResult(1, 3, 0, null, false))
    repo.markBlockCompleted(id, 0)

    repo.restart(id)

    val record = repo.get(id)!!
    assertEquals(WorkoutStatus.Generated, record.status)
    assertEquals(emptyList<SetLog>(), record.setLogs)
    assertEquals(emptyList<MetconResult>(), record.metconResults)
    assertEquals(emptySet<Int>(), record.completedBlocks)
    assertEquals(edited, record.plan)
    assertEquals(listOf(edit), record.edits)
    assertNull(record.completedAt)
    assertNull(record.feedback)

    // The reopened workout accepts fresh facts after it is started again.
    repo.start(id)
    repo.logSet(id, setLog)
    assertEquals(listOf(setLog), repo.get(id)?.setLogs)
  }

  @Test
  fun `restart rejects terminal and generated workouts without touching them`() = runTest {
    val done = repo.createGenerated(plan("a"), null, 1, at(0))
    repo.start(done)
    repo.logSet(done, SetLog(0, 0, 0, 40.0, 5, null, true))
    repo.complete(
      done,
      Feedback(7, "Synthetic session.", mapOf(0 to BlockRating.Ok)),
      at(20),
    )
    val before = repo.get(done)

    assertFailsWith<IllegalStateException> { repo.restart(done) }
    assertEquals(before, repo.get(done))

    val generated = repo.createGenerated(plan("b"), null, 1, at(30))
    assertFailsWith<IllegalStateException> { repo.restart(generated) }
    assertEquals(before, repo.get(done))
    assertEquals(WorkoutStatus.Generated, repo.get(generated)?.status)
  }

  @Test
  fun `restart clears the start stamp and a later start stamps the new time`() = runTest {
    val id = repo.createGenerated(plan("base"), null, 1, at(0))
    now = at(1)
    repo.start(id)
    assertEquals(at(1), repo.get(id)?.startedAt)

    repo.restart(id)
    assertNull(repo.get(id)?.startedAt)

    now = at(2)
    repo.start(id)
    assertEquals(at(2), repo.get(id)?.startedAt)
  }

  @Test
  fun `completing a restarted workout without starting again has no measured duration`() = runTest {
    val id = repo.createGenerated(plan("base"), null, 1, at(0))
    now = at(1)
    repo.start(id)
    repo.restart(id)

    repo.complete(id, Feedback(7, "Synthetic session.", mapOf(0 to BlockRating.Ok)), at(20))

    val record = repo.get(id)!!
    assertEquals(WorkoutStatus.Completed, record.status)
    assertNull(record.startedAt)
    assertNull(record.actualDurationMinutes())
  }
}
