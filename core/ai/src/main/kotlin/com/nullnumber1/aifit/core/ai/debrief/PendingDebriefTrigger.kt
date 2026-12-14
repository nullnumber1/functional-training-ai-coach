package com.nullnumber1.aifit.core.ai.debrief

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Starts the app-start attempt and every later retry when connectivity comes back (F19). */
fun observePendingDebriefs(
  network: NetworkStatus,
  processor: ProcessPendingDebriefs,
  scope: CoroutineScope,
) {
  scope.launch {
    // Collapse repeated "connected" emissions (the broadcast is sticky) but keep a real offline
    // gap: true, false, true must still produce two attempts.
    network.online.distinctUntilChanged().filter { it }.collect { processor() }
  }
}
