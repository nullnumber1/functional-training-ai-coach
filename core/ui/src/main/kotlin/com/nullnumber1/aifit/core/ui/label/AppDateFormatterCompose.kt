package com.nullnumber1.aifit.core.ui.label

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration

/**
 * Formatter for the locale in effect for the UI. The configuration locale follows the app's
 * language selection, while the process default does not.
 */
@Composable
fun rememberAppDateFormatter(): AppDateFormatter {
  val locale = LocalConfiguration.current.locales[0]
  return remember(locale) { AppDateFormatter(locale) }
}
