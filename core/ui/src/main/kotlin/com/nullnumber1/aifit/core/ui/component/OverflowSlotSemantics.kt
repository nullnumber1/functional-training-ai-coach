package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.semantics.SemanticsPropertyKey

/**
 * Marks a ButtonGroup slot that the group can collapse: its overflow indicator, and each item that
 * moves into the overflow menu when space runs out. A collapsed slot stays composed with no layout
 * area, so its clickable node has no touch target; layout checks skip it only while it is empty.
 */
val ButtonGroupOverflowSlot = SemanticsPropertyKey<Unit>("ButtonGroupOverflowSlot")
