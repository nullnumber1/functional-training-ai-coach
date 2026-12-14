package com.nullnumber1.aifit.core.data.workout

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Facts of the debrief and of timed drafts (F7, F19). Each write replaces the facts of one workout
 * in a transaction, keys them by plan indices and stamps the origin itself.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomDebriefCommandsTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private var counter = 0
  private val repo = RoomWorkoutRepository(db) { "w${++counter}" }

  @After fun close() = db.close()

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private val feedback = Feedback(7, "Synthetic session.", emptyMap())

  private fun plan(title: String) =
    WorkoutPlan(
      title,
      "Synthetic rationale.",
      40,
      listOf(
        Block(
          BlockKind.Strength,
          BlockFormat.Sets,
          TimerSpec(null, null, null, null, null, null),
          listOf(item("synthetic_1"), item("synthetic_2")),
          null,
        ),
        Block(
          BlockKind.Metcon,
          BlockFormat.Amrap,
          TimerSpec(600, null, null, null, null, null),
          emptyList(),
          null,
        ),
      ),
    )

  private fun item(id: String) = Item(id, null, 3, 10, null, null, null, null, null, null)

  private suspend fun inProgress(title: String = "Session"): String {
    val id = repo.createGenerated(plan(title), null, 1, at(0))
    repo.start(id)
    return id
  }

  private val setFact = SetLog(0, 1, 2, 45.0, 6, null, true)
  private val runFact = SetLog(0, 0, 0, null, null, 600, true, 5_200.0)
  private val blockFact = MetconResult(1, 5, 2, null, false)
  private val facts = DebriefFacts(listOf(setFact, runFact), listOf(blockFact))

  @Test
  fun `a timer draft keeps the result and stamps the timer source`() = runTest {
    val id = inProgress()
    val draft = MetconResult(1, 4, 0, 540, false)

    repo.saveTimerDraft(id, draft)

    val record = checkNotNull(repo.get(id))
    assertEquals(draft.copy(source = FactSource.Timer), record.metconResults.single())
    assertTrue(record.setLogs.isEmpty())
    repo.saveMetconResult(id, draft)
    assertEquals(FactSource.Manual, checkNotNull(repo.get(id)).metconResults.single().source)
  }

  @Test
  fun `debrief facts replace every draft and carry the debrief source`() = runTest {
    val id = inProgress()
    repo.logSet(id, SetLog(0, 0, 0, 40.0, 5, null, true))
    repo.saveTimerDraft(id, MetconResult(1, 2, 0, null, false))

    repo.saveDebriefFacts(id, facts)

    val record = checkNotNull(repo.get(id))
    assertEquals(WorkoutStatus.InProgress, record.status)
    assertEquals(
      listOf(runFact.copy(source = FactSource.Debrief), setFact.copy(source = FactSource.Debrief)),
      record.setLogs,
    )
    assertEquals(listOf(blockFact.copy(source = FactSource.Debrief)), record.metconResults)
  }

  @Test
  fun `debrief kg survives on RPE and percent of one rep max sets`() = runTest {
    // A prescribed load is not a kg value, but the debrief still reports the weight actually used.
    val rpe = Item("synthetic_rpe", null, 1, 8, null, null, null, Load(null, 8.0, null), null, null)
    val percent =
      Item("synthetic_pct", null, 1, 6, null, null, null, Load(null, null, 70.0), null, null)
    val base = plan("mixed load")
    val mixed =
      base.copy(blocks = listOf(base.blocks[0].copy(items = listOf(rpe, percent)), base.blocks[1]))
    val id = repo.createGenerated(mixed, null, 1, at(0))
    repo.start(id)

    repo.saveDebriefFacts(
      id,
      DebriefFacts(
        setLogs =
          listOf(
            SetLog(0, 0, 0, 52.5, 8, null, true),
            SetLog(0, 1, 0, 37.5, 6, null, true),
          ),
      ),
    )

    val logs = checkNotNull(repo.get(id)).setLogs
    assertEquals(2, logs.size)
    assertEquals(52.5, logs[0].kg)
    assertEquals(37.5, logs[1].kg)
    assertEquals(listOf(FactSource.Debrief, FactSource.Debrief), logs.map { it.source })
  }

  @Test
  fun `saving fewer sets removes rows the earlier save left behind`() = runTest {
    val id = inProgress("shrinking")
    val three =
      listOf(
        SetLog(0, 0, 0, 40.0, 5, null, true),
        SetLog(0, 0, 1, 42.5, 5, null, true),
        SetLog(0, 1, 0, 30.0, 8, null, true),
      )
    repo.saveDebriefFacts(id, DebriefFacts(setLogs = three))
    assertEquals(3, checkNotNull(repo.get(id)).setLogs.size)

    val two = listOf(three[0], three[2])
    repo.saveDebriefFacts(id, DebriefFacts(setLogs = two))

    val logs = checkNotNull(repo.get(id)).setLogs
    assertEquals(2, logs.size)
    assertEquals(setOf(0 to 0, 1 to 0), logs.map { it.itemIndex to it.setIndex }.toSet())
  }

  @Test
  fun `a rejected fact writes nothing at all`() = runTest {
    val id = inProgress()
    repo.logSet(id, SetLog(0, 0, 0, 40.0, 5, null, true))
    val before = checkNotNull(repo.get(id))
    val bad = facts.copy(setLogs = listOf(SetLog(1, 0, 0, 1.0, 1, null, true)))

    assertFailsWith<IllegalArgumentException> { repo.saveDebriefFacts(id, bad) }
    assertFailsWith<IllegalArgumentException> {
      repo.saveDebriefFacts(
        id,
        facts.copy(metconResults = listOf(MetconResult(9, 1, null, null, false))),
      )
    }
    assertEquals(before, repo.get(id))
    assertFailsWith<IllegalArgumentException> {
      repo.saveTimerDraft(id, MetconResult(9, 1, null, null, false))
    }
  }

  @Test
  fun `a workout can complete with feedback and no facts while its debrief is pending`() = runTest {
    val first = inProgress("first")
    repo.completePendingDebrief(first, feedback, at(20))
    val second = inProgress("second")
    repo.complete(second, feedback, at(10))

    assertEquals(listOf("w1"), repo.pendingDebrief().map { it.id })
    val pending = repo.pendingDebrief().single()
    assertEquals(WorkoutStatus.Completed, pending.status)
    assertEquals(feedback, pending.feedback)
    assertTrue(pending.setLogs.isEmpty())
    assertTrue(pending.metconResults.isEmpty())
    assertTrue(pending.debriefPending)
  }

  @Test
  fun `facts of a pending workout are written once after completion`() = runTest {
    val id = inProgress()
    repo.completePendingDebrief(id, feedback, at(20))

    repo.savePendingDebriefFacts(id, facts)

    val record = checkNotNull(repo.get(id))
    assertEquals(WorkoutStatus.Completed, record.status)
    assertEquals(FactSource.Debrief, record.setLogs.single { it.setIndex == 2 }.source)
    assertEquals(FactSource.Debrief, record.metconResults.single().source)
    assertTrue(!record.debriefPending)
    assertTrue(repo.pendingDebrief().isEmpty())
    assertFailsWith<IllegalStateException> { repo.saveDebriefFacts(id, facts) }
    assertFailsWith<IllegalStateException> { repo.savePendingDebriefFacts(id, facts) }
  }

  @Test
  fun `a completed workout without a pending flag rejects late facts`() = runTest {
    val id = inProgress()
    repo.complete(id, feedback, at(20))

    assertFailsWith<IllegalStateException> { repo.savePendingDebriefFacts(id, facts) }
    assertFailsWith<IllegalStateException> { repo.saveTimerDraft(id, blockFact) }
    assertEquals(emptyList(), checkNotNull(repo.get(id)).setLogs)
  }

  @Test
  fun `history reads timer and debrief facts alike`() = runTest {
    val timed = inProgress("timed")
    repo.saveTimerDraft(timed, blockFact)
    repo.complete(timed, feedback, at(20))
    val extracted = inProgress("extracted")
    repo.saveDebriefFacts(extracted, facts)
    repo.complete(extracted, feedback, at(21))

    val recent = repo.recent(10)
    assertEquals(2, recent.size)
    assertEquals(
      setOf(FactSource.Timer, FactSource.Debrief),
      recent.flatMap { it.metconResults }.map { it.source }.toSet(),
    )
    assertEquals(
      setOf(FactSource.Debrief),
      recent.flatMap { it.setLogs }.map { it.source }.toSet(),
    )
  }
}
