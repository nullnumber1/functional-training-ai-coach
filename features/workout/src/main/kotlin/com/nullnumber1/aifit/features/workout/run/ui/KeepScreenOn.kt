package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Keeps the display awake while the run screen is mounted (F7). The flag is restored to its
 * previous value when the screen leaves the composition, so other screens are unaffected.
 */
@Composable
fun KeepScreenOn() {
  val view = LocalView.current
  DisposableEffect(view) {
    val previous = view.keepScreenOn
    view.keepScreenOn = true
    onDispose { view.keepScreenOn = previous }
  }
}

@Preview
@Composable
private fun KeepScreenOnPreview() {
  AppTheme { Surface { KeepScreenOn() } }
}
