package com.nullnumber1.aifit.acceptance

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AppGraph
import com.nullnumber1.aifit.WidgetLaunch
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import com.nullnumber1.aifit.features.checkin.vm.TodayEvent
import com.nullnumber1.aifit.features.checkin.vm.TodayViewModel
import com.nullnumber1.aifit.navigation.Destination
import com.nullnumber1.aifit.resolveWidgetDestination
import dev.zacsweers.metro.createGraphFactory
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #699, part 2: Today, its free run and its generation on the real database.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class OneWorkoutInProgressTodayAcceptanceTest {
  private val scope = CoroutineScope(Dispatchers.Unconfined)
  private val graph = newGraph()
  private val workouts = graph.workouts

  @AfterTest fun tearDown() = scope.cancel()

  @Test
  fun `a free run chosen before the workout began does not start over it`() {
    val today = today(graph)
    today.viewModel.openRunSheet()
    awaitOnMain("the place sheet") { today.ready?.runPlaces?.selectedId == RULE_PLACE }
    val first = runBlocking { workouts.startFirst() }

    today.viewModel.startRun()
    awaitOnMain("an answer to Start") {
      val sheet = today.ready?.runPlaces
      today.events.isNotEmpty() || sheet == null || sheet.saveFailed
    }
    settleOnMain()

    assertEquals(listOf(first), runBlocking { workouts.idsInProgress() })
    assertEquals(emptyList<TodayEvent>(), today.events, "navigation after a refused free run")
  }

  @Test
  fun `the place sheet does not open during a workout`() {
    val first = runBlocking { workouts.startFirst() }
    val today = today(graph)
    awaitOnMain("Today with the workout") { today.ready?.next?.id == first }

    today.viewModel.openRunSheet()
    settleOnMain()

    assertNull(today.ready?.runPlaces)
    assertEquals(listOf(first), runBlocking { workouts.idsInProgress() })
  }

  @Test
  fun `a generation that ends during the workout waits for its end`() {
    val gate = CompletableDeferred<Unit>()
    val generator = StoringGenerator(workouts, gate)
    val today = today(graph, generator)
    awaitOnMain("Today") { today.ready != null }
    today.viewModel.generateWithoutCheckin()
    awaitOnMain("the request") { generator.requests == 1 }
    val first = runBlocking { workouts.startFirst() }

    gate.complete(Unit)
    awaitOnMain("the end of the generation") { today.events.isNotEmpty() }
    val second = runBlocking { workouts.all().single { it.plan.title == RULE_SECOND } }
    assertEquals(WorkoutStatus.Generated, second.status)
    awaitOnMain("Today with the workout in progress") { today.ready?.next?.id == first }
    runBlocking { workouts.assertRefused("start") { workouts.start(second.id) } }

    runBlocking { workouts.finishForRule(first) }
    awaitOnMain("Today with the generated plan") {
      today.ready?.let { it.next?.id == second.id && it.runAvailable } == true
    }
    today.events.clear()
    today.viewModel.openNext()
    awaitOnMain("the preview") { today.events.isNotEmpty() }

    assertEquals(listOf<TodayEvent>(TodayEvent.OpenPreview(second.id)), today.events)
  }

  @Test
  fun `after process death Today and the widget still offer only Continue`() {
    val first = runBlocking { workouts.startFirst() }
    val second = runBlocking { workouts.generateForRule(RULE_SECOND, minute = 1) }

    val reopened = newGraph()
    val today = today(reopened)
    awaitOnMain("Today with the workout") { today.ready?.next?.id == first }
    assertEquals(false, today.ready?.runAvailable)
    today.viewModel.openNext()
    awaitOnMain("the run") { today.events.isNotEmpty() }
    assertEquals(listOf<TodayEvent>(TodayEvent.OpenRun(first)), today.events)
    assertEquals(
      Destination.WorkoutRun(first),
      runBlocking {
        resolveWidgetDestination(WidgetLaunch.OpenWorkout(first), reopened.workouts)
      },
    )

    runBlocking {
      reopened.workouts.assertRefused("start") { reopened.workouts.start(second) }
      reopened.workouts.assertRefused("free run") { reopened.workouts.freeRun() }
    }
  }

  @Test
  fun `deleting the workout in progress frees Today without a restart`() {
    val first = runBlocking { workouts.startFirst() }
    val second = runBlocking { workouts.generateForRule(RULE_SECOND, minute = 1) }
    val today = today(graph)
    awaitOnMain("Today with the workout") { today.ready?.next?.id == first }
    runBlocking { workouts.assertRefused("start") { workouts.start(second) } }

    runBlocking { workouts.delete(first) }
    awaitOnMain("Today with the generated plan") {
      today.ready?.let { it.next?.id == second && it.runAvailable } == true
    }
    runBlocking { workouts.start(second) }

    assertEquals(listOf(second), runBlocking { workouts.idsInProgress() })
  }

  @Test
  fun `Today shows the latest of two stored workouts in progress and then the other`() {
    runBlocking {
      workouts.startFirst()
      val template = workouts.all().single()
      val latest = template.copy(id = "latest", createdAt = template.createdAt + 1.minutes)
      workouts.replaceAll(listOf(template.copy(id = "older"), latest))
    }
    val today = today(graph)
    awaitOnMain("the latest workout") { today.ready?.next?.id == "latest" }

    runBlocking { workouts.finishForRule("latest") }

    awaitOnMain("the other workout") { today.ready?.next?.id == "older" }
    assertEquals(false, today.ready?.runAvailable)
  }

  private fun newGraph(): AppGraph =
    createGraphFactory<AppGraph.Factory>()
      .create(ApplicationProvider.getApplicationContext<Application>())

  private fun today(
    source: AppGraph,
    generator: WorkoutGenerator = StoringGenerator(source.workouts),
  ): ObservedToday =
    ObservedToday(
      TodayViewModel(
        workouts = source.workouts,
        settings = ConfiguredAi(source.settings),
        generator = generator,
        clock = RuleClock(ruleTime),
        zone = ZoneId.of("UTC"),
      ),
      scope,
    )
}

/** Keeps Today subscribed, as its screen does, and records where it wants to go. */
private class ObservedToday(val viewModel: TodayViewModel, scope: CoroutineScope) {
  val events = mutableListOf<TodayEvent>()
  private var latest: TodayUiState = TodayUiState.Loading

  val ready: TodayUiState.Ready?
    get() = latest as? TodayUiState.Ready

  init {
    scope.launch { viewModel.state.collect { latest = it } }
    scope.launch { viewModel.events.collect { events += it } }
  }
}

private class RuleClock(private val instant: Instant) : Clock {
  override fun now(): Instant = instant
}

/** Synthetic provider settings, so Today does not ask for a setup. */
private class ConfiguredAi(settings: SettingsRepository) : SettingsRepository by settings {
  override val ai: Flow<AiSettings> =
    flowOf(AiSettings("https://example.test/v1/", "synthetic-model", 16_000, true))
}
