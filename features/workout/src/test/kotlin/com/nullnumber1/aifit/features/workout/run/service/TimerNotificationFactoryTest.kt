package com.nullnumber1.aifit.features.workout.run.service

import android.app.Notification
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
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
      assertEquals(start + 1.minutes, Instant.fromEpochMilliseconds(notification.`when`))
      // A later build of the same status must not move the base: it is not read from now.
      clock.advance(10.minutes)
      assertEquals(notification.`when`, factory.build(status).`when`)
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
