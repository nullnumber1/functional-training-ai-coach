package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/**
 * Marks a row of an [IslandGroup] and the horizontal inset its content must keep from the row's
 * edges. Layout guards read the marker instead of guessing the padding from pixel bounds.
 */
val IslandContentInset = SemanticsPropertyKey<Dp>("IslandContentInset")

/** Marks the `ShapedIcon` anchor of a settings row. One anchor per headline. */
val IslandRowAnchorKey = SemanticsPropertyKey<Unit>("IslandRowAnchor")

/** Marks the headline text of a settings row, so layout guards can compare its start position. */
val IslandRowHeadlineKey = SemanticsPropertyKey<Unit>("IslandRowHeadline")

/** Tags an anchor for the row-alignment guard; the icon stays decorative to screen readers. */
fun Modifier.islandRowAnchor(): Modifier = semantics { this[IslandRowAnchorKey] = Unit }

/** Tags a headline for the row-alignment guard without changing how it reads. */
fun Modifier.islandRowHeadline(): Modifier = semantics { this[IslandRowHeadlineKey] = Unit }
