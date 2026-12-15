package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.SourcesUiState

/** Attribution register (F14): a secondary choice, so it opens as a bottom sheet. */
@Composable
fun SourcesSheet(
  state: SourcesUiState,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
) {
  val uriHandler = LocalUriHandler.current
  AppModalBottomSheet(onDismissRequest = onDismiss) {
    SourcesSheetContent(state, onOpen = { uriHandler.openUri(it) }, onRetry = onRetry)
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun SourcesSheetContent(
  state: SourcesUiState,
  onOpen: (String) -> Unit,
  onRetry: () -> Unit,
) {
  SheetBody(stringResource(R.string.settings_sources_title)) {
    when (state) {
      SourcesUiState.Loading -> LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
      SourcesUiState.Empty ->
        Text(
          stringResource(R.string.settings_sources_empty),
          style = MaterialTheme.typography.bodyLarge,
        )
      SourcesUiState.Error ->
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        ) {
          Text(
            stringResource(R.string.settings_sources_error),
            style = MaterialTheme.typography.bodyLarge,
          )
          Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_sources_retry))
          }
        }
      is SourcesUiState.Ready ->
        IslandGroup(title = null) {
          state.sources.forEach { source ->
            row(source.title) {
              IslandRow(
                headline = source.title,
                supporting = source.license,
                supportingContent = {
                  if (source.url.isNotEmpty()) {
                    Text(source.url, style = MaterialTheme.typography.bodySmall)
                  }
                },
                modifier = Modifier.fillMaxWidth(),
                onClick =
                  if (source.url.isNotEmpty()) {
                    { onOpen(source.url) }
                  } else null,
              )
            }
          }
        }
    }
  }
}

@Preview(name = "Sources sheet")
@Composable
private fun SourcesSheetPreview() {
  AppTheme {
    SourcesSheet(
      state =
        SourcesUiState.Ready(
          listOf(
            Source(
              title = "Functional multifitness rules",
              url = "https://example.invalid/fm",
              license = "official-document",
            ),
          ),
        ),
      onRetry = {},
      onDismiss = {},
    )
  }
}
