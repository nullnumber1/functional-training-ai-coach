package com.nullnumber1.aifit.core.model

/** Shared cap on every free-text field kept in SavedStateHandle (issue #541). */
const val FREE_TEXT_MAX_LENGTH = 2_000

/**
 * Cuts text at the shared cap before it reaches state, storage or an AI prompt. A trailing high
 * surrogate is dropped so a truncated emoji never leaves an unpaired code unit behind.
 */
fun String.limitFreeText(): String {
  val cut = take(FREE_TEXT_MAX_LENGTH)
  return if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut
}
