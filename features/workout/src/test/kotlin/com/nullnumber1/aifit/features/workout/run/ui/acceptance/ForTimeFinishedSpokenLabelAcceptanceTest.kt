package com.nullnumber1.aifit.features.workout.run.ui.acceptance

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.ui.component.TimerRing
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.phaseLabel
import com.nullnumber1.aifit.features.workout.run.vm.RunMapping
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance for #684: the finished For Time clock is spoken as elapsed time, not as remaining
 * time, in English and in Russian (F7). The clock comes from the production mapping and is spoken
 * by the production timer ring.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ForTimeFinishedSpokenLabelAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `english finished for time clock is spoken as elapsed`() {
    showFinishedClock()

    compose.onNodeWithContentDescription("elapsed", substring = true).assertExists()
    compose.onNodeWithContentDescription("remaining", substring = true).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian finished for time clock is spoken as elapsed`() {
    showFinishedClock()

    compose.onNodeWithContentDescription("прошло", substring = true).assertExists()
    compose.onNodeWithContentDescription("осталось", substring = true).assertDoesNotExist()
  }

  private fun showFinishedClock() {
    val clock =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(
            RunVmFixtures.FOR_TIME,
            TimerPhase.Finished,
            // 21 s of work after the 10 s initial countdown.
            elapsed = TimerEngine.COUNTDOWN + 21.seconds,
            remaining = Duration.ZERO,
            finishReason = FinishReason.Manual,
          ),
          BlockFormat.ForTime,
          TimerSpec(null, 600, null, null, null, null),
        ),
      )
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = clock.progress,
            remaining = clock.remaining,
            phaseLabel = phaseLabel(RunPhase.Finished),
            countUp = clock.countUp,
          )
        }
      }
    }
  }
}
