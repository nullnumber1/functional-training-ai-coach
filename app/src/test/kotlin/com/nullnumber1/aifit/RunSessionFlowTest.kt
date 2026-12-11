package com.nullnumber1.aifit

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R as CheckinR
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.NextWorkoutUi
import com.nullnumber1.aifit.features.checkin.today.TodayScreen
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import com.nullnumber1.aifit.features.history.list.HistoryListScreen
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.vm.historyRows
import com.nullnumber1.aifit.features.workout.R as WorkoutR
import com.nullnumber1.aifit.features.workout.log.RunLogReducer
import com.nullnumber1.aifit.features.workout.log.RunLogSheet
import com.nullnumber1.aifit.features.workout.log.RunLogState
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.ui.TimerUi
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen
import java.time.ZoneId
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Start a run on Today, finish it, enter the manual fact and find it in history (F18, F13). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunSessionFlowTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a run from today appears in history with its distance and time`() {
    compose.setContent { AppTheme { Surface { Flow() } } }

    compose.onNodeWithText(label(CheckinR.string.today_start_run)).performClick()
    compose.onNodeWithText(label(WorkoutR.string.run_finish_workout)).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(label(WorkoutR.string.log_distance_km)).performTextReplacement("5.2")
    compose.onNodeWithText(label(WorkoutR.string.log_time_clock)).performTextReplacement("27:40")
    compose.onNodeWithText(label(WorkoutR.string.log_save)).performClick()
    compose.waitForIdle()

    compose.onNodeWithText("Run").assertIsDisplayed()
    compose.onNodeWithContentDescription("5.2 km").assertIsDisplayed()
    compose.onNodeWithContentDescription("27 min 40 s").assertIsDisplayed()
    compose.onNodeWithText("Park").assertIsDisplayed()
  }

  /** Host of the four screens; each step is driven by the previous screen's real control. */
  @Composable
  private fun Flow() {
    var step by remember { mutableStateOf(Step.Today) }
    var draft by remember { mutableStateOf(RunLogState(0, 0, 0)) }
    when (step) {
      Step.Today ->
        TodayScreen(
          state =
            TodayUiState.Ready(
              next = NextWorkoutUi("w1", "Air Runner Intervals", 45, emptyList(), false),
              daysSinceLast = 5,
              generating = false,
              error = null,
              dayPart = DayPart.Evening,
            ),
          onOpenNext = {},
          onCheckin = {},
          onGenerateWithoutCheckin = {},
          onOpenSettings = {},
          onRetry = {},
          onStartRun = { step = Step.Run },
        )
      Step.Run ->
        WorkoutRunScreen(
          state = RunScreenState.Ready(readyRun()),
          onStartPause = {},
          onNextBlock = {},
          onRoundTap = {},
          onFinish = { step = Step.Log },
          onItemClick = {},
          onAdjust = {},
          onBack = {},
        )
      Step.Log ->
        RunLogSheet(
          state = draft,
          onEvent = { draft = RunLogReducer.reduce(draft, it) },
          onSave = { step = Step.History },
          onDismiss = {},
        )
      Step.History ->
        HistoryListScreen(
          state =
            HistoryListUiState.Content(
              historyRows(
                listOf(completed(draft)),
                ZoneId.of("UTC"),
                mapOf("park" to "Park"),
              ),
            ),
          onOpen = {},
          onOpenProgress = {},
        )
    }
  }

  private enum class Step {
    Today,
    Run,
    Log,
    History,
  }

  private fun readyRun() =
    RunUiState(
      title = "Run",
      blockIndex = 0,
      blockCount = 1,
      block =
        BlockUi(
          index = 0,
          kind = BlockKind.Metcon,
          format = BlockFormat.ForTime,
          timer = TimerSpec(null, 3_600, null, null, null, null),
          items = listOf(ItemUi(0, "Outdoor Run", runItem(), false)),
          note = null,
          completed = false,
          locked = false,
        ),
      timer = TimerUi(RunPhase.Work, 30.seconds, 0.5f, null, null, false, countUp = true),
      remainingMinutes = 60,
      timerAvailable = true,
      roundsCounted = 0,
      canCountRounds = true,
      canFinishEarly = true,
      isLastBlock = true,
    )

  private fun runItem() =
    Item(
      exerciseId = "outdoor_run",
      newExercise = null,
      sets = 1,
      reps = null,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = null,
      restSec = null,
      note = null,
    )

  private fun completed(draft: RunLogState) =
    WorkoutRecord(
      id = "run-session",
      createdAt = Instant.parse("2026-12-11T10:00:00Z"),
      status = WorkoutStatus.Completed,
      checkin = null,
      plan =
        WorkoutPlan(
          "Run",
          "",
          60,
          listOf(
            Block(
              BlockKind.Metcon,
              BlockFormat.ForTime,
              TimerSpec(null, 3_600, null, null, null, null),
              listOf(runItem()),
              null,
            ),
          ),
        ),
      promptVersion = 1,
      edits = emptyList(),
      setLogs =
        listOf(
          SetLog(
            blockIndex = draft.blockIndex,
            itemIndex = draft.itemIndex,
            setIndex = draft.setIndex,
            kg = null,
            reps = null,
            timeSec = draft.timeSec,
            done = true,
            distanceM = draft.distanceM,
          ),
        ),
      metconResults = emptyList(),
      feedback = Feedback(5, "good", emptyMap()),
      completedAt = Instant.parse("2026-12-11T10:30:00Z"),
      placeId = "park",
    )

  private fun label(@StringRes id: Int) =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}
