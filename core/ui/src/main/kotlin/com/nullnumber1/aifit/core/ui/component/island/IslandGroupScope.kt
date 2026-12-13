package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.runtime.Composable

/** Declares the rows of an [IslandGroup] in the order they are shown. */
interface IslandGroupScope {
  fun row(key: Any? = null, content: @Composable () -> Unit)

  /**
   * A row for content that is not an [IslandRow]. The content gets the same standard inset the
   * island's list rows have, so neither text nor a field can touch the rounded row edge.
   */
  fun contentRow(key: Any? = null, content: @Composable () -> Unit)
}
