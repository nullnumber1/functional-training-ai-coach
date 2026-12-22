package com.nullnumber1.aifit.acceptance

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AppGraph
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import dev.zacsweers.metro.createGraphFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #699, part 2, on the real database: only one workout is in progress at a
 * time, whoever asks for the start.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class OneWorkoutInProgressStorageAcceptanceTest {
  private val graph =
    createGraphFactory<AppGraph.Factory>()
      .create(ApplicationProvider.getApplicationContext<Application>())
  private val workouts = graph.workouts

  @Test
  fun `another generated workout does not start during a workout`() = runTest {
    val first = workouts.startFirst()
    val second = workouts.generateForRule(RULE_SECOND, minute = 1)

    workouts.assertRefused("start") { workouts.start(second) }

    assertEquals(listOf(first), workouts.idsInProgress())
  }

  @Test
  fun `a free run is not created during a workout`() = runTest {
    val first = workouts.startFirst()

    workouts.assertRefused("free run") { workouts.freeRun() }

    assertEquals(listOf(first), workouts.idsInProgress())
  }

  @Test
  fun `a generated workout does not start during a free run`() = runTest {
    val second = workouts.generateForRule(RULE_SECOND, minute = 1)
    val run = workouts.freeRun()

    workouts.assertRefused("start") { workouts.start(second) }

    assertEquals(listOf(run), workouts.idsInProgress())
  }

  @Test
  fun `a second free run is not created during a free run`() = runTest {
    val run = workouts.freeRun()

    workouts.assertRefused("free run") { workouts.freeRun() }

    assertEquals(listOf(run), workouts.idsInProgress())
  }

  @Test
  fun `starting the workout in progress again changes nothing`() = runTest {
    val first = workouts.startFirst()
    workouts.markBlockCompleted(first, 0)
    val before = workouts.all()

    workouts.start(first)

    assertEquals(before, workouts.all())
  }

  @Test
  fun `a refused workout starts after the first one is finished`() =
    assertStartsAfter("finish") { workouts.finishForRule(it) }

  @Test
  fun `a refused workout starts after the first one is cancelled`() =
    assertStartsAfter("cancel") { workouts.cancel(it) }

  @Test
  fun `a refused workout starts after the first one is deleted`() =
    assertStartsAfter("delete") { workouts.delete(it) }

  @Test
  fun `a refused free run is created after the first workout is finished`() = runTest {
    val first = workouts.startFirst()
    workouts.assertRefused("free run") { workouts.freeRun() }

    workouts.finishForRule(first)

    assertEquals(listOf(workouts.freeRun()), workouts.idsInProgress())
  }

  @Test
  fun `a workout restarted from its menu starts again`() = runTest {
    val first = workouts.startFirst()

    workouts.restart(first)
    workouts.start(first)

    assertEquals(listOf(first), workouts.idsInProgress())
  }

  @Test
  fun `a plan generated during a workout is stored and waits for its end`() = runTest {
    val first = workouts.startFirst()

    val second = workouts.generateForRule(RULE_SECOND, minute = 1)

    assertEquals(WorkoutStatus.Generated, workouts.get(second)?.status)
    assertEquals(listOf(first), workouts.idsInProgress())
    assertEquals(first, workouts.observeNext().first()?.id)
    workouts.finishForRule(first)
    assertEquals(second, workouts.observeNext().first()?.id)
  }

  @Test
  fun `a start and a free run at once give one workout in progress`() = runTest {
    repeat(RACES) { round ->
      workouts.replaceAll(emptyList())
      val second = workouts.generateForRule(RULE_SECOND, minute = 1)

      val succeeded = race({ workouts.start(second) }, { workouts.freeRun() })

      assertEquals(1, workouts.idsInProgress().size, "in progress after race $round")
      assertEquals(1, succeeded, "successful starts of race $round")
    }
  }

  @Test
  fun `two starts of one workout at once give one workout in progress`() = runTest {
    repeat(RACES) { round ->
      workouts.replaceAll(emptyList())
      val second = workouts.generateForRule(RULE_SECOND, minute = 1)

      val succeeded = race({ workouts.start(second) }, { workouts.start(second) })

      assertEquals(listOf(second), workouts.idsInProgress(), "in progress after race $round")
      assertEquals(2, succeeded, "successful starts of race $round")
    }
  }

  @Test
  fun `a store with two workouts in progress stays readable, the latest one first`() = runTest {
    val (older, latest) = storeTwoInProgress()

    assertEquals(3, workouts.all().size)
    assertEquals(latest, workouts.observeNext().first()?.id)
    workouts.finishForRule(latest)
    assertEquals(older, workouts.observeNext().first()?.id)
  }

  @Test
  fun `both workouts of such a store can be continued`() = runTest {
    val stored = storeTwoInProgress()
    val before = workouts.all()

    stored.take(2).forEach { workouts.start(it) }

    assertEquals(before, workouts.all())
  }

  @Test
  fun `such a store takes no third workout until both are over`() = runTest {
    val (older, latest, third) = storeTwoInProgress()
    workouts.assertRefused("start") { workouts.start(third) }

    workouts.finishForRule(latest)
    workouts.assertRefused("start") { workouts.start(third) }
    workouts.cancel(older)
    workouts.start(third)

    assertEquals(listOf(third), workouts.idsInProgress())
  }

  private fun assertStartsAfter(what: String, end: suspend (String) -> Unit) = runTest {
    val first = workouts.startFirst()
    val second = workouts.generateForRule(RULE_SECOND, minute = 1)
    workouts.assertRefused("start") { workouts.start(second) }

    end(first)
    workouts.start(second)

    assertEquals(listOf(second), workouts.idsInProgress(), "in progress after $what")
  }

  /** Ids of the older and the latest workout in progress and of a generated one. */
  private suspend fun storeTwoInProgress(): List<String> {
    workouts.startFirst()
    val template = workouts.all().single()
    val stored =
      listOf(
        template.copy(id = "older"),
        template.copy(id = "latest", createdAt = template.createdAt + 1.minutes),
        template.copy(
          id = "third",
          createdAt = template.createdAt + 2.minutes,
          status = WorkoutStatus.Generated,
          startedAt = null,
        ),
      )
    workouts.replaceAll(stored)
    return stored.map { it.id }
  }

  /** Runs [actions] on parallel threads and returns how many of them did not throw. */
  private suspend fun race(vararg actions: suspend () -> Unit): Int =
    withContext(Dispatchers.Default) {
      actions.map { action -> async { runCatching { action() }.isSuccess } }.awaitAll().count { it }
    }

  private companion object {
    const val RACES = 20
  }
}
