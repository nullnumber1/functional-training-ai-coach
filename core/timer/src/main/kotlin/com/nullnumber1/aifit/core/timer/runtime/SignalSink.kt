package com.nullnumber1.aifit.core.timer.runtime

import com.nullnumber1.aifit.core.timer.TimerSignal

/**
 * Delivers timer signals to the sound and vibration layer. [TimerRuntime] catches failures per
 * signal, so a throwing implementation neither silences the rest of a batch nor stops the tick
 * loop. A `CancellationException` is treated as such a failure too; only an [Error] propagates.
 */
fun interface SignalSink {
  fun onSignal(signal: TimerSignal)
}
