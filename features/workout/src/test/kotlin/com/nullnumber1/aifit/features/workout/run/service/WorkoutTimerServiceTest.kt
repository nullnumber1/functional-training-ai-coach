package com.nullnumber1.aifit.features.workout.run.service

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.core.timer.runtime.TimerRuntime
import com.nullnumber1.aifit.core.timer.runtime.TimerSnapshotStore
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WorkoutTimerServiceTest {
  private class ThreadRecordingStore : TimerSnapshotStore {
    val threads = mutableListOf<String>()
    var loads = 0
      private set

    var clears = 0
      private set

    var snapshot: TimerSnapshot? = null

    override fun load(): TimerSnapshot? {
      loads++
      return snapshot
    }

    override fun save(snapshot: TimerSnapshot) {
      threads += Thread.currentThread().name.substringBefore(" @coroutine")
      this.snapshot = snapshot
    }

    override fun clear() {
      clears++
      snapshot = null
    }
  }

  private companion object {
    lateinit var runtime: TimerRuntime
    lateinit var dispatcher: TestDispatcher
    lateinit var store: ThreadRecordingStore
    lateinit var tones: RecordingToneOutput
  }

  private class TestService :
    WorkoutTimerService(
      runtimeProvider = { runtime },
      storeProvider = { store },
      dispatcher = dispatcher,
    )

  private val context: Context = ApplicationProvider.getApplicationContext()
  private lateinit var service: TestService

  @Before fun setUp() = startFixture(withTimer = true)

  private fun startFixture(
    withTimer: Boolean,
    snapshot: TimerSnapshot? = null,
    show: Boolean = withTimer,
  ) {
    if (::service.isInitialized) service.onDestroy()
    val scheduler = kotlinx.coroutines.test.TestCoroutineScheduler()
    dispatcher = StandardTestDispatcher(scheduler)
    store = ThreadRecordingStore()
    store.snapshot = snapshot
    tones = RecordingToneOutput()
    runtime =
      TimerRuntime(
        store,
        ElapsedTimeSource { scheduler.currentTime * 1_000_000 },
        TimerTones(tones),
        CoroutineScope(SupervisorJob() + dispatcher),
      )
    if (withTimer) {
      runtime.startBlock("w", 0, BlockFormat.Intervals, TimerSpec(null, null, null, 10, 5, 2))
    }
    settle()
    service = Robolectric.buildService(TestService::class.java).create().get()
    settle()
    if (show) {
      service.onStartCommand(intent(WorkoutTimerService.ACTION_SHOW), 0, 1)
      settle()
      store.threads.clear()
    }
  }

  @After
  fun tearDown() {
    service.onDestroy()
  }

  @Test
  fun `restore is queued at service start before any command`() {
    assertEquals(1, store.loads)
  }

  @Test
  fun `rejected snapshot at service start is cleared without crashing`() {
    startFixture(withTimer = false, snapshot = rejectedSnapshot())

    assertEquals(1, store.clears)
    assertNull(store.snapshot)
    assertNull(runtime.status.value)
  }

  @Test
  fun `show starts a special use foreground service`() {
    val shadow = Shadows.shadowOf(service)

    assertEquals(WorkoutTimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
    assertNotNull(shadow.lastForegroundNotification)
  }

  @Test
  fun `sticky restart without a timer stops the service`() {
    startFixture(withTimer = false)

    service.onStartCommand(null, 0, 1)
    settle()

    assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    assertNull(Shadows.shadowOf(service).lastForegroundNotification)
  }

  @Test
  fun `sticky restart with a live timer keeps the service and shows the notification`() {
    startFixture(withTimer = true, show = false)

    service.onStartCommand(null, 0, 1)
    settle()

    val shadow = Shadows.shadowOf(service)
    assertFalse(shadow.isStoppedBySelf)
    assertEquals(WorkoutTimerService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
  }

  @Test
  fun `pause action pauses the runtime`() {
    service.onStartCommand(intent(WorkoutTimerService.ACTION_PAUSE), 0, 1)
    settle()

    assertTrue(runtime.status.value!!.paused)
  }

  @Test
  fun `skip action plays the tone returned by skipPhase`() {
    dispatcher.scheduler.advanceTimeBy(12_000)
    settle()
    tones.tones.clear()

    service.onStartCommand(intent(WorkoutTimerService.ACTION_SKIP), 0, 1)
    settle()

    assertEquals(ToneGenerator.TONE_PROP_BEEP2 to 400, tones.tones.last())
  }

  @Test
  fun `stop action stops the runtime and the service`() {
    service.onStartCommand(intent(WorkoutTimerService.ACTION_STOP), 0, 1)
    settle()

    assertNull(runtime.status.value)
    assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
  }

  @Test
  fun `show without a run dismisses the idle notification`() {
    startFixture(withTimer = false)
    service.onStartCommand(intent(WorkoutTimerService.ACTION_SHOW), 0, 1)
    settle()
    // The null-status check is queued on the runtime queue and processed on the next settle.
    settle()

    assertNull(runtime.status.value)
    assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    assertTrue(Shadows.shadowOf(service).isForegroundStopped)
  }

  @Test
  fun `invalid start command is logged instead of reaching the uncaught handler`() {
    val uncaught = mutableListOf<Throwable>()
    val previous = Thread.currentThread().uncaughtExceptionHandler
    Thread.currentThread().setUncaughtExceptionHandler { _, failure -> uncaught += failure }
    try {
      val before = runtime.status.value
      val controller = ServiceTimerController(context, runtime, dispatcher)

      controller.startBlock("w", 0, BlockFormat.Flow, TimerSpec(null, null, null, null, null, null))
      settle()

      assertTrue(uncaught.isEmpty(), uncaught.toString())
      assertEquals(before, runtime.status.value)
    } finally {
      Thread.currentThread().setUncaughtExceptionHandler(previous)
    }
  }

  @Test
  fun `a rejected engine start does not show an idle foreground notification`() {
    startFixture(withTimer = false)
    val app = context.applicationContext as Application
    Shadows.shadowOf(app).clearStartedServices()
    val controller = ServiceTimerController(context, runtime, dispatcher)

    controller.startBlock("w", 0, BlockFormat.Amrap, TimerSpec(0, null, null, null, null, null))
    settle()

    assertNull(runtime.status.value)
    assertTrue(Shadows.shadowOf(app).allStartedServices.isEmpty())
  }

  @Test
  fun `controller stop dismisses the service without starting it from the background`() {
    val app = context.applicationContext as Application
    val controller = ServiceTimerController(context, runtime, dispatcher)
    Shadows.shadowOf(app).clearStartedServices()

    controller.stop()
    settle()
    // The observer sees the cleared status on Main and queues the dismissal on the runtime queue.
    settle()

    assertNull(runtime.status.value)
    assertTrue(Shadows.shadowOf(app).allStartedServices.isEmpty())
    assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    assertTrue(Shadows.shadowOf(service).isForegroundStopped)
  }

  @Test
  fun `a show delivered after an immediate stop leaves no idle notification`() {
    startFixture(withTimer = false, show = false)
    val app = context.applicationContext as Application
    val shadowApp = Shadows.shadowOf(app)
    shadowApp.clearStartedServices()
    val controller = ServiceTimerController(context, runtime, dispatcher)

    controller.startBlock("w", 0, BlockFormat.Intervals, TimerSpec(null, null, null, 10, 5, 2))
    controller.stop()
    settle()
    settle()
    assertNull(runtime.status.value)

    val delivered = shadowApp.allStartedServices.toList()
    assertTrue(delivered.any { it.action == WorkoutTimerService.ACTION_SHOW })
    val fresh = Robolectric.buildService(TestService::class.java).create().get()
    try {
      delivered.forEach { fresh.onStartCommand(it, 0, 1) }
      settle()
      settle()

      val shadow = Shadows.shadowOf(fresh)
      assertTrue(
        shadow.lastForegroundNotification == null || shadow.isForegroundStopped,
        "an idle foreground notification is left behind",
      )
    } finally {
      fresh.onDestroy()
    }
  }

  @Test
  fun `controller stop then startRest keeps the new timer and the service`() {
    val controller = ServiceTimerController(context, runtime, dispatcher)

    controller.stop()
    controller.startRest("w", 1, 60)
    settle()

    val started = runtime.status.value
    assertNotNull(started)
    assertTrue(started.restOnly)
    assertEquals(1, started.blockIndex)

    // Dismissal delivered after the queued start must see the new run and leave its service alone.
    service.onStartCommand(intent(WorkoutTimerService.ACTION_DISMISS), 0, 1)
    service.onStartCommand(intent(WorkoutTimerService.ACTION_SHOW), 0, 1)
    settle()
    settle()

    val after = runtime.status.value
    assertNotNull(after)
    assertTrue(after.restOnly)
    assertFalse(Shadows.shadowOf(service).isStoppedBySelf)
  }

  @Test
  fun `controller stop clears the runtime and dismisses the service`() {
    val controller = ServiceTimerController(context, runtime, dispatcher)

    controller.stop()
    settle()
    // The observer sees the cleared status on Main and queues the dismissal on the runtime queue.
    settle()

    assertNull(runtime.status.value)
    assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    assertTrue(Shadows.shadowOf(service).isForegroundStopped)
  }

  @Test
  fun `ticks do not rebuild the notification but a phase change does`() {
    val manager = context.getSystemService(NotificationManager::class.java)
    val before =
      Shadows.shadowOf(manager).getNotification(WorkoutTimerService.NOTIFICATION_ID).`when`

    dispatcher.scheduler.advanceTimeBy(2_000)
    settle()
    assertEquals(
      before,
      Shadows.shadowOf(manager).getNotification(WorkoutTimerService.NOTIFICATION_ID).`when`,
    )

    dispatcher.scheduler.advanceTimeBy(10_000)
    settle()
    val after = Shadows.shadowOf(manager).getNotification(WorkoutTimerService.NOTIFICATION_ID)
    assertTrue(after.`when` != before, "notification was not rebuilt on the phase change")
  }

  @Test
  fun `commands from several threads stay on the runtime dispatcher`() {
    val threads =
      List(4) { index ->
        Thread { service.onStartCommand(intent(WorkoutTimerService.ACTION_PAUSE), 0, index) }
      }
    threads.forEach { it.start() }
    threads.forEach { it.join() }
    settle()

    assertTrue(runtime.status.value!!.paused)
    assertEquals(1, store.threads.distinct().size, store.threads.toString())
  }

  @Test
  fun `call mode pauses and normal mode resumes the timer`() {
    val pausedChanges = mutableListOf<Boolean>()
    val recording =
      CoroutineScope(SupervisorJob() + dispatcher).launch {
        runtime.status
          .map { it?.paused }
          .distinctUntilChanged()
          .collect { paused -> if (paused != null) pausedChanges += paused }
      }
    settle()

    service.onModeChanged(AudioManager.MODE_RINGTONE)
    settle()
    assertTrue(runtime.status.value!!.paused)

    service.onModeChanged(AudioManager.MODE_IN_CALL)
    settle()
    assertTrue(runtime.status.value!!.paused)

    service.onModeChanged(AudioManager.MODE_NORMAL)
    settle()
    assertFalse(runtime.status.value!!.paused)

    recording.cancel()
    assertEquals(listOf(false, true, false), pausedChanges)
  }

  @Test
  fun `phase remaining time survives a call pause and resume`() {
    dispatcher.scheduler.advanceTimeBy(4_000)
    settle()
    val remainingAtPause = runtime.status.value!!.state.phaseRemaining

    service.onModeChanged(AudioManager.MODE_IN_CALL)
    settle()
    assertEquals(remainingAtPause, runtime.status.value!!.state.phaseRemaining)

    dispatcher.scheduler.advanceTimeBy(30_000)
    settle()
    assertEquals(remainingAtPause, runtime.status.value!!.state.phaseRemaining)

    service.onModeChanged(AudioManager.MODE_NORMAL)
    settle()
    assertEquals(remainingAtPause, runtime.status.value!!.state.phaseRemaining)
    assertFalse(runtime.status.value!!.paused)
  }

  @Test
  fun `manual resume during a call leaves a later manual pause paused`() {
    service.onModeChanged(AudioManager.MODE_IN_CALL)
    settle()
    assertTrue(runtime.status.value!!.paused)

    service.onStartCommand(intent(WorkoutTimerService.ACTION_RESUME), 0, 1)
    settle()
    assertFalse(runtime.status.value!!.paused)

    runtime.pause()
    settle()
    assertTrue(runtime.status.value!!.paused)

    service.onModeChanged(AudioManager.MODE_NORMAL)
    settle()
    assertTrue(runtime.status.value!!.paused)
  }

  @Test
  fun `stop during a call leaves no pending resume`() {
    service.onModeChanged(AudioManager.MODE_IN_CALL)
    settle()
    assertTrue(runtime.status.value!!.paused)

    service.onStartCommand(intent(WorkoutTimerService.ACTION_STOP), 0, 1)
    settle()
    assertNull(runtime.status.value)

    runtime.startBlock("w", 0, BlockFormat.Intervals, TimerSpec(null, null, null, 10, 5, 2))
    runtime.pause()
    settle()
    assertTrue(runtime.status.value!!.paused)

    service.onModeChanged(AudioManager.MODE_NORMAL)
    settle()
    assertTrue(runtime.status.value!!.paused)
  }

  private fun settle() {
    // runCurrent only drains immediate work; advanceUntilIdle would run the tick loop's delays and
    // fast-forward the whole timer.
    dispatcher.scheduler.runCurrent()
    Shadows.shadowOf(Looper.getMainLooper()).idle()
  }

  private fun intent(action: String) = Intent(context, TestService::class.java).setAction(action)

  private fun rejectedSnapshot() =
    TimerSnapshot(
      workoutId = "w",
      blockIndex = -1,
      format = BlockFormat.Amrap,
      spec = TimerSpec(60, null, null, null, null, null),
      restOnly = false,
      startedAtNanos = 0L,
      pausedTotalNanos = 0L,
      pausedAtNanos = null,
      skippedNanos = 0L,
      finishedAtNanos = null,
      signalledUntilNanos = 0L,
    )

  private class RecordingToneOutput : ToneOutput {
    val tones = mutableListOf<Pair<Int, Int>>()

    override fun play(type: Int, durationMs: Int) {
      tones += type to durationMs
    }

    override fun vibrate(durationMs: Long) = Unit

    override fun vibrate(pattern: LongArray) = Unit
  }
}
