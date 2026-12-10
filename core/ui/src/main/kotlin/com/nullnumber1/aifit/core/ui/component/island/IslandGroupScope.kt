package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.runtime.Composable

/** Declares the rows of an [IslandGroup] in the order they are shown. */
interface IslandGroupScope {
  fun row(key: Any? = null, content: @Composable () -> Unit)
}
