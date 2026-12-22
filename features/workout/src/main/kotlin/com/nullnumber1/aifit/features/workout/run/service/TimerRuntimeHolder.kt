package com.nullnumber1.aifit.features.workout.run.service

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.timer.runtime.TimerRuntime
import com.nullnumber1.aifit.core.timer.runtime.TimerSnapshotStore
import java.util.logging.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private val timerOperationsLogger: Logger =
  Logger.getLogger("com.nullnumber1.aifit.features.workout.run.service.TimerOperations")

/** Runs a timer command on [this] scope, logging only the failure type; errors still propagate. */
internal fun CoroutineScope.launchTimerOperation(block: () -> Unit): Job = launch {
  runCatching { block() }
    .onFailure { failure ->
      if (failure is Error) throw failure
      timerOperationsLogger.warning("Timer operation failed: ${failure::class.java.simpleName}")
    }
}

/**
 * Restores a run and drops a snapshot the engine rejects. Such a snapshot is valid JSON but cannot
 * be rebuilt (for example after validation changed), so leaving it would crash on every start,
 * including START_STICKY restarts. The block is then treated as interrupted, like a foreign boot.
 */
internal fun restoreTimer(runtime: TimerRuntime, store: TimerSnapshotStore) {
  runCatching { runtime.restore() }
    .onFailure { failure ->
      runCatching { store.clear() }
        .onFailure { clearFailure ->
          if (clearFailure is Error) throw clearFailure
          timerOperationsLogger.warning(
            "Timer snapshot clear failed: ${clearFailure::class.java.simpleName}",
          )
        }
      if (failure is Error) throw failure
      timerOperationsLogger.warning("Timer snapshot rejected: ${failure::class.java.simpleName}")
    }
}

/**
 * Temporary process-wide holder until Metro owns the timer (#101). The one dispatcher is shared by
 * the runtime's tick loop and by every command routed from the service and its controller:
 * [TimerRuntime] has no synchronization, so all of its calls must stay on this dispatcher. Restore
 * is queued when the singleton is created, before any command can be dispatched; a rejected
 * snapshot is cleared there rather than crashing the process.
 */
object TimerRuntimeHolder {
  internal val dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)

  private var instance: Instance? = null

  /** Read once, when the timer is created. Tests replace it after [resetForTests]. */
  @VisibleForTesting
  internal var tonePlayers: TonePlayerFactory = TonePlayerFactory(::AndroidTonePlayer)

  fun get(context: Context): TimerRuntime = synchronized(this) { instance(context).runtime }

  /** The store belonging to the singleton, used by the service to discard a rejected snapshot. */
  internal fun snapshotStore(context: Context): TimerSnapshotStore =
    synchronized(this) { instance(context).store }

  private fun instance(context: Context): Instance {
    instance?.let {
      return it
    }
    val app = context.applicationContext
    val store = SharedPrefsTimerSnapshotStore(app)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val runtime =
      TimerRuntime(
        store,
        ElapsedTimeSource(SystemClock::elapsedRealtimeNanos),
        TimerTones(AndroidToneOutput(app, tonePlayers)),
        scope,
      )
    val created = Instance(runtime, store, scope)
    instance = created
    scope.launchTimerOperation {
      restoreTimer(runtime, store)
      // A restored run would otherwise tick without a foreground service or notification when the
      // holder is first touched from the UI: with the screen locked its signals stop. Bring the
      // service up as soon as the snapshot has been accepted.
      val status = runtime.status.value
      if (status != null && status.state.phase != TimerPhase.Finished) {
        app.startForegroundService(
          Intent(app, WorkoutTimerService::class.java).setAction(WorkoutTimerService.ACTION_SHOW),
        )
      }
    }
    return created
  }

  /** Isolates restore tests: the holder is a process-wide singleton. */
  @VisibleForTesting
  internal fun resetForTests() =
    synchronized(this) {
      instance?.scope?.cancel()
      instance = null
      tonePlayers = TonePlayerFactory(::AndroidTonePlayer)
    }

  private data class Instance(
    val runtime: TimerRuntime,
    val store: TimerSnapshotStore,
    val scope: CoroutineScope,
  )
}
