package com.nullnumber1.aifit.core.data.workout

/**
 * Extracts the facts of one completed workout whose debrief is pending (F19). Declared with the
 * storage contracts so screens can offer the manual action without depending on the AI layer.
 */
interface PendingDebriefProcessor {
  /** Returns false when the workout stays pending. */
  suspend fun processOne(id: String): Boolean
}

/**
 * Application-level owner of the manual action. Screens read it from their context so the host that
 * assembles their ViewModels does not need to depend on the AI layer.
 */
interface PendingDebriefProcessorOwner {
  val pendingDebriefProcessor: PendingDebriefProcessor
}
