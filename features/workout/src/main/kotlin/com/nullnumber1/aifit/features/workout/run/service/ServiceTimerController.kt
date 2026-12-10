package com.nullnumber1.aifit.features.workout.run.service

import android.content.Context
import android.content.Intent
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/**
 * UI-facing controller. Every runtime command, including stop, goes to the same dispatcher so their
 * order is preserved. A run brings up the foreground service only after the engine accepted it, so
 * a rejected start leaves no notification. Stopping clears the runtime; the service's observer then
 * dismisses itself, so no service is started from the background.
 */
class ServiceTimerController(
  private val context: Context,
  private val runtime: WorkoutTimerController,
  private val dispatcher: CoroutineDispatcher = TimerRuntimeHolder.dispatcher,
) : WorkoutTimerController by runtime {
  private val scope = CoroutineScope(SupervisorJob() + dispatcher)

  override fun startBlock(
    workoutId: String,
    blockIndex: Int,
    format: BlockFormat,
    spec: TimerSpec,
  ) {
    command {
      runtime.startBlock(workoutId, blockIndex, format, spec)
      show()
    }
  }

  override fun startRest(workoutId: String, blockIndex: Int, seconds: Int) {
    command {
      runtime.startRest(workoutId, blockIndex, seconds)
      show()
    }
  }

  override fun pause() = command { runtime.pause() }

  override fun resume() = command { runtime.resume() }

  override fun skipPhase() = command { runtime.skipPhase() }

  override fun finish() = command { runtime.finish() }

  override fun stop() {
    // The service observes the runtime and dismisses itself. Starting it from here would be a
    // background service start, forbidden on API 35+ and leaving the notification behind.
    command { runtime.stop() }
  }

  override fun clearSnapshot() = command { runtime.clearSnapshot() }

  private fun command(block: () -> Unit) {
    scope.launchTimerOperation(block)
  }

  private fun show() {
    context.startForegroundService(intent(WorkoutTimerService.ACTION_SHOW))
  }

  private fun intent(action: String) =
    Intent(context, WorkoutTimerService::class.java).setAction(action)
}
