package com.nullnumber1.aifit.core.ui.modifier

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Navigation bar inset captured by the shared modal sheet wrapper before Material3 consumes it. A
 * sheet body must not read the inset itself: `ModalBottomSheet` pads its content with the bottom
 * safe-drawing inset and consumes it, so descendants see zero.
 */
internal val LocalSheetBottomInset: ProvidableCompositionLocal<Dp> =
  // Material3 consumes the bottom inset inside a sheet; this one scoped local passes it to the
  // shared body modifier without adding a parameter to every sheet.
  @Suppress("ComposeCompositionLocalUsage") compositionLocalOf { 0.dp }

/**
 * Bottom padding for the scrolling body of a modal sheet. Put it after `verticalScroll` on the
 * scrollable column, so the inset is part of the scrollable content: at the end of the scroll the
 * last element clears the gesture or three-button navigation bar instead of being cut by it.
 */
@Composable
fun Modifier.sheetBottomInset(): Modifier = padding(bottom = LocalSheetBottomInset.current)
