package com.nullnumber1.aifit.core.ai.debrief

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Emits the device's connectivity at app start and on every later change (F19). An emission of
 * `true` is a chance to retry pending debriefs; a failure of one extraction leaves it pending.
 */
interface NetworkStatus {
  val online: Flow<Boolean>
}

/** For processes without a platform connectivity source; one attempt at start is enough there. */
object AlwaysOnline : NetworkStatus {
  override val online: Flow<Boolean> = flowOf(true)
}
