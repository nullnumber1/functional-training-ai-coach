package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * Button colors of a destructive confirmation, shared by every feature that asks the user to
 * confirm an irreversible action. The dismiss button is neutral while the confirm button stays
 * `error`: in the Classic palette `primary` and `error` are close hues, so a default dismiss button
 * is hard to tell apart from the destructive one.
 */
data class DestructiveDialogButtonColors(
  val dismiss: ButtonColors,
  val confirm: ButtonColors,
)

/** Resolves the two destructive-confirmation button colors from the current theme. */
@Composable
fun destructiveDialogButtonColors(): DestructiveDialogButtonColors =
  DestructiveDialogButtonColors(
    dismiss =
      ButtonDefaults.textButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      ),
    confirm = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
  )
