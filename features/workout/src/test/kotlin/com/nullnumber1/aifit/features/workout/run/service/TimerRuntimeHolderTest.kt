package com.nullnumber1.aifit.features.workout.run.service

import android.app.Application
import android.os.SystemClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerRuntimeHolderTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()
  private val shadow = Shadows.shadowOf(app)

  @Before fun reset() = TimerRuntimeHolder.resetForTests()

  @Test
  fun `restoring a running snapshot starts the foreground service`() = runBlocking {
    Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
    SharedPrefsTimerSnapshotStore(app).save(runningSnapshot())
    shadow.clearStartedServices()

    val runtime = TimerRuntimeHolder.get(app)
    // The restore is queued on the same single-threaded dispatcher; a block dispatched afterwards
    // runs only once that restore has finished.
    withContext(TimerRuntimeHolder.dispatcher) { Unit }

    assertNotNull(runtime.status.value)
    assertTrue(
      shadow.allStartedServices.any { it.action == WorkoutTimerService.ACTION_SHOW },
      "SHOW was not sent: ${shadow.allStartedServices.map { it.action }}",
    )
  }

  @Test
  fun `a restored finished phase does not start the foreground service`() = runBlocking {
    Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
    val started = SystemClock.elapsedRealtimeNanos() - 5_000_000L
    SharedPrefsTimerSnapshotStore(app)
      .save(
        runningSnapshot().copy(startedAtNanos = started, finishedAtNanos = started + 1_000_000L),
      )
    shadow.clearStartedServices()

    TimerRuntimeHolder.get(app)
    withContext(TimerRuntimeHolder.dispatcher) { Unit }

    assertTrue(shadow.allStartedServices.isEmpty())
  }

  @Test
  fun `an absent snapshot does not start the foreground service`() = runBlocking {
    SharedPrefsTimerSnapshotStore(app).clear()
    shadow.clearStartedServices()

    TimerRuntimeHolder.get(app)
    withContext(TimerRuntimeHolder.dispatcher) { Unit }

    assertTrue(shadow.allStartedServices.isEmpty())
  }

  @Test
  fun `the timer runs and restores while a tone player cannot be created`() = runBlocking {
    Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
    SharedPrefsTimerSnapshotStore(app).save(runningSnapshot())
    shadow.clearStartedServices()
    val threads = mutableListOf<Thread>()
    TimerRuntimeHolder.tonePlayers = TonePlayerFactory {
      threads += Thread.currentThread()
      throw UnsupportedOperationException("no audio track")
    }

    val runtime = TimerRuntimeHolder.get(app)
    withContext(TimerRuntimeHolder.dispatcher) { Unit }

    assertNotNull(runtime.status.value)
    assertNotNull(SharedPrefsTimerSnapshotStore(app).load())
    assertTrue(shadow.allStartedServices.any { it.action == WorkoutTimerService.ACTION_SHOW })
    assertTrue(threads.isEmpty(), "a player was created together with the timer")
    assertSame(runtime, TimerRuntimeHolder.get(app))

    withContext(TimerRuntimeHolder.dispatcher) { runtime.finish() }

    assertEquals(TimerPhase.Finished, runtime.status.value?.state?.phase)
    assertTrue(threads.isNotEmpty(), "the finish signal did not try to play")
    assertTrue(Thread.currentThread() !in threads, "a player was created on the main thread")
  }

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
}
