package com.nullnumber1.aifit.features.workout.run.service

import android.app.Notification
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerState
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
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
  fun `a resumed uncapped run counts up from its elapsed work time`() {
    val elapsed = 1_200.seconds
    val before = System.currentTimeMillis()

    val notification = factory.build(uncappedStatus(elapsed))

    val after = System.currentTimeMillis()
    assertFalse(notification.extras.getBoolean(NotificationCompat.EXTRA_CHRONOMETER_COUNT_DOWN))
    assertTrue(
      notification.`when` in
        before - elapsed.inWholeMilliseconds..after - elapsed.inWholeMilliseconds,
    )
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

  private fun uncappedStatus(elapsed: Duration) =
    TimerStatus(
      workoutId = "workout",
      blockIndex = 1,
      restOnly = false,
      state =
        TimerState(
          phase = TimerPhase.Work,
          phaseElapsed = elapsed,
          phaseRemaining = Duration.INFINITE,
          totalElapsed = elapsed,
          round = 1,
          totalRounds = 1,
          threeSecondWarning = false,
          finishReason = null,
        ),
      paused = false,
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
    )
}
