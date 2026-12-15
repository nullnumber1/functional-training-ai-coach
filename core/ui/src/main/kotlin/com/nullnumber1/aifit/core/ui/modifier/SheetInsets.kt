package com.nullnumber1.aifit.core.ui.modifier

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Bottom padding for the scrolling body of a modal sheet. Put it after `verticalScroll` on the
 * scrollable column, so the inset is part of the scrollable content: at the end of the scroll the
 * last element clears the gesture or three-button navigation bar instead of being cut by it.
 *
 * Only the bottom side is taken. The sheet window already handles the status bar and the keyboard,
 * and a sheet without an input field must not lose space on the other three sides.
 */
@Composable
fun Modifier.sheetBottomInset(): Modifier =
  windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
