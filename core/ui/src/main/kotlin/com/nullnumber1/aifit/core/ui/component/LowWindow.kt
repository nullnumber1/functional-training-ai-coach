package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * Material's compact height bucket ends just below 480 dp: landscape phones and split screen. In
 * such a window the actions of a screen scroll with its content instead of covering it.
 */
const val LOW_WINDOW_HEIGHT_DP = 480

/** True while the window is lower than [LOW_WINDOW_HEIGHT_DP]. */
@Composable
fun isLowWindow(): Boolean =
  LocalWindowInfo.current.containerSize.height < LOW_WINDOW_HEIGHT_DP * LocalDensity.current.density

/** The same for the part of the window above the keyboard, for a form that the user types in. */
@Composable
fun isLowWindowAboveKeyboard(): Boolean {
  val density = LocalDensity.current
  val windowHeight = LocalWindowInfo.current.containerSize.height
  val keyboard = WindowInsets.ime
  // The inset changes on every frame of the keyboard animation; only the answer recomposes.
  val low by
    remember(density, windowHeight, keyboard) {
      derivedStateOf {
        windowHeight - keyboard.getBottom(density) < LOW_WINDOW_HEIGHT_DP * density.density
      }
    }
  return low
}
