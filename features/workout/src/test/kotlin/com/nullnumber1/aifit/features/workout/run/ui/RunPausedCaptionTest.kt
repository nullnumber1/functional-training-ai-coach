package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A paused clock says so in place of its phase (#716). The ring speaks its caption together with
 * the time, so the spoken description covers both.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPausedCaptionTest {
  @get:Rule val compose = createComposeRule()

  private var state by mutableStateOf(clock(RunPhase.Work, paused = false))

  @Test
  fun `english caption follows the pause in every running phase`() =
    checkPhases(
      "Paused",
      mapOf(
        RunPhase.Countdown to "Get ready",
        RunPhase.Work to "Work",
        RunPhase.Rest to "Rest",
      ),
      "8 seconds remaining",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian caption follows the pause in every running phase`() =
    checkPhases(
      "Пауза",
      mapOf(
        RunPhase.Countdown to "Приготовиться",
        RunPhase.Work to "Работа",
        RunPhase.Rest to "Отдых",
      ),
      "осталось 8 секунд",
    )

  @Test
  fun `ready and finished keep their captions`() {
    render()
    mapOf(RunPhase.Ready to "Ready", RunPhase.Finished to "Done").forEach { (phase, caption) ->
      state = clock(phase, paused = true)
      assertSpoken("$caption, 8 seconds remaining")
    }
  }

  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi")
  fun `paused narrow window en`() = checkLayout()

  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `paused narrow window en at double font`() = checkLayout()

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi")
  fun `paused narrow window ru`() = checkLayout()

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `paused narrow window ru at double font`() = checkLayout()

  @Test @Config(qualifiers = "en-w411dp-h450dp-xxhdpi") fun `paused low window en`() = checkLayout()

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `paused low window en at double font`() = checkLayout()

  @Test @Config(qualifiers = "ru-w411dp-h450dp-xxhdpi") fun `paused low window ru`() = checkLayout()

  @Test
  @Config(qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `paused low window ru at double font`() = checkLayout()

  private fun checkPhases(paused: String, phases: Map<RunPhase, String>, time: String) {
    render()
    phases.forEach { (phase, caption) ->
      state = clock(phase, paused = true)
      assertSpoken("$paused, $time")
      state = clock(phase, paused = false)
      assertSpoken("$caption, $time")
    }
  }

  private fun checkLayout() {
    state = clock(RunPhase.Work, paused = true)
    render()
    compose.onNodeWithTag(RUN_TIMER_RING_TAG).assertExists()
    compose.assertScreenLayout()
  }

  private fun assertSpoken(description: String) {
    compose.waitForIdle()
    compose.onNodeWithTag(RUN_TIMER_RING_TAG).assertContentDescriptionEquals(description)
  }

  private fun render() {
    compose.setContent {
      AppTheme { WorkoutRunScreenContent(state, {}, {}, {}, {}, {}, {}) }
    }
    compose.waitForIdle()
  }

  private fun clock(phase: RunPhase, paused: Boolean): RunUiState {
    val amrap = sampleAmrapState()
    return amrap.copy(
      timer =
        amrap.timer?.copy(phase = phase, remaining = 8.seconds, round = null, paused = paused),
    )
  }
}
