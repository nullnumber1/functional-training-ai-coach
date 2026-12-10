package com.nullnumber1.aifit.features.workout.run.service

import kotlin.test.assertEquals
import org.junit.Test

class CallPauseGateTest {
  // Synthetic mode values mirror AudioManager; the gate only compares Int values.
  private companion object {
    const val MODE_NORMAL = 0
    const val MODE_RINGTONE = 1
    const val MODE_IN_CALL = 2
    const val MODE_IN_COMMUNICATION = 3
    val CALL_MODES = setOf(MODE_RINGTONE, MODE_IN_CALL, MODE_IN_COMMUNICATION)

    fun gate() = CallPauseGate(CALL_MODES, MODE_NORMAL)
  }

  @Test
  fun `call while timer runs pauses and normal mode resumes`() {
    val gate = gate()

    assertEquals(CallAction.Pause, gate.onModeChanged(MODE_RINGTONE, paused = false))
    assertEquals(CallAction.Resume, gate.onModeChanged(MODE_NORMAL, paused = true))
  }

  @Test
  fun `call during manual pause is ignored`() {
    val gate = gate()

    assertEquals(CallAction.None, gate.onModeChanged(MODE_IN_CALL, paused = true))
    assertEquals(CallAction.None, gate.onModeChanged(MODE_NORMAL, paused = true))
  }

  @Test
  fun `manual resume during call cancels auto resume`() {
    val gate = gate()

    assertEquals(CallAction.Pause, gate.onModeChanged(MODE_IN_CALL, paused = false))
    gate.onStatus(false)
    assertEquals(CallAction.None, gate.onModeChanged(MODE_NORMAL, paused = false))
  }

  @Test
  fun `stopped timer during call cancels auto resume`() {
    val gate = gate()

    assertEquals(CallAction.Pause, gate.onModeChanged(MODE_IN_CALL, paused = false))
    gate.onStatus(null)
    assertEquals(CallAction.None, gate.onModeChanged(MODE_NORMAL, paused = false))
  }

  @Test
  fun `two consecutive call modes cause one pause and one resume`() {
    val gate = gate()

    assertEquals(CallAction.Pause, gate.onModeChanged(MODE_RINGTONE, paused = false))
    // The runtime is paused now, so the next call mode must not pause again.
    assertEquals(CallAction.None, gate.onModeChanged(MODE_IN_CALL, paused = true))
    assertEquals(CallAction.Resume, gate.onModeChanged(MODE_NORMAL, paused = true))
    assertEquals(CallAction.None, gate.onModeChanged(MODE_NORMAL, paused = true))
  }

  @Test
  fun `status emitted for the call pause keeps the pending resume`() {
    val gate = gate()

    assertEquals(CallAction.Pause, gate.onModeChanged(MODE_IN_CALL, paused = false))
    gate.onStatus(true)
    assertEquals(CallAction.Resume, gate.onModeChanged(MODE_NORMAL, paused = true))
  }
}
