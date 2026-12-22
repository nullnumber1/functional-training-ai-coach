package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.semantics.SemanticsPropertyKey

/**
 * Marks a block summary: a row or an island that stands for a block whose exercises are not listed
 * in place. It must open a view that lists them, so layout checks fail when the marked node has no
 * click action. Set it on the clickable node itself. A block that lists its exercises in place is
 * not a summary and does not carry the key.
 */
val BlockSummary = SemanticsPropertyKey<Boolean>("BlockSummary")
