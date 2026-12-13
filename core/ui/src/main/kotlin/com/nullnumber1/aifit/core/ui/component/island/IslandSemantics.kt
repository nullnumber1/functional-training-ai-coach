package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.unit.Dp

/**
 * Marks a row of an [IslandGroup] and the horizontal inset its content must keep from the row's
 * edges. Layout guards read the marker instead of guessing the padding from pixel bounds.
 */
val IslandContentInset = SemanticsPropertyKey<Dp>("IslandContentInset")
