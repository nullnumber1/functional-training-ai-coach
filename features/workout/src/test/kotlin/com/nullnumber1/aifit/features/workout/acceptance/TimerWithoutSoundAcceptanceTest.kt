package com.nullnumber1.aifit.features.workout.acceptance

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import android.os.VibratorManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.features.workout.run.service.ServiceTimerController
import com.nullnumber1.aifit.features.workout.run.service.SharedPrefsTimerSnapshotStore
import com.nullnumber1.aifit.features.workout.run.service.TimerRuntimeHolder
import com.nullnumber1.aifit.features.workout.run.service.WorkoutTimerService
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** #711: the real timer of the app on a device whose audio system gives no tone generator. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], shadows = [AudioSystemShadow::class])
class TimerWithoutSoundAcceptanceTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()

  @Before
  fun setUp() {
    AudioSystem.reset()
    TimerRuntimeHolder.resetForTests()
    Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
  }

  @After fun tearDown() = TimerRuntimeHolder.resetForTests()

  @Test
  fun `a timer without sound starts and counts and finishes`() = runBlocking {
    AudioSystem.canCreate = { false }
    val timer = TimerRuntimeHolder.get(app)

    withContext(TimerRuntimeHolder.dispatcher) { timer.startRest("w", 0, 60) }
    assertNotEquals(TimerPhase.Finished, timer.await { true }.state.phase)

    ShadowSystemClock.advanceBy(Duration.ofSeconds(20))
    val counting = timer.await { it.state.totalElapsed >= 20.seconds }
    assertNotEquals(TimerPhase.Finished, counting.state.phase)

    ShadowSystemClock.advanceBy(Duration.ofSeconds(45))
    timer.await { it.state.phase == TimerPhase.Finished }
    // The final status is published after the signals of the same tick or before them.
    withContext(TimerRuntimeHolder.dispatcher) {}
    assertTrue(AudioSystem.requests.isNotEmpty(), "setup: no signal asked for a tone")
    val vibrator = app.getSystemService(VibratorManager::class.java).defaultVibrator
    assertEquals(
      listOf(300L, 150L, 300L),
      shadowOf(vibrator).pattern?.dropWhile { it == 0L },
      "the finish vibrates",
    )
  }

  @Test
  fun `the tone generator is not created on the main thread`() = runBlocking {
    val timer = TimerRuntimeHolder.get(app)

    withContext(TimerRuntimeHolder.dispatcher) {
      timer.startRest("w", 0, 60)
      timer.finish()
    }

    assertEquals(listOf(false), AudioSystem.requests.map { it.onMainThread })
    assertTrue(AudioSystem.played.isNotEmpty(), "the finish has its tone")
  }

  @Test
  fun `the run goes on when its screen is opened again without sound`() = runBlocking {
    AudioSystem.canCreate = { false }
    val first = ServiceTimerController(app, TimerRuntimeHolder.get(app))
    first.startBlock("w", 2, BlockFormat.ForTime, TimerSpec(null, 600, null, null, null, null))
    val started = first.await { true }
    ShadowSystemClock.advanceBy(Duration.ofSeconds(30))

    val second = ServiceTimerController(app, TimerRuntimeHolder.get(app))
    val shown = second.await { it.state.totalElapsed >= 30.seconds }

    assertEquals(started.startedAtNanos, shown.startedAtNanos)
    assertEquals("w" to 2, shown.workoutId to shown.blockIndex)
    second.finish()
    second.await { it.state.phase == TimerPhase.Finished }
    assertTrue(AudioSystem.requests.isNotEmpty(), "setup: no signal asked for a tone")
  }

  @Test
  fun `a running timer is restored without sound`() = runBlocking {
    AudioSystem.canCreate = { false }
    val snapshot = runningSnapshot()
    SharedPrefsTimerSnapshotStore(app).save(snapshot)
    ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
    shadowOf(app).clearStartedServices()

    val timer = TimerRuntimeHolder.get(app)
    val restored = timer.await { it.state.totalElapsed >= 5.seconds }
    // The restore is queued before this block, so the service has been asked for after it.
    withContext(TimerRuntimeHolder.dispatcher) {}

    assertEquals(snapshot.startedAtNanos, restored.startedAtNanos)
    assertTrue(
      shadowOf(app).allStartedServices.any { it.action == WorkoutTimerService.ACTION_SHOW },
      "the service of the restored run is not started",
    )
    assertEquals(
      snapshot.startedAtNanos,
      assertNotNull(SharedPrefsTimerSnapshotStore(app).load(), "deleted snapshot").startedAtNanos,
    )
  }

  @Test
  fun `the timer service starts without sound`() = runBlocking {
    AudioSystem.canCreate = { false }
    SharedPrefsTimerSnapshotStore(app).save(runningSnapshot())

    val controller = Robolectric.buildService(WorkoutTimerService::class.java).create()
    try {
      val show = Intent(app, WorkoutTimerService::class.java)
      controller.get().onStartCommand(show.setAction(WorkoutTimerService.ACTION_SHOW), 0, 1)
      TimerRuntimeHolder.get(app).await { true }
      withContext(TimerRuntimeHolder.dispatcher) {}
      shadowOf(Looper.getMainLooper()).idle()

      val service = shadowOf(controller.get())
      assertEquals(WorkoutTimerService.NOTIFICATION_ID, service.lastForegroundNotificationId)
      assertFalse(service.isStoppedBySelf, "the service of a running timer stopped")
    } finally {
      controller.destroy()
    }
  }

  /** The timer ticks in real time, so its next status is awaited and not slept for. */
  private suspend fun WorkoutTimerController.await(
    condition: (TimerStatus) -> Boolean,
  ): TimerStatus = withTimeout(WAIT_MS) { status.filterNotNull().first(condition) }

  private fun runningSnapshot() =
    TimerSnapshot(
      workoutId = "w",
      blockIndex = 0,
      format = BlockFormat.Sets,
      spec = TimerSpec(60, null, null, null, null, null),
      restOnly = true,
      startedAtNanos = SystemClock.elapsedRealtimeNanos(),
      pausedTotalNanos = 0L,
      pausedAtNanos = null,
      skippedNanos = 0L,
      finishedAtNanos = null,
      signalledUntilNanos = 0L,
    )

  private companion object {
    const val WAIT_MS = 10_000L
  }
}
