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
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Only one workout is in progress; a refused start changes no row (F7, #699). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomSingleActiveWorkoutTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val repo = RoomWorkoutRepository(db)
  private val at = Instant.parse("2026-12-14T10:00:00Z")
  private val log = SetLog(0, 0, 0, 40.0, 5, null, true)

  @After fun close() = db.close()

  @Test
  fun `another workout cannot be started and nothing changes`() = runTest {
    active()
    val generated = repo.createGenerated(plan("generated"), null, 1, at)
    val before = repo.all()

    assertFailsWith<IllegalStateException> { repo.start(generated) }

    assertEquals(before, repo.all())
  }

  @Test
  fun `a run session is refused during a workout and nothing is stored`() = runTest {
    active()
    val before = repo.all()

    assertFailsWith<IllegalStateException> { repo.createRunSession(plan("run"), "park", at) }

    assertEquals(before, repo.all())
  }

  @Test
  fun `a generated workout is refused during a run session`() = runTest {
    val generated = repo.createGenerated(plan("generated"), null, 1, at)
    repo.createRunSession(plan("run"), "park", at)

    assertFailsWith<IllegalStateException> { repo.start(generated) }

    assertEquals(WorkoutStatus.Generated, repo.get(generated)?.status)
  }

  @Test
  fun `starting the workout in progress again is allowed`() = runTest {
    val active = active()
    val before = repo.get(active)

    repo.start(active)

    assertEquals(before, repo.get(active))
  }

  @Test
  fun `the workout in progress can be restarted and started again`() = runTest {
    val active = active()

    repo.restart(active)
    repo.start(active)

    assertEquals(WorkoutStatus.InProgress, repo.get(active)?.status)
  }

  @Test
  fun `a start is allowed after the active workout is completed`() = assertStartsAfter {
    repo.complete(it, Feedback(5, null, emptyMap()), at)
  }

  @Test
  fun `a start is allowed after the active workout is cancelled`() = assertStartsAfter {
    repo.cancel(it)
  }

  @Test
  fun `a start is allowed after the active workout is deleted`() = assertStartsAfter {
    repo.delete(it)
  }

  @Test
  fun `a plan generated during a workout is stored and waits`() = runTest {
    val active = active()

    val generated = repo.createGenerated(plan("generated"), null, 1, at)

    assertEquals(WorkoutStatus.Generated, repo.get(generated)?.status)
    assertEquals(active, repo.observeNext().first()?.id)
  }

  @Test
  fun `a store with two workouts in progress stays readable and a restart keeps the facts`() =
    runTest {
      val active = active()
      val legacy = checkNotNull(repo.get(active)).copy(id = "legacy")
      repo.insertIfAbsent(legacy)
      val before = repo.all()
      assertEquals(2, before.count { it.status == WorkoutStatus.InProgress })

      assertFailsWith<IllegalStateException> { repo.restart(active) }

      assertEquals(before, repo.all())
      assertEquals(listOf(log), repo.get(active)?.setLogs)
    }

  private fun assertStartsAfter(end: suspend (String) -> Unit) = runTest {
    val active = active()
    val generated = repo.createGenerated(plan("generated"), null, 1, at)

    end(active)
    repo.start(generated)

    assertEquals(WorkoutStatus.InProgress, repo.get(generated)?.status)
  }

  private suspend fun active(): String {
    val id = repo.createGenerated(plan("active"), null, 1, at)
    repo.start(id)
    repo.logSet(id, log)
    return id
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
        ),
    )
}
