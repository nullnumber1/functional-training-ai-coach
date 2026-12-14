package com.nullnumber1.aifit.features.workout.run.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerState
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.core.timer.runtime.SignalSink
import com.nullnumber1.aifit.core.timer.runtime.TimerRuntime
import com.nullnumber1.aifit.core.timer.runtime.TimerSnapshotStore
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerNotificationFactoryTest {
  private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
  private val factory = TimerNotificationFactory(context)

  @Test
  fun `running work shows phase title round subtext countdown and three controls`() {
    val notification = factory.build(status(TimerPhase.Work, round = 3))

    assertEquals(
      "Work",
      notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
    )
    assertEquals(
      "Round 3 of 8",
      notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString(),
    )
    assertEquals(3, notification.actions.size)
    assertEquals(
      listOf(
        context.getString(R.string.timer_notification_pause),
        context.getString(R.string.timer_notification_skip),
        context.getString(R.string.timer_notification_stop),
      ),
      notification.actions.map { it.title.toString() },
    )
    assertTrue(NotificationCompat.getUsesChronometer(notification))
    assertTrue(notification.extras.getBoolean(NotificationCompat.EXTRA_CHRONOMETER_COUNT_DOWN))
  }

  @Test
  fun `uncapped run chronometer keeps the start plus pause base after pause and resume`() =
    runTest(StandardTestDispatcher()) {
      val start = Instant.parse("2026-12-12T10:00:00Z")
      val clock = MutableClock(start)
      var nowNanos = 0L
      val source = ElapsedTimeSource { nowNanos }
      fun advance(duration: Duration) {
        nowNanos += duration.inWholeNanoseconds
        clock.advance(duration)
      }
      val runtime =
        TimerRuntime(
          noStore,
          source,
          SignalSink {},
          backgroundScope,
          clock = clock,
        )
      runtime.startBlock(
        "workout",
        1,
        BlockFormat.ForTime,
        TimerSpec(null, null, null, null, null, null),
      )

      advance(5.minutes)
      runtime.pause()
      advance(1.minutes)
      runtime.resume()
      val status = checkNotNull(runtime.status.value)

      val notification = factory.build(status)

      assertEquals(TimerPhase.Work, status.state.phase)
      assertTrue(NotificationCompat.getUsesChronometer(notification))
      assertFalse(notification.extras.getBoolean(NotificationCompat.EXTRA_CHRONOMETER_COUNT_DOWN))
      val whenInstant = Instant.fromEpochMilliseconds(notification.`when`)
      // The run starts when the work phase starts, after the opening countdown: start + pause +
      // countdown. The elapsed time shown in the shade must equal the screen's phaseElapsed.
      assertEquals(start + 1.minutes + TimerEngine.COUNTDOWN, whenInstant)
      assertEquals(status.state.phaseElapsed, start + 6.minutes - whenInstant)
      // A later build of the same status must not move the base: it is not read from now.
      clock.advance(10.minutes)
      assertEquals(notification.`when`, factory.build(status).`when`)
    }

  @Test
  fun `a finite phase counts down to its end measured from the run start`() {
    val start = Instant.parse("2026-12-12T10:00:00Z")

    // The first work phase starts after the 10 s countdown: 25 s total, 15 s in the phase.
    val first = factory.build(finiteStatus(start, 15.seconds, 45.seconds, 25.seconds))
    assertTrue(first.extras.getBoolean(NotificationCompat.EXTRA_CHRONOMETER_COUNT_DOWN))
    assertEquals(start + 70.seconds, Instant.fromEpochMilliseconds(first.`when`))

    // Round 2 of a 30/30 interval: 80 s total, 10 s in the phase, 20 s left.
    val later = factory.build(finiteStatus(start, 10.seconds, 20.seconds, 80.seconds, round = 2))
    assertTrue(later.extras.getBoolean(NotificationCompat.EXTRA_CHRONOMETER_COUNT_DOWN))
    assertEquals(start + 100.seconds, Instant.fromEpochMilliseconds(later.`when`))
  }

  @Test
  fun `pause shows Paused without a chronometer and a Resume control`() {
    val notification = factory.build(status(TimerPhase.Rest, round = 2, paused = true))

    assertEquals("Paused", notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    assertEquals(
      "Round 2 of 8",
      notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString(),
    )
    assertFalse(NotificationCompat.getUsesChronometer(notification))
    assertEquals(
      context.getString(R.string.timer_notification_resume),
      notification.actions.first().title.toString(),
    )
  }

  @Test
  fun `countdown and finished keep their titles without a round subtext`() {
    val countdown = factory.build(status(TimerPhase.Countdown, round = 3))
    assertEquals(
      context.getString(R.string.timer_notification_countdown),
      countdown.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
    )
    assertNull(countdown.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))

    val finished = factory.build(status(TimerPhase.Finished, round = 3))
    assertEquals(
      context.getString(R.string.timer_notification_finished),
      finished.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
    )
    assertNull(finished.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
  }

  @Test
  fun `finished notification drops the chronometer and pause and skip controls`() {
    val notification = factory.build(status(TimerPhase.Finished, round = 3))

    assertEquals(
      context.getString(R.string.timer_notification_finished),
      notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
    )
    assertFalse(NotificationCompat.getUsesChronometer(notification))
    assertFalse(notification.extras.getBoolean(NotificationCompat.EXTRA_CHRONOMETER_COUNT_DOWN))
    assertEquals(
      listOf(context.getString(R.string.timer_notification_stop)),
      notification.actions.map { it.title.toString() },
    )
  }

  @Test
  fun `notification is public stopwatch and only alerts once`() {
    val notification = factory.build(status(TimerPhase.Work, round = 3))

    assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
    assertEquals(Notification.CATEGORY_STOPWATCH, notification.category)
    assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
  }

  @Test
  fun `channel has default importance without sound or vibration and removes the legacy channel`() {
    val manager = NotificationManagerCompat.from(context)
    val legacy =
      NotificationChannel(
        TimerNotificationFactory.LEGACY_CHANNEL_ID,
        context.getString(R.string.timer_notification_channel),
        NotificationManager.IMPORTANCE_LOW,
      )
    manager.createNotificationChannel(legacy)
    assertNotNull(manager.getNotificationChannel(TimerNotificationFactory.LEGACY_CHANNEL_ID))

    factory.createChannel()

    val channel = checkNotNull(manager.getNotificationChannel(TimerNotificationFactory.CHANNEL_ID))
    assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
    assertNull(channel.sound)
    assertFalse(channel.shouldVibrate())
    assertNull(manager.getNotificationChannel(TimerNotificationFactory.LEGACY_CHANNEL_ID))
  }

  @Test
  fun `idle notification has no timer controls beyond Stop`() {
    val notification = factory.build(null)

    assertEquals(
      context.getString(R.string.timer_notification_idle),
      notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
    )
    assertEquals(1, notification.actions.size)
  }

  private val noStore =
    object : TimerSnapshotStore {
      override fun load(): TimerSnapshot? = null

      override fun save(snapshot: TimerSnapshot) = Unit

      override fun clear() = Unit
    }

  private class MutableClock(private var instant: Instant) : Clock {
    override fun now(): Instant = instant

    fun advance(duration: Duration) {
      instant += duration
    }
  }

  private fun finiteStatus(
    base: Instant,
    phaseElapsed: Duration,
    phaseRemaining: Duration,
    totalElapsed: Duration,
    round: Int = 1,
  ) =
    TimerStatus(
      workoutId = "workout",
      blockIndex = 1,
      restOnly = false,
      state =
        TimerState(
          phase = TimerPhase.Work,
          phaseElapsed = phaseElapsed,
          phaseRemaining = phaseRemaining,
          totalElapsed = totalElapsed,
          round = round,
          totalRounds = 2,
          threeSecondWarning = false,
          finishReason = null,
        ),
      paused = false,
      chronometerBase = base,
    )

  private fun status(phase: TimerPhase, round: Int, paused: Boolean = false) =
    TimerStatus(
      workoutId = "workout",
      blockIndex = 1,
      restOnly = false,
      state =
        TimerState(
          phase = phase,
          phaseElapsed = Duration.ZERO,
          phaseRemaining = 45.seconds,
          totalElapsed = Duration.ZERO,
          round = round,
          totalRounds = 8,
          threeSecondWarning = false,
          finishReason = null,
        ),
      paused = paused,
      chronometerBase = Instant.parse("2026-12-12T10:00:00Z"),
    )
}
