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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.label.doseText
import com.nullnumber1.aifit.core.ui.permission.DictationMessagesEffect
import com.nullnumber1.aifit.core.ui.permission.dictationSnackbar
import com.nullnumber1.aifit.core.ui.permission.dispatchDictationPermission
import com.nullnumber1.aifit.core.ui.permission.openAppSettings
import com.nullnumber1.aifit.core.ui.permission.rememberDictationPermissionRequest
import com.nullnumber1.aifit.core.ui.permission.rememberNotificationPermissionThen
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheet
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.edit.ExercisePickerSheet
import com.nullnumber1.aifit.features.workout.edit.ItemEditSheet
import com.nullnumber1.aifit.features.workout.edit.TimerEditSheet
import com.nullnumber1.aifit.features.workout.edit.filterOptions
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.run.ui.RunPlanList
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen

/**
 * Connected run screen: the screen and its sheets stay stateless, every event goes to the VM.
 * Notifications are requested once by the first action that starts the timer service; a refusal
 * never blocks the timer.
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
  val sheet by viewModel.sheet.collectAsStateWithLifecycle()
  val adjust by viewModel.adjust.collectAsStateWithLifecycle()
  val currentOnOpenSummary by rememberUpdatedState(onOpenSummary)
  val context = LocalContext.current
  // One collector and one host state for the whole Route: the host below belongs to the run
  // screen only with no sheet open; each modal sheet hosts the same state above the scrim (F11).
  val snackbarHostState = remember { SnackbarHostState() }
  val messageTexts =
    mapOf(
      PreviewMessage.Microphone to stringResource(R.string.preview_no_microphone),
      PreviewMessage.MicrophonePermanentlyDenied to stringResource(R.string.preview_no_microphone),
      PreviewMessage.NoSpeech to stringResource(R.string.preview_no_speech),
      PreviewMessage.RecognitionFailed to stringResource(R.string.preview_recognition_failed),
      PreviewMessage.ModelDownloadFailed to stringResource(R.string.preview_model_download_failed),
      PreviewMessage.EditRejected to stringResource(R.string.preview_edit_rejected),
    )
  val retryText = stringResource(R.string.preview_retry)
  val openSettingsText = stringResource(CoreUiR.string.dictation_open_settings)
  var notificationsAsked by rememberSaveable { mutableStateOf(false) }
  val notificationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      // The timer runs either way; without the permission only its notification is hidden.
    }
  // One ask for the whole run: whichever action first brings up WorkoutTimerService requests the
  // permission, so a set-only workout gets the lock-screen notification on its first Rest too.
  // The action runs at the tap; the dialog never delays the countdown.
  val askNotificationPermission = {
    if (!notificationsAsked) {
      notificationsAsked = true
      if (needsNotificationPermission(context)) {
        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }
  val requestDictation = rememberDictationPermissionRequest { result ->
    dispatchDictationPermission(
      result,
      onGranted = { viewModel.onAdjustEvent(RunAdjustEvent.Dictation.Toggle) },
      onDenied = { viewModel.onAdjustEvent(RunAdjustEvent.Dictation.PermissionDenied) },
      onDeniedPermanently = {
        viewModel.onAdjustEvent(RunAdjustEvent.Dictation.PermissionDeniedPermanently)
      },
    )
  }
  // The sheet only emits Toggle; the Route owns the microphone permission (F11).
  val onAdjustEvent: (RunAdjustEvent) -> Unit = { event ->
    if (event == RunAdjustEvent.Dictation.Toggle) requestDictation()
    else viewModel.onAdjustEvent(event)
  }
  val requestDownloadModel = rememberNotificationPermissionThen {
    onAdjustEvent(RunAdjustEvent.Dictation.Download)
  }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is RunEvent.OpenSummary -> currentOnOpenSummary(event.id)
      }
    }
  }
  DictationMessagesEffect(viewModel.messageEvents, snackbarHostState) { message ->
    dictationSnackbar(
      message = messageTexts.getValue(message),
      isPermanent = message == PreviewMessage.MicrophonePermanentlyDenied,
      isDownloadFailed = message == PreviewMessage.ModelDownloadFailed,
      retryText = retryText,
      openSettingsText = openSettingsText,
      // Retry from the run screen: open Adjust so progress is visible, then download again.
      onRetry = {
        viewModel.onAdjustEvent(RunAdjustEvent.Open)
        viewModel.onAdjustEvent(RunAdjustEvent.Dictation.Download)
      },
      onOpenSettings = context::openAppSettings,
    )
  }
  // Plan-list headings open the technique of the tapped position in the current block, the same
  // hint the hero's info button gives for the current one.
  val onPositionClick: (Int) -> Unit = { item ->
    (state as? RunScreenState.Ready)?.run?.blockIndex?.let { block ->
      onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(block, item))
    }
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
        askNotificationPermission()
        viewModel.startPause()
      },
      onNextBlock = viewModel::nextBlock,
      onRoundTap = viewModel::roundTap,
      // The toolbar sends both "finish early" and "finish workout" here; the state decides. A
      // running for_time block must end through finishEarly so its measured time is saved as a
      // timer draft before the workout closes, even when it is the last block (#543).
      onFinish = {
        val run = (state as? RunScreenState.Ready)?.run
        if (run?.isLastBlock == true && run.canFinishEarly != true) viewModel.nextBlock()
        else viewModel.finishEarly()
      },
      // Both the header control and a position tap open the in-run Adjust sheet.
      onItemClick = { onAdjustEvent(RunAdjustEvent.Open) },
      onPositionClick = onPositionClick,
      onAdjust = { onAdjustEvent(RunAdjustEvent.Open) },
      onBack = onBack,
      onRestart = { viewModel.onAdjustEvent(RunAdjustEvent.Restart) },
      onCancelWorkout = { viewModel.onAdjustEvent(RunAdjustEvent.CancelWorkout) },
      // The hero's info button belongs to the shown page, not to the automatic position.
      onTechnique = {
        val run = (state as? RunScreenState.Ready)?.run
        if (run != null) {
          onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
        }
      },
      onExerciseShown = viewModel::onExerciseShown,
      onRest = {
        askNotificationPermission()
        onAdjustEvent(RunAdjustEvent.Rest)
      },
      onSkipRest = viewModel::skipRest,
      workoutId = workoutId,
      logContent = {
        val items = (state as? RunScreenState.Ready)?.run?.block?.items.orEmpty()
        if (items.isNotEmpty()) RunPlanList(items, onPositionClick = onPositionClick)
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
    RunSheetActions(onAdjustEvent = onAdjustEvent),
  )

  if (adjust?.modelDownloadDialog == true) {
    SpeechModelDownloadDialog(
      totalBytes = SpeechModel.GigaAmV4.totalBytes,
      onDownload = requestDownloadModel,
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
private data class RunSheetActions(val onAdjustEvent: (RunAdjustEvent) -> Unit)

/** All sheets of a run: the F6 sheet and its nested editors. No result is entered here (F8). */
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

  when (sheet) {
    null -> Unit
    is RunSheet.ItemEdit -> RunItemEditSheet(sheet, actions, dismissSheet, snackbarHostState)
    is RunSheet.TimerEdit -> RunTimerEditSheet(sheet, actions, dismissSheet, snackbarHostState)
    is RunSheet.ExercisePicker ->
      RunExercisePickerSheet(sheet, actions, dismissSheet, snackbarHostState)
    is RunSheet.Technique ->
      RunTechniqueSheet(sheet, items, actions, dismissSheet, snackbarHostState)
  }
}

@Composable
private fun RunItemEditSheet(
  open: RunSheet.ItemEdit,
  actions: RunSheetActions,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  ItemEditSheet(
    state = open.draft,
    onEvent = { actions.onAdjustEvent(RunAdjustEvent.ItemEdit(it)) },
    onPickExercise = { actions.onAdjustEvent(RunAdjustEvent.OpenPickerFromItem) },
    onSave = { actions.onAdjustEvent(RunAdjustEvent.SaveItem(open.block, open.item, it)) },
    onDelete = { actions.onAdjustEvent(RunAdjustEvent.DeleteItem(open.block, open.item)) },
    onDismiss = onDismiss,
    snackbarHostState = snackbarHostState,
    onTechnique = { actions.onAdjustEvent(RunAdjustEvent.OpenTechniqueFromItem) },
  )
}

@Composable
private fun RunTimerEditSheet(
  open: RunSheet.TimerEdit,
  actions: RunSheetActions,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  TimerEditSheet(
    state = open.draft,
    onEvent = { actions.onAdjustEvent(RunAdjustEvent.TimerEdit(it)) },
    onSave = { actions.onAdjustEvent(RunAdjustEvent.SaveTimer(open.block, it)) },
    onDismiss = onDismiss,
    snackbarHostState = snackbarHostState,
  )
}

@Composable
private fun RunExercisePickerSheet(
  open: RunSheet.ExercisePicker,
  actions: RunSheetActions,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  ExercisePickerSheet(
    options = filterOptions(open.options, open.query),
    query = open.query,
    onQueryChange = { actions.onAdjustEvent(RunAdjustEvent.Query(it)) },
    onPick = { actions.onAdjustEvent(RunAdjustEvent.PickExercise(it)) },
    onDismiss = onDismiss,
    snackbarHostState = snackbarHostState,
    onTechnique = { actions.onAdjustEvent(RunAdjustEvent.OpenTechniqueFromOption(it)) },
  )
}

/** Technique of a plan row, a draft or a picker row; the source decides dose, note and Edit. */
@Composable
private fun RunTechniqueSheet(
  open: RunSheet.Technique,
  items: List<ItemUi>,
  actions: RunSheetActions,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState,
) {
  val item = items.getOrNull(open.item)
  // A technique opened from the draft or a picker row shows that source, not the plan item.
  val draftItem = open.draft?.toItem()
  val fromPicker = open.returnTo is RunSheet.ExercisePicker
  TechniqueSheet(
    name = open.content.name,
    images = open.content.images,
    instructions = open.content.instructions,
    nameEnglish = open.content.nameEnglish,
    source = open.content.source,
    doseText =
      when {
        draftItem != null -> doseText(draftItem)
        fromPicker -> null
        else -> item?.let { doseText(it.item) }
      },
    note =
      when {
        draftItem != null -> draftItem.note ?: draftItem.newExercise?.description
        fromPicker -> null
        else -> item?.item?.let { it.note ?: it.newExercise?.description }
      },
    onEdit =
      if (open.returnTo == null) {
        { actions.onAdjustEvent(RunAdjustEvent.Open) }
      } else {
        null
      },
    onDismiss = onDismiss,
    snackbarHostState = snackbarHostState,
  )
}

/** Items of the current block, empty until the run is ready. */
private fun RunScreenState.blockItems(): List<ItemUi> =
  (this as? RunScreenState.Ready)?.run?.block?.items.orEmpty()

/** The app targets API 35+, where notifications need a runtime grant. */
private fun needsNotificationPermission(context: Context): Boolean =
  context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
    PackageManager.PERMISSION_GRANTED
