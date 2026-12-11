package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings

/**
 * Visible read failure with a way out: the same empty-state shape as [EmptyState], a short
 * explanation and a full-width retry action (DESIGN.md, "empty state and error state"). Screens
 * pass their own title and body; the retry label lives here so every screen says the same thing.
 */
@Composable
fun ErrorState(
  title: String,
  body: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier.fillMaxSize().padding(AppTheme.spacing.xl).verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    ShapedIcon(
      icon = Icons.Filled.Warning,
      size = AppTheme.sizes.emptyStateIcon,
      containerColor = MaterialTheme.colorScheme.errorContainer,
      contentColor = MaterialTheme.colorScheme.onErrorContainer,
    )
    Text(title, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
    Text(
      body,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Button(
      onClick = onRetry,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction),
    ) {
      Icon(Icons.Filled.Refresh, contentDescription = null)
      Spacer(Modifier.width(AppTheme.spacing.s))
      Text(stringResource(R.string.error_state_retry), style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Preview(name = "Error state, light")
@Composable
private fun ErrorStateLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface { ErrorState(title = "Could not load", body = "Check your connection.", onRetry = {}) }
  }
}

@Preview(name = "Error state, dark")
@Composable
private fun ErrorStateDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface { ErrorState(title = "Could not load", body = "Check your connection.", onRetry = {}) }
  }
}
