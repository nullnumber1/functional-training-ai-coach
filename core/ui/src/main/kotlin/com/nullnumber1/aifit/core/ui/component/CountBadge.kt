package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Tonal count badge next to a section title or a control label, as in "Blocks 3". */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = modifier,
  ) {
    Text(
      text = count.toString(),
      style = AppTheme.numerals.chip,
      modifier = Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xxs),
    )
  }
}

@Preview
@Composable
private fun CountBadgePreview() {
  AppTheme { Surface { CountBadge(3) } }
}
