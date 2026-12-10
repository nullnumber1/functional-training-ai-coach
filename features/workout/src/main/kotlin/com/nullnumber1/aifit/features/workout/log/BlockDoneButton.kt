package com.nullnumber1.aifit.features.workout.log

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

/** Completion action at the bottom of a workout block. */
@Composable
fun BlockDoneButton(done: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val size = modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction)
  if (done) {
    // A finished block is a status, not a disabled action: the badge keeps its on-role contrast.
    StatusBadge(
      label = stringResource(R.string.log_block_done),
      tone = BadgeTone.Secondary,
      icon = Icons.Default.Check,
      fillWidth = true,
      modifier = size,
    )
  } else {
    Button(onClick = onClick, modifier = size) {
      Text(stringResource(R.string.log_mark_block_done))
    }
  }
}

@Preview
@Composable
private fun BlockDoneButtonPreview() {
  AppTheme { Surface { BlockDoneButton(done = false, onClick = {}) } }
}

@Preview
@Composable
private fun BlockDoneButtonDonePreview() {
  AppTheme { Surface { BlockDoneButton(done = true, onClick = {}) } }
}
