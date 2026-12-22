package com.nullnumber1.aifit.acceptance

import android.app.Application
import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.AppNavHost
import com.nullnumber1.aifit.WidgetLaunch
import com.nullnumber1.aifit.WidgetLaunchEvent
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerState
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.vm.CheckinEvent
import com.nullnumber1.aifit.features.checkin.vm.CheckinViewModel
import com.nullnumber1.aifit.features.workout.R as WorkoutR
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import com.nullnumber1.aifit.features.workout.run.vm.RunProgress
import com.nullnumber1.aifit.features.workout.run.vm.RunProgressStore
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #699, part 2: a plan opened during another workout is shown, and its Start
 * starts nothing and says how to get free. The database and the view models are the real ones.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OneWorkoutInProgressPreviewAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val graph = (ApplicationProvider.getApplicationContext<Application>() as AifitApp).graph
  private val workouts = graph.workouts
  private val scope = CoroutineScope(Dispatchers.Unconfined)
  private val openedRuns = mutableListOf<String>()

  @AfterTest fun tearDown() = scope.cancel()

  @Test
  fun `Start of another plan opens no run and says to finish or cancel`() =
    assertStartRefused(listOf("finish", "cancel"))

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Start of another plan opens no run and says it in Russian`() =
    assertStartRefused(listOf("заверш", "отмен"))

  @Test
  fun `two taps on Start of another plan keep one workout in progress`() {
    val (first, second) = firstAndSecond()
    openPreview(second)

    tapStart()
    tapStart()
    awaitAnswer(EN_WAYS_OUT)

    assertEquals(emptyList<String>(), openedRuns, "opened runs")
    assertEquals(listOf(first), inProgress())
  }

  @Test
  fun `the open plan starts after the workout is finished`() = assertFreeAfter {
    workouts.finishForRule(it)
  }

  @Test
  fun `the open plan starts after the workout is cancelled`() = assertFreeAfter {
    workouts.cancel(it)
  }

  @Test
  fun `the open plan starts after the workout is deleted`() = assertFreeAfter {
    workouts.delete(it)
  }

  @Test
  fun `a plan starts when no workout is in progress`() {
    val second = runBlocking { workouts.generateForRule(RULE_SECOND, minute = 1) }
    openPreview(second)

    tapStart()
    awaitUi("the run") { openedRuns.isNotEmpty() }

    assertEquals(listOf(second), openedRuns)
  }

  @Test
  fun `the plan of the workout in progress still continues it`() {
    val (first, _) = firstAndSecond()
    openPreview(first, RULE_FIRST)

    compose.onNodeWithText(label(WorkoutR.string.preview_continue_workout)).performClick()
    awaitUi("the run") { openedRuns.isNotEmpty() }

    assertEquals(listOf(first), openedRuns)
  }

  @Test
  fun `a plan generated from the check-in during a workout does not start`() {
    val first = runBlocking { workouts.startFirst() }
    val previews = mutableListOf<String>()
    val checkin = CheckinViewModel(generator = StoringGenerator(workouts))
    scope.launch {
      checkin.events.collect { event ->
        if (event is CheckinEvent.OpenPreview) previews += event.id
      }
    }
    awaitOnMain("the places") { checkin.state.value.form.places.isNotEmpty() }
    checkin.onEvent(CheckinReducer.Event.MinutesSelected(60))
    checkin.onEvent(CheckinReducer.Event.PlaceSelected(RULE_PLACE))
    awaitOnMain("the check-in form") { checkin.state.value.form.canGenerate }
    checkin.generate()
    awaitOnMain("the generated plan") { previews.isNotEmpty() }
    openPreview(previews.first())

    tapStart()
    awaitAnswer(EN_WAYS_OUT)

    assertEquals(emptyList<String>(), openedRuns, "opened runs")
    assertEquals(listOf(first), inProgress())
  }

  /** The whole app: a widget that still shows the plan is tapped after a workout has begun. */
  @Test
  fun `a plan opened from a stale widget does not start`() {
    val (first, second) = firstAndSecond()
    compose.setContent {
      AppTheme {
        AppNavHost(
          start = Destination.Home,
          widgetLaunch = WidgetLaunchEvent(1, WidgetLaunch.OpenWorkout(second)),
        )
      }
    }
    awaitTitle(RULE_SECOND)

    tapStart()
    awaitUi("an answer to Start") { shows(EN_WAYS_OUT) || inProgress().size > 1 }
    settleOnMain()

    assertEquals(listOf(first), inProgress())
    assertTrue(shows(EN_WAYS_OUT), "the preview says why the plan did not start")
    assertTrue(titles(RULE_SECOND) > 0, "the plan stays on the screen")
  }

  @Test
  fun `a refused start leaves the running timer and its rounds alone`() {
    val (first, second) = firstAndSecond()
    val timer = RecordingTimer()
    val progress = KeptRunProgress()
    val run = runModel(first, timer, progress)
    awaitOnMain("the first block") { progress.load()?.block == 0 }
    run.startPause()
    awaitOnMain("the running timer") { timer.status.value != null }
    repeat(2) { tap ->
      run.roundTap()
      awaitOnMain("round ${tap + 1}") { progress.load()?.rounds == tap + 1 }
    }
    val running = timer.status.value
    // As in the app: an opened run gets its own view model on the same timer.
    openPreview(second, onRun = { id -> runModel(id, timer, progress) })

    tapStart()
    awaitAnswer(EN_WAYS_OUT)
    runModel(first, timer, progress)
    settleOnMain()

    assertEquals(listOf(first), inProgress())
    assertEquals(emptyList<String>(), openedRuns, "opened runs")
    assertEquals(running, timer.status.value)
    assertEquals(listOf("startBlock $first"), timer.commands)
    assertEquals(first to 2, progress.load()?.let { it.workoutId to it.rounds })
  }

  private fun assertStartRefused(waysOut: List<String>) {
    val (first, second) = firstAndSecond()
    val before = runBlocking { workouts.all() }
    openPreview(second)

    tapStart()
    awaitAnswer(waysOut)

    assertEquals(emptyList<String>(), openedRuns, "opened runs")
    assertTrue(shows(waysOut), "the preview names both ways out")
    assertTrue(titles(RULE_SECOND) > 0, "the plan stays on the screen")
    assertEquals(listOf(first), inProgress())
    assertEquals(before, runBlocking { workouts.all() })
  }

  private fun assertFreeAfter(end: suspend (String) -> Unit) {
    val (first, second) = firstAndSecond()
    openPreview(second)
    tapStart()
    awaitAnswer(EN_WAYS_OUT)
    assertEquals(emptyList<String>(), openedRuns, "opened runs during the workout")

    runBlocking { end(first) }
    // The screen learns about the end from the database, so an early tap may still be refused.
    awaitUi("the run of the freed plan") {
      if (openedRuns.isEmpty() && startShown()) tapStart()
      openedRuns.isNotEmpty()
    }

    assertEquals(setOf(second), openedRuns.toSet())
  }

  private fun firstAndSecond(): Pair<String, String> = runBlocking {
    val first = workouts.startFirst()
    val second = workouts.generateForRule(RULE_SECOND, minute = 1)
    assertEquals(WorkoutStatus.Generated, workouts.get(second)?.status, "setup: the second plan")
    first to second
  }

  private fun openPreview(
    id: String,
    title: String = RULE_SECOND,
    onRun: (String) -> Unit = {},
  ) {
    val viewModel =
      WorkoutPreviewViewModel(
        workoutId = id,
        workouts = workouts,
        catalog = graph.catalog,
        reworker = graph.workoutReworker,
        confirmer = graph.newExerciseConfirmer,
        clock = graph.clock(),
        zone = graph.zone(),
        appScope = graph.applicationScope,
        dictation = graph.dictation,
        speechModels = graph.speechModels,
        savedState = SavedStateHandle(),
      )
    compose.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewRoute(
            viewModel = viewModel,
            onBack = {},
            onOpenRun = { opened ->
              openedRuns += opened
              onRun(opened)
            },
            workoutId = id,
          )
        }
      }
    }
    awaitTitle(title)
  }

  private fun runModel(
    id: String,
    timer: WorkoutTimerController,
    progress: RunProgressStore,
  ): WorkoutRunViewModel =
    WorkoutRunViewModel(
      workoutId = id,
      workouts = workouts,
      catalog = graph.catalog,
      timer = timer,
      savedState = SavedStateHandle(),
      text = { context.getString(it) },
      appScope = graph.applicationScope,
      runProgress = progress,
    )

  private fun awaitTitle(title: String) {
    awaitUi("the plan $title on the screen") { titles(title) > 0 }
  }

  /** Effects of the screen run on the test clock, so the composition is pumped as well. */
  private fun awaitUi(what: String, done: () -> Boolean) =
    awaitOnMain(what) {
      compose.waitForIdle()
      done()
    }

  private fun titles(title: String): Int =
    compose.onAllNodesWithText(title).fetchSemanticsNodes().size

  private fun startShown(): Boolean = titles(label(WorkoutR.string.preview_start_workout)) > 0

  /** A disabled Start ignores the tap. */
  private fun tapStart() {
    compose.onNodeWithText(label(WorkoutR.string.preview_start_workout)).performClick()
    compose.waitForIdle()
  }

  /** The tap either opens a run or is explained; a late run is waited for as well. */
  private fun awaitAnswer(waysOut: List<String>) {
    awaitUi("an answer to Start") {
      openedRuns.isNotEmpty() || shows(waysOut)
    }
    settleOnMain()
    compose.waitForIdle()
  }

  /** One visible text names every one of [waysOut]. */
  private fun shows(waysOut: List<String>): Boolean {
    val matcher =
      SemanticsMatcher("names $waysOut") { node ->
        val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ")
        waysOut.all { text.contains(it, ignoreCase = true) } && !node.boundsInRoot.isEmpty
      }
    return compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
  }

  private fun inProgress(): List<String> = runBlocking { workouts.idsInProgress() }

  private fun label(id: Int): String = context.getString(id)

  private companion object {
    val EN_WAYS_OUT = listOf("finish", "cancel")
  }
}

/** One process-wide timer: it keeps its state and every command it was given. */
private class RecordingTimer : WorkoutTimerController {
  val commands = mutableListOf<String>()
  private val mutableStatus = MutableStateFlow<TimerStatus?>(null)
  override val status: StateFlow<TimerStatus?> = mutableStatus

  override fun startBlock(
    workoutId: String,
    blockIndex: Int,
    format: BlockFormat,
    spec: TimerSpec,
  ) {
    commands += "startBlock $workoutId"
    mutableStatus.value =
      TimerStatus(
        workoutId = workoutId,
        blockIndex = blockIndex,
        restOnly = false,
        state =
          TimerState(
            phase = TimerPhase.Work,
            phaseElapsed = 60.seconds,
            phaseRemaining = 540.seconds,
            totalElapsed = 70.seconds,
            round = 1,
            totalRounds = 1,
            threeSecondWarning = false,
            finishReason = null,
          ),
        paused = false,
        startedAtNanos = 1L,
      )
  }

  override fun startRest(workoutId: String, blockIndex: Int, seconds: Int) {
    commands += "startRest $workoutId"
  }

  override fun pause() {
    commands += "pause"
  }

  override fun resume() {
    commands += "resume"
  }

  override fun skipPhase() {
    commands += "skipPhase"
  }

  override fun finish() {
    commands += "finish"
  }

  override fun stop() {
    commands += "stop"
    mutableStatus.value = null
  }

  override fun clearSnapshot() {
    commands += "clearSnapshot"
  }
}

/** Outlives a screen, as the store of the app does. */
private class KeptRunProgress : RunProgressStore {
  private var kept: RunProgress? = null

  override fun load(): RunProgress? = kept

  override fun save(progress: RunProgress) {
    kept = progress
  }
}
