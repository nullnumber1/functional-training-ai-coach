package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings

private data class IslandRowSpec(val key: Any?, val content: @Composable () -> Unit)

private class IslandGroupScopeImpl : IslandGroupScope {
  val rows = mutableListOf<IslandRowSpec>()

  override fun row(key: Any?, content: @Composable () -> Unit) {
    rows += IslandRowSpec(key, content)
  }

  override fun contentRow(key: Any?, content: @Composable () -> Unit) {
    rows +=
      IslandRowSpec(key) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
        ) {
          content()
        }
      }
  }
}

/**
 * Settings section: an optional title and rows in a segmented island with surfaceContainer rows.
 */
@Composable
fun IslandGroup(
  title: String?,
  modifier: Modifier = Modifier,
  content: IslandGroupScope.() -> Unit,
) {
  val scope = IslandGroupScopeImpl().apply(content)
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
  ) {
    if (title != null) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        // The title sits on the screen's TonalBackground, not on a container this composable
        // paints: take the on-role that background provides so Vibrant palettes stay readable.
        color = LocalContentColor.current,
        modifier =
          Modifier.padding(
            horizontal = AppTheme.spacing.l,
            vertical = AppTheme.spacing.xs,
          ),
      )
    }
    scope.rows.forEachIndexed { index, row ->
      key(row.key?.let { "user:$it" } ?: index) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .clip(segmentedShape(index, scope.rows.size))
              .background(MaterialTheme.colorScheme.surfaceContainer)
              .semantics {
                this[IslandContentInset] = AppTheme.spacing.l
                this[IslandSegmentKey] = islandSegmentOf(index, scope.rows.size)
              },
        ) {
          row.content()
        }
      }
    }
  }
}

@Preview(name = "Island group, one row, light")
@Composable
private fun IslandGroupSingleRowLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface { IslandGroup(title = "Session") { row { IslandRow(headline = "Duration") } } }
  }
}

@Preview(name = "Island group, one row, dark")
@Composable
private fun IslandGroupSingleRowDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface { IslandGroup(title = "Session") { row { IslandRow(headline = "Duration") } } }
  }
}

@Preview(name = "Island group, all row kinds, light")
@Composable
private fun IslandGroupFourRowsLightPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { Surface { FourKindsIsland() } }

@Preview(name = "Island group, all row kinds, dark")
@Composable
private fun IslandGroupFourRowsDarkPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { Surface { FourKindsIsland() } }

@Preview(name = "Island group, content row, light")
@Composable
private fun IslandGroupContentRowLightPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) { Surface { ContentRowsIsland() } }

@Preview(name = "Island group, content row, dark")
@Composable
private fun IslandGroupContentRowDarkPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) { Surface { ContentRowsIsland() } }

/** A status line in a padded content row below a regular list row. */
@Composable
internal fun ContentRowsIsland() {
  IslandGroup(title = stringResource(R.string.island_preview_session)) {
    row("duration") {
      IslandRow(headline = stringResource(R.string.island_preview_duration))
    }
    contentRow("status") {
      Text(
        text = stringResource(R.string.island_preview_duration_support),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun FourKindsIsland() {
  IslandGroup(title = stringResource(R.string.island_preview_session)) {
    row("duration") {
      IslandRow(
        headline = stringResource(R.string.island_preview_duration),
        supporting = stringResource(R.string.island_preview_duration_support),
        leading = Icons.Default.Settings,
      )
    }
    row("reminder") {
      SwitchRow(
        headline = stringResource(R.string.island_preview_reminder),
        supporting = stringResource(R.string.island_preview_reminder_support),
        checked = true,
        onCheckedChange = {},
      )
    }
    row("format") {
      val sets = stringResource(R.string.island_preview_sets)
      ChoiceRow(
        headline = stringResource(R.string.island_preview_format),
        options = listOf(sets, stringResource(R.string.island_preview_amrap)),
        selected = sets,
        optionLabel = { it },
        onSelect = {},
      )
    }
    row("note") {
      IslandRow(
        headline = stringResource(R.string.island_preview_note),
        trailing = { Text(stringResource(R.string.island_preview_add)) },
        onClick = {},
      )
    }
  }
}
