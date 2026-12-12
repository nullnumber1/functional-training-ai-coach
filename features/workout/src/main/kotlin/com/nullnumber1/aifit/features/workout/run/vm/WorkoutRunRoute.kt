package com.nullnumber1.aifit.features.workout.run.vm

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.label.doseText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.edit.ExercisePickerSheet
import com.nullnumber1.aifit.features.workout.edit.ItemEditSheet
import com.nullnumber1.aifit.features.workout.edit.TimerEditSheet
import com.nullnumber1.aifit.features.workout.edit.filterOptions
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent
import com.nullnumber1.aifit.features.workout.log.MetconResultSheet
import com.nullnumber1.aifit.features.workout.log.RunLogSheet
import com.nullnumber1.aifit.features.workout.log.SetEditEvent
import com.nullnumber1.aifit.features.workout.log.SetEditSheet
import com.nullnumber1.aifit.features.workout.log.SetLogTable
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen
import com.nullnumber1.aifit.features.workout.technique.TechniqueSheet
import kotlinx.coroutines.flow.Flow

/**
 * Connected run screen: the screen and its sheets stay stateless, every event goes to the VM.
 * Notifications are requested once, on the first start tap; a refusal never blocks the timer.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkoutRunRoute(
  viewModel: WorkoutRunViewModel,
  onOpenSummary: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  workoutId: String = "",
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val rows by viewModel.rows.collectAsStateWithLifecycle()
  val sheet by viewModel.sheet.collectAsStateWithLifecycle()
  val adjust by viewModel.adjust.collectAsStateWithLifecycle()
  val currentOnOpenSummary by rememberUpdatedState(onOpenSummary)
  val context = LocalContext.current
  // One collector and one host state for the whole Route: the host below belongs to the run
  // screen only with no sheet open; each modal sheet hosts the same state above the scrim (F11).
  val snackbarHostState = remember { SnackbarHostState() }
  var notificationsAsked by rememberSaveable { mutableStateOf(false) }
  val notificationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      // The timer runs either way; without the permission only its notification is hidden.
    }
  val microphoneLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        viewModel.onAdjustEvent(RunAdjustEvent.Dictation.Toggle)
      } else {
        viewModel.onAdjustEvent(RunAdjustEvent.Dictation.PermissionDenied)
      }
    }
  // The sheet only emits Toggle; the Route owns the microphone permission (F11).
  val onAdjustEvent: (RunAdjustEvent) -> Unit = { event ->
    if (event == RunAdjustEvent.Dictation.Toggle) {
      if (
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
          PackageManager.PERMISSION_GRANTED
      ) {
        viewModel.onAdjustEvent(event)
      } else {
        microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
      }
    } else {
      viewModel.onAdjustEvent(event)
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is RunEvent.OpenSummary -> currentOnOpenSummary(event.id)
      }
    }
  }
  DictationMessagesEffect(viewModel.messageEvents, snackbarHostState) {
    // Retry from the run screen: open Adjust so progress is visible, then download again.
    viewModel.onAdjustEvent(RunAdjustEvent.Open)
    viewModel.onAdjustEvent(RunAdjustEvent.Dictation.Download)
  }
  // No Scaffold: the run screen is full-bleed and applies its own navigationBarsPadding, so
  // Scaffold's default systemBars insets would pad it twice and clip the phase background.
  // The host is a sibling below the screen: a snackbar takes its own height and lifts the
  // toolbar instead of covering it. Empty hosts measure to zero.
  // Every sheet has its own host; the Activity window sits under the modal scrim (F11).
  val routeHost = adjust == null && sheet == null
  Column(modifier = modifier.fillMaxSize()) {
    WorkoutRunScreen(
      state = state,
      onStartPause = {
        if (!notificationsAsked) {
          notificationsAsked = true
          if (needsNotificationPermission(context)) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }
        viewModel.startPause()
      },
      onNextBlock = viewModel::nextBlock,
      onRoundTap = viewModel::roundTap,
      // The toolbar sends both "finish early" and "finish workout" here; the state decides. A
      // running for_time block must end through finishEarly so its metcon result is entered before
      // the workout closes, even when it is the last block (#543).
      onFinish = {
        val run = (state as? RunScreenState.Ready)?.run
        if (run?.isLastBlock == true && run.canFinishEarly != true) viewModel.nextBlock()
        else viewModel.finishEarly()
      },
      // Both the header control and a position tap open the in-run Adjust sheet.
      onItemClick = { onAdjustEvent(RunAdjustEvent.Open) },
      onPositionClick = { item ->
        (state as? RunScreenState.Ready)?.run?.blockIndex?.let { block ->
          onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(block, item))
        }
      },
      onAdjust = { onAdjustEvent(RunAdjustEvent.Open) },
      onBack = onBack,
      onRestart = { viewModel.onAdjustEvent(RunAdjustEvent.Restart) },
      onCancelWorkout = { viewModel.onAdjustEvent(RunAdjustEvent.CancelWorkout) },
      onTechnique = { onAdjustEvent(RunAdjustEvent.OpenTechnique) },
      workoutId = workoutId,
      logContent = {
        if (rows.isNotEmpty()) {
          SetLogTable(
            rows = rows,
            onTap = viewModel::tapSet,
            onLongPress = viewModel::openSetEdit,
          )
        }
      },
      modifier =
        Modifier.weight(1f).fillMaxWidth().consumeSnackbarInsets(snackbarHostState, routeHost),
    )
    if (routeHost) {
      RunSnackbarHost(snackbarHostState)
    }
  }

  RunSheets(
    sheet,
    adjust,
    snackbarHostState,
    state.blockItems(),
    RunSheetActions(
      onAdjustEvent = onAdjustEvent,
      onSetEvent = viewModel::onSetEditEvent,
      onSaveSet = { row, kg, reps -> viewModel.editSet(row, kg, reps) },
      onMetconEvent = viewModel::onMetconEvent,
      onSaveMetcon = viewModel::saveMetcon,
    ),
  )

  if (adjust?.modelDownloadDialog == true) {
    SpeechModelDownloadDialog(
      totalBytes = SpeechModel.GigaAmV4.totalBytes,
      onDownload = { onAdjustEvent(RunAdjustEvent.Dictation.Download) },
      onCancel = { onAdjustEvent(RunAdjustEvent.Dictation.DismissDownload) },
    )
  }
}

/**
 * While the route's own host shows a snackbar, the screen consumes the bottom insets that host
 * pads. A snackbar shown inside an open sheet leaves the screen's insets alone.
 */
@Composable
private fun Modifier.consumeSnackbarInsets(
  snackbarHostState: SnackbarHostState,
  routeHost: Boolean,
): Modifier =
  then(
    if (routeHost && snackbarHostState.currentSnackbarData != null) {
      Modifier.consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime))
    } else {
      Modifier
    },
  )

/** Hosts the run snackbar below the screen; only a visible one reserves layout space. */
@Composable
private fun RunSnackbarHost(hostState: SnackbarHostState) {
  SnackbarHost(
    hostState = hostState,
    modifier =
      Modifier.fillMaxWidth()
        .then(
          if (hostState.currentSnackbarData != null) {
            Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
              .padding(top = AppTheme.spacing.xs)
          } else {
            Modifier
          },
        ),
  )
}

/** Hoisted callbacks, so the sheet host never forwards the ViewModel itself. */
private data class RunSheetActions(
  val onAdjustEvent: (RunAdjustEvent) -> Unit,
  val onSetEvent: (SetEditEvent) -> Unit,
  val onSaveSet: (SetRowUi, Double?, Int?) -> Unit,
  val onMetconEvent: (MetconResultEvent) -> Unit,
  val onSaveMetcon: (MetconResult) -> Unit,
)

/** All sheets of a run: the F6 sheet and its nested editors, or one logging sheet (F8). */
@Composable
private fun RunSheets(
  sheet: RunSheet?,
  adjust: RunAdjustments?,
  snackbarHostState: SnackbarHostState,
  items: List<ItemUi>,
  actions: RunSheetActions,
) {
  val dismissSheet = { actions.onAdjustEvent(RunAdjustEvent.DismissSheet) }
  // Only one modal sheet at a time: a metcon result can arrive while Adjust is open.
  if (sheet == null) {
    adjust?.let { draft ->
      RunAdjustSheet(
        draft = draft,
        onEvent = actions.onAdjustEvent,
        onDismiss = { actions.onAdjustEvent(RunAdjustEvent.Dismiss) },
        snackbarHostState = snackbarHostState,
      )
    }
  }

  when (val open = sheet) {
    is RunSheet.SetEdit ->
      SetEditSheet(
        state = open.draft,
        onEvent = actions.onSetEvent,
        onSave = { actions.onSaveSet(open.row, open.draft.kg, open.draft.reps) },
        onDismiss = dismissSheet,
        snackbarHostState = snackbarHostState,
      )
    is RunSheet.RunEdit ->
      RunLogSheet(
        state = open.draft,
        onEvent = { actions.onAdjustEvent(RunAdjustEvent.RunLogChanged(it)) },
        onSave = { actions.onSaveSet(open.row, null, null) },
        onDismiss = dismissSheet,
        snackbarHostState = snackbarHostState,
      )
    is RunSheet.Metcon ->
      MetconResultSheet(
        state = open.draft,
        onEvent = actions.onMetconEvent,
        onSave = actions.onSaveMetcon,
        onDismiss = dismissSheet,
        snackbarHostState = snackbarHostState,
      )
    is RunSheet.ItemEdit ->
      ItemEditSheet(
        state = open.draft,
        onEvent = { actions.onAdjustEvent(RunAdjustEvent.ItemEdit(it)) },
        onPickExercise = { actions.onAdjustEvent(RunAdjustEvent.OpenPickerFromItem) },
        onSave = { actions.onAdjustEvent(RunAdjustEvent.SaveItem(open.block, open.item, it)) },
        onDelete = { actions.onAdjustEvent(RunAdjustEvent.DeleteItem(open.block, open.item)) },
        onDismiss = dismissSheet,
        snackbarHostState = snackbarHostState,
      )
    is RunSheet.TimerEdit ->
      TimerEditSheet(
        state = open.draft,
        onEvent = { actions.onAdjustEvent(RunAdjustEvent.TimerEdit(it)) },
        onSave = { actions.onAdjustEvent(RunAdjustEvent.SaveTimer(open.block, it)) },
        onDismiss = dismissSheet,
        snackbarHostState = snackbarHostState,
      )
    is RunSheet.ExercisePicker ->
      ExercisePickerSheet(
        options = filterOptions(open.options, open.query),
        query = open.query,
        onQueryChange = { actions.onAdjustEvent(RunAdjustEvent.Query(it)) },
        onPick = { actions.onAdjustEvent(RunAdjustEvent.PickExercise(it)) },
        onDismiss = dismissSheet,
        snackbarHostState = snackbarHostState,
      )
    is RunSheet.Technique -> {
      val item = items.getOrNull(open.item)
      TechniqueSheet(
        name = open.content.name,
        images = open.content.images,
        instructions = open.content.instructions,
        nameEnglish = open.content.nameEnglish,
        source = open.content.source,
        doseText = item?.let { doseText(it.item) },
        note = item?.item?.note,
        onEdit = { actions.onAdjustEvent(RunAdjustEvent.Open) },
        onDismiss = dismissSheet,
        snackbarHostState = snackbarHostState,
      )
    }
    null -> Unit
  }
}

/** Shows dictation messages in the Route's single snackbar host; retry reopens Adjust (F11). */
@Composable
private fun DictationMessagesEffect(
  messages: Flow<PreviewMessage>,
  snackbarHostState: SnackbarHostState,
  onRetry: () -> Unit,
) {
  val messageTexts =
    mapOf(
      PreviewMessage.Microphone to stringResource(R.string.preview_no_microphone),
      PreviewMessage.NoSpeech to stringResource(R.string.preview_no_speech),
      PreviewMessage.RecognitionFailed to stringResource(R.string.preview_recognition_failed),
      PreviewMessage.ModelDownloadFailed to stringResource(R.string.preview_model_download_failed),
      PreviewMessage.EditRejected to stringResource(R.string.preview_edit_rejected),
    )
  val retryText = stringResource(R.string.preview_retry)
  val currentOnRetry by rememberUpdatedState(onRetry)
  LaunchedEffect(messages) {
    messages.collect { message ->
      val retryable = message == PreviewMessage.ModelDownloadFailed
      val result =
        snackbarHostState.showSnackbar(
          message = messageTexts.getValue(message),
          actionLabel = if (retryable) retryText else null,
          duration = if (retryable) SnackbarDuration.Long else SnackbarDuration.Short,
        )
      if (result == SnackbarResult.ActionPerformed) currentOnRetry()
    }
  }
}

/** Items of the current block, empty until the run is ready. */
private fun RunScreenState.blockItems(): List<ItemUi> =
  (this as? RunScreenState.Ready)?.run?.block?.items.orEmpty()

/** The app targets API 35+, where notifications need a runtime grant. */
private fun needsNotificationPermission(context: Context): Boolean =
  context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
    PackageManager.PERMISSION_GRANTED
