package com.nullnumber1.aifit.features.workout.run.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.IBinder
import androidx.annotation.VisibleForTesting
import com.nullnumber1.aifit.core.timer.runtime.TimerRuntime
import com.nullnumber1.aifit.core.timer.runtime.TimerSnapshotStore
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground service for a running timer: notification controls, call pause and signal playback.
 */
open class WorkoutTimerService
internal constructor(
  private val runtimeProvider: (Context) -> TimerRuntime,
  private val storeProvider: (Context) -> TimerSnapshotStore,
  private val dispatcher: CoroutineDispatcher,
) : Service() {
  constructor() :
    this(
      { context -> TimerRuntimeHolder.get(context) },
      { context -> TimerRuntimeHolder.snapshotStore(context) },
      TimerRuntimeHolder.dispatcher,
    )

  private val runtime by lazy { runtimeProvider(applicationContext) }
  private val store by lazy { storeProvider(applicationContext) }
  private val commands = CoroutineScope(SupervisorJob() + dispatcher)
  private val observer = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var observing: Job? = null
  @Volatile private var inForeground = false
  private lateinit var factory: TimerNotificationFactory
  private var audio: AudioManager? = null
  private var modeListener: AudioManager.OnModeChangedListener? = null
  private val callPauseGate = CallPauseGate(CALL_MODES, AudioManager.MODE_NORMAL)

  override fun onCreate() {
    super.onCreate()
    factory = TimerNotificationFactory(this)
    factory.createChannel()
    // Restore was already queued by the holder; repeat it here for a service that outlived the
    // runtime. Both calls are serialized on the runtime dispatcher and clear a rejected snapshot.
    dispatch { restoreTimer(runtime, store) }
    observing = observer.launch { observeStatus() }
    val listener = AudioManager.OnModeChangedListener { mode -> onModeChanged(mode) }
    audio =
      getSystemService(AudioManager::class.java)?.also {
        it.addOnModeChangedListener(Executor { command -> command.run() }, listener)
      }
    modeListener = listener
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_SHOW -> show(runtime.status.value)
      ACTION_PAUSE -> dispatch { runtime.pause() }
      ACTION_RESUME -> dispatch { runtime.resume() }
      ACTION_SKIP -> dispatch { runtime.skipPhase() }
      ACTION_STOP ->
        dispatch {
          runtime.stop()
          stopTimerService()
        }
      ACTION_DISMISS -> {
        // The controller already stopped the runtime on its dispatcher. A dismiss delivered after
        // a queued start must not remove the notification of that new run.
        if (runtime.status.value == null) stopTimerService()
      }
    }
    if (intent == null) {
      // START_STICKY restart without a snapshot: restore has been queued by onCreate, so stop a
      // service with no timer instead of leaving an idle notification with a no-op Stop button.
      dispatch { if (runtime.status.value == null) stopSelf() }
    }
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  /** Mode changes from [AudioManager] are routed through the gate on the runtime dispatcher. */
  @VisibleForTesting
  internal fun onModeChanged(mode: Int) {
    dispatch {
      val paused = runtime.status.value?.paused
      // With no timer a call must not raise a flag: a timer restored paused later would be resumed
      // by this call's MODE_NORMAL even though the pause was manual.
      if (paused != null) {
        when (callPauseGate.onModeChanged(mode, paused)) {
          CallAction.Pause -> runtime.pause()
          CallAction.Resume -> runtime.resume()
          CallAction.None -> Unit
        }
      }
    }
  }

  override fun onDestroy() {
    modeListener?.let { audio?.removeOnModeChangedListener(it) }
    observing?.cancel()
    commands.cancel()
    observer.cancel()
    super.onDestroy()
  }

  private fun show(status: TimerStatus?) {
    // startForeground is allowed without POST_NOTIFICATIONS, but #72 must request it for the
    // notification and its controls to be visible in the shade on Android 13+.
    @SuppressLint("MissingPermission")
    startForeground(
      NOTIFICATION_ID,
      factory.build(status),
      ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
    )
    inForeground = true
  }

  private fun dispatch(block: () -> Unit) {
    commands.launchTimerOperation(block)
  }

  private fun stopTimerService() {
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
    inForeground = false
  }

  private suspend fun observeStatus() {
    runtime.status
      .map { it?.let { status -> Triple(status.state.phase, status.state.round, status.paused) } }
      .distinctUntilChanged()
      .collect { _ ->
        // The gate and the status it reads must share the runtime dispatcher: a status captured on
        // Main can be stale by the time it is applied, so read it inside the dispatched block.
        dispatch { callPauseGate.onStatus(runtime.status.value?.paused) }
        val status = runtime.status.value
        if (status == null) return@collect
        // Repeating startForeground updates the ongoing notification. Shutdown is explicit (STOP,
        // DISMISS or a sticky restart with no snapshot) so a stop queued before a new start cannot
        // stop the service that is about to show the new run.
        show(status)
      }
  }

  companion object {
    const val ACTION_SHOW = "com.nullnumber1.aifit.timer.SHOW"
    const val ACTION_PAUSE = "com.nullnumber1.aifit.timer.PAUSE"
    const val ACTION_RESUME = "com.nullnumber1.aifit.timer.RESUME"
    const val ACTION_SKIP = "com.nullnumber1.aifit.timer.SKIP"
    const val ACTION_STOP = "com.nullnumber1.aifit.timer.STOP"
    const val ACTION_DISMISS = "com.nullnumber1.aifit.timer.DISMISS"
    const val NOTIFICATION_ID = 1007
    private val CALL_MODES =
      setOf(
        AudioManager.MODE_RINGTONE,
        AudioManager.MODE_IN_CALL,
        AudioManager.MODE_IN_COMMUNICATION,
        AudioManager.MODE_CALL_SCREENING,
      )
  }
}
