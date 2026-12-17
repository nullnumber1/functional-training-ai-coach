package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.modifier.LocalSheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Modal sheet used by every secondary choice. Material3 pads its content with the bottom
 * safe-drawing inset and consumes that inset, so a scrollable body cannot reach it to keep its last
 * item above the navigation bar. This wrapper captures the inset outside the sheet, leaves the
 * bottom side out of [contentWindowInsets] and exposes the value to bodies that apply
 * `sheetBottomInset()` inside their scroll.
 *
 * Top and horizontal insets stay with Material3, as do the sheet gestures, shape and scrim.
 */
@Composable
fun AppModalBottomSheet(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  sheetState: SheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
  content: @Composable ColumnScope.() -> Unit,
) {
  val bottomInset =
    with(LocalDensity.current) {
      WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).getBottom(this).toDp()
    }
  CompositionLocalProvider(LocalSheetBottomInset provides bottomInset) {
    ModalBottomSheet(
      onDismissRequest = onDismissRequest,
      modifier = modifier,
      sheetState = sheetState,
      contentWindowInsets = {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
      },
      content = content,
    )
  }
}

@Preview(name = "Shared modal sheet")
@Composable
private fun AppModalBottomSheetPreview() {
  AppTheme {
    AppModalBottomSheet(onDismissRequest = {}) {
      Text("Sheet title", style = MaterialTheme.typography.titleLarge)
      Text("Sheet body", style = MaterialTheme.typography.bodyMedium)
    }
  }
}
