package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Section title in `titleLarge` with an optional count badge, as in "Blocks 3". */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, count: Int? = null) {
  Row(
    modifier = modifier.padding(horizontal = AppTheme.spacing.xs).semantics { heading() },
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      modifier = Modifier.weight(1f, fill = false),
    )
    if (count != null) {
      CountBadge(count)
    }
  }
}

@Preview
@Composable
private fun SectionHeaderPreview() {
  AppTheme { Surface { SectionHeader("Blocks", count = 3) } }
}
