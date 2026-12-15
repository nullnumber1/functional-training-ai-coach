package com.nullnumber1.aifit.features.history.list

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.BlockKindIcon
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandSegment
import com.nullnumber1.aifit.core.ui.component.island.segmentedShape
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.rememberAppDateFormatter
import com.nullnumber1.aifit.core.ui.label.runTimePart
import com.nullnumber1.aifit.core.ui.motion.historyTitleKey
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.text
import java.time.LocalDate

private const val EFFORT_MAX = 10

/** Test seams for the lazy history list: one tag per rendered row and per month header. */
internal const val HISTORY_ROW_TAG = "history_row"
internal const val HISTORY_MONTH_HEADER_TAG = "history_month_header"

/**
 * Standalone workout history (F13) for previews and tests. The app renders this view inside
 * [HistorySwitcherScreen], where selecting Progress keeps the top bar and the switch in place.
 */
@Composable
fun HistoryListScreen(
  state: HistoryListUiState,
  onOpen: (String) -> Unit,
  onOpenProgress: () -> Unit,
  modifier: Modifier = Modifier,
) {
  HistorySwitcherScreen(
    view = HistoryView.Workouts,
    onSelectView = { view -> if (view == HistoryView.Progress) onOpenProgress() },
    listState = state,
    progressState = ProgressUiState.Loading,
    onOpen = onOpen,
    onSelectExercise = {},
    onRetryLoad = {},
    modifier = modifier,
  )
}

/** The state-driven content of the Workouts view, shared with [HistorySwitcherScreen]. */
@Composable
internal fun HistoryListContent(
  state: HistoryListUiState,
  onOpen: (String) -> Unit,
  listState: LazyListState,
  scrollConnection: NestedScrollConnection,
  modifier: Modifier = Modifier,
) {
  when (state) {
    HistoryListUiState.Loading ->
      Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
    HistoryListUiState.Empty ->
      EmptyState(
        title = stringResource(R.string.history_empty_title),
        body = stringResource(R.string.history_empty_body),
        modifier = modifier.fillMaxSize(),
      )
    HistoryListUiState.Error ->
      EmptyState(
        title = stringResource(R.string.history_list_error_title),
        body = stringResource(R.string.history_list_error_body),
        modifier = modifier.fillMaxSize(),
      )
    is HistoryListUiState.Content ->
      HistoryRows(state, onOpen, listState, scrollConnection, modifier.fillMaxSize())
  }
}

@Composable
private fun HistoryRows(
  state: HistoryListUiState.Content,
  onOpen: (String) -> Unit,
  listState: LazyListState,
  scrollConnection: NestedScrollConnection,
  modifier: Modifier = Modifier,
) {
  val months = groupByMonth(state.rows)
  val formatter = rememberAppDateFormatter()
  // Created here, not inside a lazy item: scrolling a row away and back must not replay its
  // entrance. Only the first three months animate; the rest are composed without a reveal.
  val firstReveal = Modifier.entrance(0)
  val secondReveal = Modifier.entrance(1)
  val thirdReveal = Modifier.entrance(2)
  val reveals = listOf(firstReveal, secondReveal, thirdReveal)
  LazyColumn(
    state = listState,
    modifier = modifier.nestedScroll(scrollConnection),
    contentPadding = PaddingValues(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
  ) {
    months.forEachIndexed { monthIndex, (month, rows) ->
      val reveal = reveals.getOrNull(monthIndex) ?: Modifier
      item(key = "month:$month") {
        // The between-sections gap sits on the header wrapper, so the header's own bounds stay
        // at the text position. The first month keeps the list's contentPadding instead.
        Box(if (monthIndex == 0) Modifier else Modifier.padding(top = AppTheme.spacing.xl)) {
          SectionHeader(
            title = formatter.monthYear(month),
            count = rows.size,
            modifier = reveal.testTag(HISTORY_MONTH_HEADER_TAG),
          )
        }
      }
      // IslandGroup's shape and gaps become per-row modifiers in a lazy list (#442).
      rows.forEachIndexed { rowIndex, entry ->
        item(key = entry.id) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .padding(top = if (rowIndex == 0) AppTheme.spacing.s else AppTheme.spacing.xxs)
                .then(reveal)
                .clip(segmentedShape(rowIndex, rows.size))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .islandSegment(rowIndex, rows.size)
                .testTag(HISTORY_ROW_TAG),
          ) {
            HistoryRow(entry, onOpen, formatter)
          }
        }
      }
    }
  }
}

@Composable
private fun HistoryRow(
  entry: HistoryRowUi,
  onOpen: (String) -> Unit,
  formatter: AppDateFormatter,
) {
  // A run session stores a language-neutral title; the row shows the localized name.
  val headline =
    if (entry.runLog != null) stringResource(R.string.history_run_session) else entry.title
  val trailing = remember { BadgeProbe() }
  val fullWidth = remember { BadgeProbe() }
  SubcomposeLayout { constraints ->
    trailing.clear()
    fullWidth.clear()
    // One probe keeps the badge trailing; the other drops it so the name and the place get the
    // full row width. A trailing badge is crowded when it splits a word or when it costs either
    // text an extra line, even when every line still ends between words.
    subcompose("trailing") {
        MeasuredHistoryRow(
          entry,
          headline,
          formatter,
          trailingBadge = true,
          probe = trailing,
        )
      }
      .first()
      .measure(constraints)
    subcompose("full") {
        MeasuredHistoryRow(
          entry,
          headline,
          formatter,
          trailingBadge = false,
          probe = fullWidth,
        )
      }
      .first()
      .measure(constraints)
    val badgeCrowdsText =
      trailing.nameBreaksWord ||
        trailing.placeBreaksWord ||
        trailing.nameLines > fullWidth.nameLines ||
        trailing.placeLines > fullWidth.placeLines
    val row =
      subcompose("row") { PlacedHistoryRow(entry, headline, badgeCrowdsText, formatter, onOpen) }
        .first()
        .measure(constraints)
    layout(row.width, row.height) { row.placeRelative(0, 0) }
  }
}

/** Text layout facts collected from one never-placed probe of the row. */
private class BadgeProbe {
  var nameLines: Int = 0
  var nameBreaksWord: Boolean = false
  var placeLines: Int = 0
  var placeBreaksWord: Boolean = false

  fun clear() {
    nameLines = 0
    nameBreaksWord = false
    placeLines = 0
    placeBreaksWord = false
  }
}

/** A line ending inside a word means the text needs the width the badge currently takes. */
private fun TextLayoutResult.breaksWord(text: String): Boolean =
  (0 until lineCount).any { line ->
    val end = getLineEnd(line, visibleEnd = true)
    end != text.length && !text[end].isWhitespace()
  }

/**
 * Measurement-only copy of the row: same column widths and text styles, but the name reports its
 * layout instead of carrying the shared-element modifier. Chips are left out because they do not
 * affect those widths. The copy is measured and never placed; its semantics are cleared so no value
 * appears twice.
 */
@Composable
private fun MeasuredHistoryRow(
  entry: HistoryRowUi,
  headline: String,
  formatter: AppDateFormatter,
  trailingBadge: Boolean,
  probe: BadgeProbe,
) {
  ListItem(
    supportingContent = {
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(
          text = rowSupporting(entry, formatter),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.clearAndSetSemantics {},
        )
        val place = entry.place
        if (place != null) {
          val placeText = place.text()
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          ) {
            Box(Modifier.size(AppTheme.spacing.xl))
            Text(
              text = placeText,
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.clearAndSetSemantics {},
              onTextLayout = {
                probe.placeLines = it.lineCount
                probe.placeBreaksWord = it.breaksWord(placeText)
              },
            )
          }
        }
        entry.debriefText?.let { DebriefText(it, Modifier.clearAndSetSemantics {}) }
      }
    },
    // Widths of the anchor and badge match the placed row; only the probe text is not exposed.
    leadingContent = { Box(Modifier.size(AppTheme.sizes.shapedIcon)) },
    trailingContent =
      if (trailingBadge) {
        { MeasuredBadge(entry.status, entry.debriefPending) }
      } else {
        null
      },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget).clearAndSetSemantics {},
  ) {
    Text(
      text = headline,
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.clearAndSetSemantics {},
      onTextLayout = {
        probe.nameLines = it.lineCount
        probe.nameBreaksWord = it.breaksWord(headline)
      },
    )
  }
}

/** Badge geometry only: the icon is a box of the same size, and the label is not exposed. */
@Composable
private fun MeasuredBadge(status: WorkoutStatus, debriefPending: Boolean) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
    shape = MaterialTheme.shapes.extraLarge,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(Modifier.size(AppTheme.spacing.l))
      Text(
        text = stringResource(badgeLabelRes(status, debriefPending)),
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        modifier = Modifier.clearAndSetSemantics {},
      )
    }
  }
}

@Composable
private fun PlacedHistoryRow(
  entry: HistoryRowUi,
  headline: String,
  badgeBelow: Boolean,
  formatter: AppDateFormatter,
  onOpen: (String) -> Unit,
) {
  IslandRow(
    headline = headline,
    headlineStyle = MaterialTheme.typography.titleMedium,
    headlineModifier = Modifier.sharedTitle(historyTitleKey(entry.id)),
    supporting = rowSupporting(entry, formatter),
    leadingContent = { RowAnchor(mainKind(entry.blockKinds)) },
    supportingContent =
      if (badgeBelow) {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            RowChips(entry.durationMinutes, entry.effort, entry.place, entry.runLog)
            entry.debriefText?.let { DebriefText(it) }
            WorkoutStatusBadge(entry.status, entry.debriefPending)
          }
        }
      } else {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            RowChips(entry.durationMinutes, entry.effort, entry.place, entry.runLog)
            entry.debriefText?.let { DebriefText(it) }
          }
        }
      },
    trailing =
      if (badgeBelow) null
      else {
        { WorkoutStatusBadge(entry.status, entry.debriefPending) }
      },
    onClick = { onOpen(entry.id) },
  )
}

@Composable
private fun RowAnchor(kind: BlockKind?) {
  if (kind != null) {
    BlockKindIcon(kind)
  } else {
    ShapedIcon(
      icon = Icons.Filled.DateRange,
      containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      contentColor = MaterialTheme.colorScheme.onSurface,
    )
  }
}

/** The date is the only plain supporting line; measures are separate chips below it. */
private fun rowSupporting(row: HistoryRowUi, formatter: AppDateFormatter): String =
  formatter.short(row.date)

/** Place reads first, then duration and effort; a missing value simply leaves no chip. */
@Composable
private fun RowChips(
  durationMinutes: Int?,
  effort: Int?,
  place: PlaceLabel?,
  runLog: SetLog? = null,
) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    if (place != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        Icon(
          Icons.Default.Place,
          contentDescription = stringResource(R.string.history_place),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = place.text(),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
    if (durationMinutes != null) {
      DoseChip(
        DosePart(durationMinutes.toString(), stringResource(CoreR.string.dose_unit_minutes)),
      )
    }
    if (runLog != null) {
      val distanceM = runLog.distanceM
      val timeSec = runLog.timeSec
      if (distanceM != null && distanceM > 0) {
        DoseChip(
          DosePart(
            formatNumber(distanceM / METERS_PER_KM, LocalConfiguration.current.locales[0]),
            stringResource(R.string.history_run_km),
          ),
        )
      }
      if (timeSec != null && timeSec > 0) {
        DoseChip(runTimePart(timeSec))
      }
    }
    if (effort != null) {
      EffortChip(effort)
    }
  }
}

private const val METERS_PER_KM = 1_000.0

@Composable
private fun EffortChip(effort: Int) {
  val description = stringResource(R.string.history_effort_description, effort, EFFORT_MAX)
  // The row announces only the full scale. Clearing drops the chip's own description from the
  // merge, while its text stays in the unmerged tree where the bounds tests look for clipping.
  Box(Modifier.clearAndSetSemantics { contentDescription = description }) {
    DoseChip(
      part =
        DosePart(
          value = effort.toString(),
          unit = stringResource(R.string.history_effort_label),
          unitFirst = true,
        ),
      containerColor = MaterialTheme.colorScheme.tertiaryContainer,
      contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    )
  }
}

@Composable
private fun DebriefText(text: String, modifier: Modifier = Modifier) {
  var overflowing by remember { mutableStateOf(false) }
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurface,
    maxLines = 2,
    onTextLayout = { overflowing = it.hasVisualOverflow },
    modifier = modifier.fadeOverflow(overflowing, FadeOverflowOrientation.Bottom),
  )
}

@Composable
private fun WorkoutStatusBadge(status: WorkoutStatus, debriefPending: Boolean) {
  // Completed is the normal outcome, so it stays neutral; colour marks only what needs attention
  // (owner decision on #195).
  val (tone, icon) =
    when (status) {
      WorkoutStatus.Completed -> BadgeTone.Neutral to Icons.Filled.Check
      WorkoutStatus.InProgress -> BadgeTone.Tertiary to Icons.Filled.PlayArrow
      WorkoutStatus.Generated -> BadgeTone.Secondary to Icons.Filled.DateRange
      WorkoutStatus.Cancelled -> BadgeTone.Error to Icons.Filled.Close
    }
  StatusBadge(
    label = stringResource(badgeLabelRes(status, debriefPending)),
    tone = if (debriefPending) BadgeTone.Tertiary else tone,
    icon = if (debriefPending) null else icon,
  )
}

@StringRes
private fun badgeLabelRes(status: WorkoutStatus, debriefPending: Boolean): Int =
  if (debriefPending) R.string.history_debrief_pending else status.labelRes()

@StringRes
private fun WorkoutStatus.labelRes(): Int =
  when (this) {
    WorkoutStatus.Generated -> R.string.history_status_generated
    WorkoutStatus.InProgress -> R.string.history_status_in_progress
    WorkoutStatus.Cancelled -> R.string.history_status_cancelled
    WorkoutStatus.Completed -> R.string.history_status_completed
  }

/** Synthetic rows for the standalone screen, previews and screenshots. Newest first. */
internal val sampleHistoryRows =
  listOf(
    HistoryRowUi(
      "dec-28",
      LocalDate.of(2026, 12, 28),
      "Morning strength",
      58,
      listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      7,
      WorkoutStatus.Completed,
      PlaceLabel.DefaultPlace,
    ),
    HistoryRowUi(
      "dec-22",
      LocalDate.of(2026, 12, 22),
      "Metcon intervals",
      35,
      listOf(BlockKind.Warmup, BlockKind.Metcon),
      null,
      WorkoutStatus.Cancelled,
      PlaceLabel.Named("Outdoors"),
    ),
    HistoryRowUi(
      "dec-18",
      LocalDate.of(2026, 12, 18),
      "Push day",
      44,
      listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Mobility),
      null,
      WorkoutStatus.InProgress,
      PlaceLabel.DefaultPlace,
    ),
    HistoryRowUi(
      "nov-30",
      LocalDate.of(2026, 11, 30),
      "Full body flow",
      50,
      listOf(BlockKind.Warmup, BlockKind.Mobility),
      8,
      WorkoutStatus.Completed,
      PlaceLabel.Named("Home"),
    ),
    HistoryRowUi(
      "nov-25",
      LocalDate.of(2026, 11, 25),
      "Scheduled session",
      null,
      listOf(BlockKind.Strength),
      null,
      WorkoutStatus.Generated,
    ),
  )

@Preview(name = "History list, two months, light")
@Composable
private fun HistoryListContentLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface { HistoryListScreen(HistoryListUiState.Content(sampleHistoryRows), {}, {}) }
  }
}

@Preview(name = "History list, two months, dark")
@Composable
private fun HistoryListContentDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface { HistoryListScreen(HistoryListUiState.Content(sampleHistoryRows), {}, {}) }
  }
}

@Preview(name = "History list, empty")
@Composable
private fun HistoryListEmptyPreview() {
  AppTheme { Surface { HistoryListScreen(HistoryListUiState.Empty, {}, {}) } }
}

@Preview(name = "History list, loading")
@Composable
private fun HistoryListLoadingPreview() {
  AppTheme { Surface { HistoryListScreen(HistoryListUiState.Loading, {}, {}) } }
}

@Preview(name = "History list, error")
@Composable
private fun HistoryListErrorPreview() {
  AppTheme { Surface { HistoryListScreen(HistoryListUiState.Error, {}, {}) } }
}
