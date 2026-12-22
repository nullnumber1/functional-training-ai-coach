package com.nullnumber1.aifit.core.model

/** Shared cap on every free-text field kept in SavedStateHandle (issue #14). */
const val FREE_TEXT_MAX_LENGTH = 2_000

/** Cap of the free-text note about a place's equipment and limits (F2). */
const val INVENTORY_NOTE_MAX_LENGTH = 300

/**
 * Cuts text at the shared cap before it reaches state, storage or an AI prompt. A trailing high
 * surrogate is dropped so a truncated emoji never leaves an unpaired code unit behind.
 */
fun String.limitFreeText(): String = limitTo(FREE_TEXT_MAX_LENGTH)

/** Cuts an inventory note at its own cap with the same surrogate rule as [limitFreeText]. */
fun String.limitInventoryNote(): String = limitTo(INVENTORY_NOTE_MAX_LENGTH)

private fun String.limitTo(maxLength: Int): String {
  val cut = take(maxLength)
  return if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut
}
