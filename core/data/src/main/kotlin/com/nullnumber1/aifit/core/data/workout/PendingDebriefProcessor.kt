package com.nullnumber1.aifit.core.data.workout

/**
 * Extracts the facts of one completed workout whose debrief is pending (F19). Declared with the
 * storage contracts so screens can offer the manual action without depending on the AI layer.
 */
interface PendingDebriefProcessor {
  /** Returns false when the workout stays pending. */
  suspend fun processOne(id: String): Boolean
}
