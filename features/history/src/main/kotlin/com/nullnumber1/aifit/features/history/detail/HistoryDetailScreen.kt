package com.nullnumber1.aifit.features.history.detail

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.DoseField
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.BlockKindIcon
import com.nullnumber1.aifit.core.ui.component.BlockSummary
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.HeroCard
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatTileRow
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.destructiveDialogButtonColors
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.component.shouldTopAlignLeadingIcon
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.doseText
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.hasMetconResultScore
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.label.metconResultParts
import com.nullnumber1.aifit.core.ui.label.rememberAppDateFormatter
import com.nullnumber1.aifit.core.ui.label.runFactParts
import com.nullnumber1.aifit.core.ui.label.setFactParts
import com.nullnumber1.aifit.core.ui.label.timerParts
import com.nullnumber1.aifit.core.ui.label.workoutTitle
import com.nullnumber1.aifit.core.ui.motion.TwoRowsTopBarSettle
import com.nullnumber1.aifit.core.ui.motion.historyTitleKey
import com.nullnumber1.aifit.core.ui.motion.rememberTwoRowsTopBar
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.motion.twoRowsTitleEndInset
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.WordBreakAwareLayout
import com.nullnumber1.aifit.features.history.text
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

private const val EFFORT_MAX = 10
private const val ENERGY_MAX = 5
private const val SAMPLE_DETAIL_TITLE = "Morning strength"
private const val SAMPLE_RUN_TITLE = "Run"
private const val SAMPLE_RUN_DISTANCE_M = 1_000
private const val SAMPLE_RUN_TIME_SEC = 330

/** The collapsed title is compact: one line at normal fonts, two at large accessibility fonts. */
private const val COLLAPSED_TITLE_MAX_LINES = 1
private const val COLLAPSED_TITLE_MAX_LINES_LARGE = 2
private const val COLLAPSED_TITLE_LARGE_FONT = 1.5f

/** One line is enough below the large-font threshold; large fonts get a second line. */
private fun collapsedTitleMaxLines(fontScale: Float): Int =
  if (fontScale < COLLAPSED_TITLE_LARGE_FONT) COLLAPSED_TITLE_MAX_LINES
  else COLLAPSED_TITLE_MAX_LINES_LARGE

/**
 * A clipped single line fades at its end; dropped lines fade at the bottom. [softWrap] tells the
 * cases apart: a wrapping title can drop the rest while still reporting one visible line, so a line
 * count alone cannot locate the cut.
 */
internal fun collapsedFadeOrientation(
  hasVisualOverflow: Boolean,
  softWrap: Boolean,
): FadeOverflowOrientation? =
  if (!hasVisualOverflow) null
  else if (softWrap) FadeOverflowOrientation.Bottom else FadeOverflowOrientation.End

internal const val HISTORY_SUMMARY_CARD_TAG = "history_summary_card"
internal const val DETAIL_BACK_ICON_TAG = "detail_back_icon"
internal const val DETAIL_TOP_BAR_TAG = "detail_top_bar"
internal const val DETAIL_SCROLL_TAG = "detail_scroll"
internal const val DETAIL_BLOCK_HEADER_ICON_TAG = "detail_block_header_icon"
internal const val DETAIL_BLOCK_HEADER_TEXT_TAG = "detail_block_header_text"
internal const val DETAIL_BLOCK_HEADER_KIND_TAG = "detail_block_header_kind"
internal const val DETAIL_TITLE_EXPANDED = "detail_title_expanded"
internal const val DETAIL_TITLE_COLLAPSED = "detail_title_collapsed"
internal const val HISTORY_EXERCISE_TAG = "history_detail_exercise"

/** Prefix of an edit-log exercise name tag; see [editNameTag]. */
internal const val HISTORY_EDIT_NAME_TAG = "history_detail_edit_name"

/** Prefix of an edit-log block tag; see [editBlockTag]. */
internal const val HISTORY_EDIT_BLOCK_TAG = "history_detail_edit_block"

/** Prefix of the text tag inside an edit-log change column title; see [editTitleTag]. */
internal const val HISTORY_EDIT_TITLE_TAG = "history_detail_edit_title"

/** Prefix of a before/after value chip tag in an edit-log change column; see [editValueTag]. */
internal const val HISTORY_EDIT_VALUE_TAG = "history_detail_edit_value"

/** Side of a change an edit-log part belongs to: the version before or after the edit. */
internal enum class EditNameSide(val tag: String) {
  From("from"),
  To("to"),
}

/**
 * Test tag of one tappable name in the edit log, built from positions, never from the name, so two
 * edits of the same exercise stay distinct (#443). A removed item is the [EditNameSide.From] side,
 * every other single-name change is [EditNameSide.To].
 */
internal fun editNameTag(edit: Int, change: Int, side: EditNameSide): String =
  "$HISTORY_EDIT_NAME_TAG:$edit:$change:${side.tag}"

/** Test tag of an added or removed block in the edit log, which opens its exercises (#627). */
internal fun editBlockTag(edit: Int, change: Int): String = "$HISTORY_EDIT_BLOCK_TAG:$edit:$change"

/**
 * Test tag of the text itself inside a change column title button, so a layout test can read the
 * text bounds apart from the taller touch target (#534). [nameTag] is the button's tag.
 */
internal fun editTitleTag(nameTag: String): String = "$HISTORY_EDIT_TITLE_TAG:$nameTag"

/** Test tag of one before/after value chip of a change column; [nameTag] is the title's tag. */
internal fun editValueTag(nameTag: String, side: EditNameSide): String =
  "$HISTORY_EDIT_VALUE_TAG:$nameTag:${side.tag}"

// Check-in and feedback rows share one leading anchor, so their headlines start at one x.
internal const val DETAIL_CHECKIN_TIME_ANCHOR_TAG = "detail_checkin_time_anchor"
internal const val DETAIL_CHECKIN_ENERGY_ANCHOR_TAG = "detail_checkin_energy_anchor"
internal const val DETAIL_CHECKIN_SORE_ANCHOR_TAG = "detail_checkin_sore_anchor"
internal const val DETAIL_CHECKIN_NOTE_ANCHOR_TAG = "detail_checkin_note_anchor"
internal const val DETAIL_FEEDBACK_EFFORT_ANCHOR_TAG = "detail_feedback_effort_anchor"
internal const val DETAIL_FEEDBACK_HOW_ANCHOR_TAG = "detail_feedback_how_anchor"
internal const val DETAIL_CHECKIN_TIME_HEADLINE_TAG = "detail_checkin_time_headline"
internal const val DETAIL_CHECKIN_ENERGY_HEADLINE_TAG = "detail_checkin_energy_headline"
internal const val DETAIL_CHECKIN_SORE_HEADLINE_TAG = "detail_checkin_sore_headline"
internal const val DETAIL_CHECKIN_NOTE_HEADLINE_TAG = "detail_checkin_note_headline"
internal const val DETAIL_FEEDBACK_EFFORT_HEADLINE_TAG = "detail_feedback_effort_headline"
internal const val DETAIL_FEEDBACK_HOW_HEADLINE_TAG = "detail_feedback_how_headline"

/** Stateless card of one stored workout (F13); dose captions come from core:ui (#73, #195). */
@Composable
fun HistoryDetailScreen(
  state: HistoryDetailUiState,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  onDeleteClick: () -> Unit = {},
  onDismissDelete: () -> Unit = {},
  onConfirmDelete: () -> Unit = {},
  onProcessNow: () -> Unit = {},
  onItemClick: (TechniqueSheetTarget) -> Unit = {},
  onBlockClick: (BlockSheetTarget) -> Unit = {},
) {
  val scrollState = rememberScrollState()
  val (scrollBehavior, topBarSettle) =
    rememberTwoRowsTopBar(showsContent = state is HistoryDetailUiState.Content, scrollState)
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  TonalBackground(modifier.fillMaxSize(), onGeometry = { backgroundGeometry = it }) {
    when (state) {
      HistoryDetailUiState.Loading ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
      HistoryDetailUiState.NotFound ->
        BackActionBody(onBack) {
          EmptyState(
            title = stringResource(R.string.history_detail_not_found_title),
            body = stringResource(R.string.history_detail_not_found_body),
            icon = Icons.Default.Search,
          )
        }
      is HistoryDetailUiState.Error -> ErrorBody(state.message, onBack)
      is HistoryDetailUiState.Content ->
        ContentBody(
          state,
          TopBarHandles(scrollBehavior, topBarSettle, scrollState),
          backgroundGeometry,
          onBack,
          onDeleteClick,
          onProcessNow,
          onItemClick,
          onBlockClick,
        )
    }
  }
  if (state is HistoryDetailUiState.Content && state.deleteConfirmation) {
    DeleteConfirmationDialog(onDismissDelete, onConfirmDelete, state.deleteError)
  }
}

/** Destructive action from the history card, confirmed before anything is deleted (#403). */
@Composable
private fun DeleteConfirmationDialog(
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
  failed: Boolean,
) {
  val colors = destructiveDialogButtonColors()
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.history_detail_delete_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        Text(stringResource(R.string.history_detail_delete_body))
        if (failed) {
          Text(
            stringResource(R.string.history_detail_delete_error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onConfirm, colors = colors.confirm) {
        Text(stringResource(R.string.history_detail_delete_confirm))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, colors = colors.dismiss) {
        Text(stringResource(R.string.history_detail_delete_cancel))
      }
    },
  )
}

@Composable
private fun ErrorBody(message: String, onBack: () -> Unit) {
  BackActionBody(onBack) {
    Column(
      Modifier.fillMaxSize().padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      ShapedIcon(
        Icons.Default.Close,
        shape = MaterialShapes.Cookie9Sided,
        size = AppTheme.sizes.emptyStateIcon,
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
      )
      Text(
        stringResource(R.string.history_detail_error_title),
        style = MaterialTheme.typography.displaySmall,
        textAlign = TextAlign.Center,
      )
      Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
  }
}

/** A full-screen message with the full-width "Back" action at the bottom (DESIGN.md). */
@Composable
private fun BackActionBody(onBack: () -> Unit, message: @Composable () -> Unit) {
  // The action keeps a full primary target and grows with the text at large accessibility fonts.
  val minHeight = AppTheme.sizes.primaryAction * LocalDensity.current.fontScale
  Column(
    Modifier.fillMaxSize()
      .windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
      ),
  ) {
    Box(Modifier.weight(1f).fillMaxWidth()) { message() }
    Button(
      onClick = onBack,
      modifier =
        Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
          .fillMaxWidth()
          .heightIn(min = minHeight),
      contentPadding =
        PaddingValues(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
    ) {
      ButtonIconLabel(
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        label = stringResource(R.string.history_detail_back),
        iconModifier = Modifier.testTag(DETAIL_BACK_ICON_TAG),
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

/** Height of the expanded title, measured before the date in the same app-bar column. */
private class HeaderMetrics {
  var titleHeight: Int = 0
}

/**
 * M3's large bar keeps part of its title-bottom reservation below the date, clamped by the room
 * left in the app bar. The public TwoRowsTopAppBar hardcodes that reservation to zero, so the
 * expanded date reserves it in layout: 28 dp minus the date's descender, but never more than the
 * free space in the bar. No draw offset and no font-scale threshold; the bar follows its content.
 */
private fun Modifier.headerTitle(metrics: HeaderMetrics): Modifier =
  layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    metrics.titleHeight = placeable.height
    layout(
      placeable.width,
      placeable.height,
      alignmentLines = mapOf(LastBaseline to placeable[LastBaseline]),
    ) {
      placeable.placeRelative(0, 0)
    }
  }

private fun Modifier.headerDate(metrics: HeaderMetrics): Modifier =
  layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val baseline = placeable[LastBaseline]
    val descender = if (baseline != AlignmentLine.Unspecified) placeable.height - baseline else 0
    val reservation = AppTheme.spacing.l + AppTheme.spacing.m
    val row =
      TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight -
        TopAppBarDefaults.LargeAppBarCollapsedHeight
    val gap =
      max(
        0,
        min(
          reservation.roundToPx() - descender,
          row.roundToPx() - metrics.titleHeight - placeable.height,
        ),
      )
    layout(
      placeable.width,
      placeable.height + gap,
      alignmentLines = mapOf(LastBaseline to baseline),
    ) {
      placeable.placeRelative(0, 0)
    }
  }

/** The pinned title fades the edge where its text is actually cut. */
@Composable
private fun CollapsedTitle(title: String, maxLines: Int) {
  var overflow by remember { mutableStateOf<FadeOverflowOrientation?>(null) }
  // One line runs to the edge and is cut sideways; only the large-font title wraps and drops lines.
  val softWrap = maxLines > COLLAPSED_TITLE_MAX_LINES
  Text(
    title,
    style = MaterialTheme.typography.titleLarge,
    maxLines = maxLines,
    softWrap = softWrap,
    overflow = TextOverflow.Clip,
    onTextLayout = { layout ->
      overflow = collapsedFadeOrientation(layout.hasVisualOverflow, softWrap)
    },
    modifier =
      Modifier.testTag(DETAIL_TITLE_COLLAPSED)
        .fadeOverflow(overflow != null, overflow ?: FadeOverflowOrientation.End),
  )
}

/** The collapsing header state of the card, hoisted above its loading state (#514). */
private class TopBarHandles(
  val scrollBehavior: TopAppBarScrollBehavior,
  val settle: TwoRowsTopBarSettle,
  val contentScroll: ScrollState,
)

/**
 * Reports the height of the expanded header row to its settle: the title and the date together,
 * never lower than the row itself (#514).
 */
private class ExpandedRowReport(private val settle: TwoRowsTopBarSettle, density: Density) {
  private val minHeight =
    with(density) {
      (TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight -
          TopAppBarDefaults.LargeAppBarCollapsedHeight)
        .roundToPx()
    }
  private var titleHeight = 0
  private var dateHeight = 0
  val title: Modifier = Modifier.onSizeChanged {
    titleHeight = it.height
    report()
  }
  val date: Modifier = Modifier.onSizeChanged {
    dateHeight = it.height
    report()
  }

  private fun report() {
    settle.expandedRowHeight = maxOf(minHeight, titleHeight + dateHeight)
  }
}

@Composable
private fun ContentBody(
  state: HistoryDetailUiState.Content,
  topBar: TopBarHandles,
  backgroundGeometry: TonalBackgroundGeometry,
  onBack: () -> Unit,
  onDeleteClick: () -> Unit,
  onProcessNow: () -> Unit,
  onItemClick: (TechniqueSheetTarget) -> Unit,
  onBlockClick: (BlockSheetTarget) -> Unit,
) {
  val scroll = topBar.scrollBehavior
  val headerMetrics = remember { HeaderMetrics() }
  val density = LocalDensity.current
  val expandedRow = remember(topBar.settle, density) { ExpandedRowReport(topBar.settle, density) }
  val formatter = rememberAppDateFormatter()
  val collapsedMaxLines = collapsedTitleMaxLines(LocalDensity.current.fontScale)
  val titleEndInset =
    with(LocalDensity.current) { (AppTheme.spacing.l - AppTheme.spacing.s).roundToPx() }
  val title = workoutTitle(state.title, state.isRunSession)
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  Column(Modifier.fillMaxSize()) {
    TwoRowsTopAppBar(
      modifier = Modifier.testTag(DETAIL_TOP_BAR_TAG),
      // LargeFlexibleTopAppBar composes its title slot twice (expanded and collapsed rows), which
      // would register two shared elements with the same key and never settle after the transition.
      title = { expanded ->
        if (expanded) {
          Text(
            title.breakableAfterHyphens(),
            style = MaterialTheme.typography.headlineLarge,
            // The expanded title keeps wrapping in full; only the collapsed row is limited.
            modifier =
              expandedRow.title
                .twoRowsTitleEndInset(titleEndInset)
                .headerTitle(headerMetrics)
                .sharedTitle(historyTitleKey(state.id))
                .testTag(DETAIL_TITLE_EXPANDED),
          )
        } else {
          CollapsedTitle(title.breakableAfterHyphens(), collapsedMaxLines)
        }
      },
      subtitle = { expanded ->
        Text(
          formatter.full(state.date),
          style =
            if (expanded) MaterialTheme.typography.titleMedium
            else MaterialTheme.typography.labelMedium,
          // The scrolled bar has no tint of its own, so the small date lies on a tonal surface
          // spot, where `onSurfaceVariant` drops below 4.5:1.
          color = if (expanded) Color.Unspecified else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          // M3 centres the title column in the collapsed row. The padding keeps the date clear of
          // the bar's bottom edge both when the row is 64 dp and when text grows past it.
          modifier =
            if (expanded) expandedRow.date.headerDate(headerMetrics)
            else Modifier.padding(bottom = AppTheme.spacing.s),
        )
      },
      navigationIcon = {
        IconButton(onBack) {
          Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.history_detail_back),
          )
        }
      },
      actions = {
        // Generated and in-progress workouts are sessions, not history rows (#372).
        if (state.status == WorkoutStatus.Completed || state.status == WorkoutStatus.Cancelled) {
          IconButton(onClick = onDeleteClick) {
            Icon(
              Icons.Outlined.Delete,
              contentDescription = stringResource(R.string.history_detail_delete),
              // The transparent app bar sits over a tonal surface spot: `onSurfaceVariant` (the
              // action default) drops below 3:1 there, while `onSurface` stays readable.
              tint = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      },
      collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
      expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight,
      colors =
        TopAppBarDefaults.topAppBarColors(
          containerColor = Color.Transparent,
          // The fade below the bar ends in the pixels behind it, so the scrolled bar has no tint.
          scrolledContainerColor = Color.Transparent,
        ),
      scrollBehavior = scroll,
    )
    Column(
      Modifier.weight(1f)
        .fillMaxWidth()
        .testTag(DETAIL_SCROLL_TAG)
        .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
        .fadeOverflowToBackground(
          topBar.contentScroll.canScrollBackward,
          backgroundPainter,
          backgroundGeometry.size,
          viewportOrigin - backgroundGeometry.origin,
          fromTop = true,
        )
        .nestedScroll(scroll.nestedScrollConnection)
        .verticalScroll(topBar.contentScroll)
        .padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
    ) {
      StatsHeader(state)
      if (state.debriefPending) DebriefPendingActions(state, onProcessNow)
      if (state.rationale.isNotBlank()) CoachNote(state.rationale)
      state.checkin?.let { CheckinIsland(it) }
      BlocksSection(state.blocks, onItemClick)
      if (state.edits.isNotEmpty()) EditsIsland(state.edits, formatter, onItemClick, onBlockClick)
      if (state.hasFeedback()) {
        FeedbackIsland(state.effort, state.howItWent, state.followUp)
      }
    }
  }
}

/** Effort, the note or stored follow-up turns: any of them fills the feedback island. */
private fun HistoryDetailUiState.Content.hasFeedback(): Boolean =
  effort != null || howItWent != null || followUp.isNotEmpty()

@Composable
private fun StatsHeader(state: HistoryDetailUiState.Content) {
  HeroCard(Modifier.testTag(HISTORY_SUMMARY_CARD_TAG)) {
    val (tone, icon) =
      when (state.status) {
        WorkoutStatus.Completed -> BadgeTone.Neutral to Icons.Default.Check
        WorkoutStatus.InProgress -> BadgeTone.Tertiary to Icons.Default.PlayArrow
        WorkoutStatus.Generated -> BadgeTone.Secondary to Icons.Default.DateRange
        WorkoutStatus.Cancelled -> BadgeTone.Error to Icons.Default.Close
      }
    // Long translations wrap at word boundaries instead of being cut at large font.
    StatusBadge(stringResource(state.status.labelRes()), tone, icon = icon, wrapLabel = true)
    if (state.debriefPending) {
      StatusBadge(
        stringResource(R.string.history_debrief_pending),
        BadgeTone.Tertiary,
        wrapLabel = true,
      )
    }
    val place = state.place
    if (place != null) {
      val placeName = place.text().breakableAfterHyphens()
      WordBreakAwareLayout(
        inline = { onTextLayout ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          ) {
            PlaceIcon()
            Text(
              placeName,
              style = MaterialTheme.typography.labelMedium,
              onTextLayout = onTextLayout,
            )
          }
        },
        stacked = {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            PlaceIcon()
            Text(placeName, style = MaterialTheme.typography.labelMedium)
          }
        },
        inputs = arrayOf(placeName),
      )
    }
    val minutes = state.durationMin
    val sets =
      state.blocks
        .filter { it.kind == BlockKind.Strength }
        .sumOf { block -> block.items.sumOf { it.sets.size } }
    val tonnage = state.tonnageKg
    StatTileRow(
      buildList {
        if (minutes != null) {
          add(DosePart(minutes.toString(), stringResource(CoreR.string.dose_unit_minutes)))
        }
        add(DosePart(sets.toString(), pluralStringResource(CoreR.plurals.dose_unit_sets, sets)))
        if (tonnage != null) {
          add(
            DosePart(
              formatNumber(tonnage, LocalConfiguration.current.locales[0]),
              stringResource(CoreR.string.dose_unit_kg),
            ),
          )
        }
      },
      containerColor = MaterialTheme.colorScheme.surfaceBright,
      contentColor = MaterialTheme.colorScheme.onSurface,
    )
  }
}

/** The place marker stays decorative; the name text beside it carries the information. */
@Composable
private fun PlaceIcon() {
  Icon(
    Icons.Default.Place,
    contentDescription = stringResource(R.string.history_place),
    tint = LocalContentColor.current,
  )
}

/** Manual extraction of a saved debrief; a failed attempt stays pending and offers a retry. */
@Composable
private fun DebriefPendingActions(
  state: HistoryDetailUiState.Content,
  onProcessNow: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.extraLarge,
  ) {
    Column(
      Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      Button(
        onClick = onProcessNow,
        enabled = !state.processing,
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = AppTheme.sizes.primaryAction * LocalDensity.current.fontScale),
      ) {
        ButtonIconLabel(
          icon = Icons.Filled.Refresh,
          label = stringResource(R.string.history_detail_debrief_process_now),
          loading = state.processing,
        )
      }
      if (state.processError) {
        Text(
          stringResource(R.string.history_detail_debrief_process_error),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun CoachNote(rationale: String) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    shape = MaterialTheme.shapes.extraLarge,
  ) {
    WordBreakAwareLayout(
      inline = { onTextLayout ->
        CoachNoteBody(rationale, stacked = false, onRationaleLayout = onTextLayout)
      },
      stacked = { CoachNoteBody(rationale, stacked = true) },
      inputs = arrayOf(rationale),
    )
  }
}

@Composable
private fun CoachNoteBody(
  rationale: String,
  stacked: Boolean,
  onRationaleLayout: ((TextLayoutResult) -> Unit)? = null,
) {
  val icon: @Composable () -> Unit = {
    ShapedIcon(
      Icons.Default.Person,
      shape = MaterialShapes.Cookie9Sided,
      size = AppTheme.sizes.shapedIconLarge,
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
    )
  }
  val why: @Composable () -> Unit = {
    Text(stringResource(R.string.history_detail_why), style = MaterialTheme.typography.titleMedium)
  }
  val body: @Composable () -> Unit = {
    Text(
      rationale,
      style = MaterialTheme.typography.bodyLarge,
      onTextLayout = onRationaleLayout,
    )
  }
  if (stacked) {
    Column(
      Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    ) {
      icon()
      why()
      body()
    }
  } else {
    Row(
      Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
    ) {
      icon()
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        why()
        body()
      }
    }
  }
}

/**
 * Leading anchor of a check-in or feedback row. The icon names the row and stays decorative; the
 * headline and its value still read as one node. The marker is the one layout guards use for
 * settings rows, so all anchored islands are checked the same way.
 */
@Composable
private fun HistoryRowAnchor(icon: ImageVector, tag: String) {
  ShapedIcon(icon, modifier = Modifier.islandRowAnchor().testTag(tag))
}

@Composable
private fun CheckinIsland(checkin: CheckinUi) {
  val areas = checkin.sore.map { stringResource(it.labelRes()) }
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(stringResource(R.string.history_detail_checkin))
    IslandGroup(null) {
      row("minutes") {
        IslandRow(
          stringResource(R.string.history_detail_checkin_time),
          headlineStyle = MaterialTheme.typography.titleMedium,
          headlineModifier = Modifier.testTag(DETAIL_CHECKIN_TIME_HEADLINE_TAG),
          leadingContent = {
            HistoryRowAnchor(AppIcons.Stopwatch, DETAIL_CHECKIN_TIME_ANCHOR_TAG)
          },
          avoidCrowdedTrailing = true,
          trailing = {
            DoseChip(
              DosePart(
                checkin.minutes.toString(),
                stringResource(CoreR.string.dose_unit_minutes),
              ),
            )
          },
        )
      }
      if (checkin.energy != null) {
        row("energy") {
          IslandRow(
            stringResource(R.string.history_detail_energy),
            headlineStyle = MaterialTheme.typography.titleMedium,
            headlineModifier = Modifier.testTag(DETAIL_CHECKIN_ENERGY_HEADLINE_TAG),
            leadingContent = { HistoryRowAnchor(AppIcons.Bolt, DETAIL_CHECKIN_ENERGY_ANCHOR_TAG) },
            avoidCrowdedTrailing = true,
            trailing = {
              val description =
                stringResource(
                  R.string.history_detail_energy_description,
                  checkin.energy,
                  ENERGY_MAX,
                )
              DoseChip(
                DosePart(
                  checkin.energy.toString(),
                  stringResource(R.string.history_detail_energy_of, ENERGY_MAX),
                ),
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
              )
            },
          )
        }
      }
      row("sore") {
        IslandRow(
          stringResource(R.string.history_detail_sore),
          headlineStyle = MaterialTheme.typography.titleMedium,
          headlineModifier = Modifier.testTag(DETAIL_CHECKIN_SORE_HEADLINE_TAG),
          leadingContent = {
            HistoryRowAnchor(Icons.Default.Warning, DETAIL_CHECKIN_SORE_ANCHOR_TAG)
          },
          supportingContent =
            if (areas.isEmpty()) {
              { Text(stringResource(R.string.history_detail_none)) }
            } else {
              {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                  verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                ) {
                  areas.forEach { area ->
                    Surface(
                      color = MaterialTheme.colorScheme.surfaceContainerHighest,
                      contentColor = MaterialTheme.colorScheme.onSurface,
                      shape = MaterialTheme.shapes.small,
                    ) {
                      Text(
                        area,
                        style = MaterialTheme.typography.labelLarge,
                        modifier =
                          Modifier.padding(
                            horizontal = AppTheme.spacing.s,
                            vertical = AppTheme.spacing.xs,
                          ),
                      )
                    }
                  }
                }
              }
            },
        )
      }
      if (checkin.note != null) {
        val note = checkin.note
        row("note") {
          WordBreakAwareLayout(
            inline = { onTextLayout ->
              IslandRow(
                stringResource(R.string.history_detail_note),
                headlineStyle = MaterialTheme.typography.titleMedium,
                headlineModifier = Modifier.testTag(DETAIL_CHECKIN_NOTE_HEADLINE_TAG),
                leadingContent = {
                  HistoryRowAnchor(Icons.Default.Edit, DETAIL_CHECKIN_NOTE_ANCHOR_TAG)
                },
                supporting = note,
                supportingMaxLines = 2,
                onSupportingTextLayout = onTextLayout,
              )
            },
            stacked = {
              IslandRow(
                stringResource(R.string.history_detail_note),
                headlineStyle = MaterialTheme.typography.titleMedium,
                headlineModifier = Modifier.testTag(DETAIL_CHECKIN_NOTE_HEADLINE_TAG),
                supporting = note,
                supportingMaxLines = 2,
              )
            },
            inputs = arrayOf(note),
          )
        }
      }
    }
  }
}

@Composable
private fun BlocksSection(
  blocks: List<DetailBlockUi>,
  onItemClick: (TechniqueSheetTarget) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(stringResource(R.string.history_detail_blocks), count = blocks.size)
    // An empty group would still add its gap to the header.
    if (blocks.isEmpty()) return@Column
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl)) {
      blocks.forEachIndexed { blockIndex, block ->
        val timer = timerParts(block.format, block.timer)
        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
          BlockHeader(block)
          IslandGroup(null) {
            if (timer.isNotEmpty()) {
              row("timer") {
                IslandRow(
                  stringResource(block.format.timerCaptionRes()),
                  headlineStyle = MaterialTheme.typography.titleMedium,
                  supportingContent = { DoseChipRow(timer) },
                )
              }
            }
            // Names may repeat within a block, so rows are keyed by position.
            block.items.forEachIndexed { index, item ->
              row("item:$index") {
                ItemFactRow(item, block.metconResult != null, "$blockIndex:$index", onItemClick)
              }
            }
            val metconResult = block.metconResult
            if (metconResult != null && hasMetconResultScore(metconResult, block.format)) {
              row("result") {
                val result = metconResultParts(metconResult, block.format)
                IslandRow(
                  stringResource(R.string.history_detail_result),
                  headlineStyle = MaterialTheme.typography.titleMedium,
                  supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                      if (result.parts.isNotEmpty()) DoseChipRow(result.parts)
                      if (result.capped) {
                        StatusBadge(
                          stringResource(CoreR.string.metcon_result_capped_only),
                          BadgeTone.Neutral,
                        )
                      }
                    }
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}

/** What the values of the timer row are; the units on the chips tell several values apart. */
@StringRes
private fun BlockFormat.timerCaptionRes(): Int =
  when (this) {
    BlockFormat.Amrap -> R.string.history_detail_timer_duration
    BlockFormat.ForTime -> R.string.history_detail_timer_cap
    else -> R.string.history_detail_timer
  }

/**
 * A block heading keeps its kind and format labels whole. The rating pill is measured as a trailing
 * item first and then with the pill below, where the labels get the full width. It moves below when
 * it splits a word or when it costs either label an extra line. This is the same measured fallback
 * as the history list row, so the header is unchanged at font sizes where the trailing pill fits.
 * When the pill moves below, its line joins the labels: three or more lines top-align the leading
 * icon with the kind, as on Today (#312), while one and two lines stay centered.
 */
@Composable
private fun BlockHeader(block: DetailBlockUi) {
  val kind = stringResource(block.kind.labelRes())
  val format = stringResource(block.format.labelRes())
  val rating = block.rating
  val ratingLabel = rating?.let { stringResource(it.labelRes()) }
  val description =
    if (rating != null && ratingLabel != null) {
      stringResource(R.string.history_detail_rating_description, kind, ratingLabel)
    } else {
      ""
    }
  val trailing = remember { HeaderProbe() }
  val fullWidth = remember { HeaderProbe() }
  SubcomposeLayout(
    Modifier.padding(horizontal = AppTheme.spacing.xs).semantics(mergeDescendants = true) {
      heading()
    },
  ) { constraints ->
    trailing.clear()
    fullWidth.clear()
    // Both probes are measured but never placed; their semantics are cleared so the heading reads
    // only once.
    subcompose("trailing") {
        BlockHeaderContent(
          block,
          kind,
          format,
          rating,
          ratingLabel,
          description,
          badgeBelow = false,
          probe = true,
          measure = trailing,
        )
      }
      .first()
      .measure(constraints)
    subcompose("full") {
        BlockHeaderContent(
          block,
          kind,
          format,
          rating,
          ratingLabel,
          description,
          badgeBelow = true,
          probe = true,
          measure = fullWidth,
        )
      }
      .first()
      .measure(constraints)
    val badgeBelow = headerBadgeBelow(trailing, fullWidth)
    // The placed heading has the same label widths as the matching probe: the rating only joins the
    // column when it moves below. The probe's measured line counts therefore describe the real
    // text.
    val measured = if (badgeBelow) fullWidth else trailing
    val topAlign =
      shouldTopAlignLeadingIcon(
        kindLines = measured.kindLines,
        formatLines = measured.formatLines,
        extraLines = if (badgeBelow) 1 else 0,
      )
    val header =
      subcompose("header") {
          BlockHeaderContent(
            block,
            kind,
            format,
            rating,
            ratingLabel,
            description,
            badgeBelow = badgeBelow,
            probe = false,
            topAlign = topAlign,
          )
        }
        .first()
        .measure(constraints)
    layout(header.width, header.height) { header.placeRelative(0, 0) }
  }
}

/** Text layout facts collected from one never-placed probe of the block heading. */
internal class HeaderProbe {
  var kindLines: Int = 0
  var kindBreaksWord: Boolean = false
  var formatLines: Int = 0
  var formatBreaksWord: Boolean = false

  fun clear() {
    kindLines = 0
    kindBreaksWord = false
    formatLines = 0
    formatBreaksWord = false
  }
}

/** The pill yields when it splits a label or costs either label an extra line. */
internal fun headerBadgeBelow(trailing: HeaderProbe, fullWidth: HeaderProbe): Boolean =
  trailing.kindBreaksWord ||
    trailing.formatBreaksWord ||
    trailing.kindLines > fullWidth.kindLines ||
    trailing.formatLines > fullWidth.formatLines

@Composable
private fun BlockHeaderContent(
  block: DetailBlockUi,
  kind: String,
  format: String,
  rating: BlockRating?,
  ratingLabel: String?,
  ratingDescription: String,
  badgeBelow: Boolean,
  probe: Boolean,
  topAlign: Boolean = false,
  measure: HeaderProbe? = null,
) {
  // The probe is measured but never placed; clearing each node keeps its text out of the heading.
  val clear = if (probe) Modifier.clearAndSetSemantics {} else Modifier
  // Only the placed heading carries tags, so layout checks never pick up a probe's copy.
  val iconModifier = if (probe) Modifier else Modifier.testTag(DETAIL_BLOCK_HEADER_ICON_TAG)
  val textModifier = if (probe) Modifier else Modifier.testTag(DETAIL_BLOCK_HEADER_TEXT_TAG)
  val kindModifier = if (probe) clear else clear.testTag(DETAIL_BLOCK_HEADER_KIND_TAG)
  val badgeModifier =
    if (probe) clear else Modifier.clearAndSetSemantics { contentDescription = ratingDescription }
  val badge: @Composable () -> Unit = {
    if (rating != null && ratingLabel != null) {
      RatingBadge(rating, ratingLabel, badgeModifier)
    }
  }
  Row(
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
    verticalAlignment = if (topAlign) Alignment.Top else Alignment.CenterVertically,
  ) {
    if (probe) {
      Box(Modifier.size(AppTheme.sizes.shapedIconLarge))
    } else {
      BlockKindIcon(block.kind, size = AppTheme.sizes.shapedIconLarge, modifier = iconModifier)
    }
    Column(Modifier.weight(1f).then(textModifier)) {
      Text(
        kind,
        style = MaterialTheme.typography.titleLarge,
        modifier = kindModifier,
        onTextLayout = {
          if (measure != null) {
            measure.kindLines = it.lineCount
            measure.kindBreaksWord = it.breaksWord(kind)
          }
        },
      )
      Text(
        format,
        style = MaterialTheme.typography.bodyMedium,
        // The heading sits on the screen's tonal background; onSurface keeps the caption readable
        // over every spot, at any content height and in every palette.
        color = MaterialTheme.colorScheme.onSurface,
        modifier = clear,
        onTextLayout = {
          if (measure != null) {
            measure.formatLines = it.lineCount
            measure.formatBreaksWord = it.breaksWord(format)
          }
        },
      )
      if (badgeBelow) badge()
    }
    if (!badgeBelow) badge()
  }
}

@Composable
private fun RatingBadge(rating: BlockRating, label: String, modifier: Modifier = Modifier) {
  StatusBadge(
    label,
    when (rating) {
      BlockRating.Easy -> BadgeTone.Tertiary
      BlockRating.Ok -> BadgeTone.Neutral
      BlockRating.Hard -> BadgeTone.Secondary
    },
    modifier = modifier,
  )
}

/** A line ending inside a word means the trailing pill squeezed the label. */
private fun TextLayoutResult.breaksWord(text: String): Boolean =
  (0 until lineCount).any { line ->
    val end = getLineEnd(line, visibleEnd = true)
    end != text.length && !text[end].isWhitespace()
  }

/**
 * A logged item is filled with `primaryContainer`, so all of its text uses `onPrimaryContainer`.
 * Items of a metcon with a block result carry no set facts and are not marked "Not logged".
 */
@Composable
private fun ItemFactRow(
  item: DetailItemUi,
  hasBlockResult: Boolean,
  key: String,
  onItemClick: (TechniqueSheetTarget) -> Unit,
) {
  val logged = item.sets.isNotEmpty()
  val textColor =
    if (logged) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
  val factColor =
    if (logged) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
  val dose = doseText(item.item)
  // One accessible node per item, as a list item reads.
  WordBreakAwareLayout(
    modifier =
      Modifier.fillMaxWidth()
        // The whole row is about one exercise: tapping it opens that exercise's technique. The
        // check icon has no own action, so merging keeps one TalkBack node with a button role.
        .clickable(
          onClick = {
            onItemClick(
              TechniqueSheetTarget(
                content = item.technique,
                doseText = dose,
                note = item.item.note ?: item.item.newExercise?.description,
              ),
            )
          },
          onClickLabel = stringResource(CoreR.string.technique_open, item.name),
          role = Role.Button,
        )
        .testTag("$HISTORY_EXERCISE_TAG:$key")
        .semantics(mergeDescendants = true) {}
        .then(
          if (logged) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier,
        )
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    inline = { onTextLayout ->
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ItemFactContent(
          item,
          hasBlockResult,
          logged,
          textColor,
          factColor,
          Modifier.weight(1f),
          onTextLayout,
        )
        if (logged) LoggedCheck()
      }
    },
    stacked = {
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        ItemFactContent(item, hasBlockResult, logged, textColor, factColor, Modifier.fillMaxWidth())
        if (logged) LoggedCheck()
      }
    },
    inputs = arrayOf<Any?>(item.name, item.nameEnglish, logged, hasBlockResult),
  )
}

@Composable
private fun ItemFactContent(
  item: DetailItemUi,
  hasBlockResult: Boolean,
  logged: Boolean,
  textColor: Color,
  factColor: Color,
  modifier: Modifier = Modifier,
  onNameLayout: ((TextLayoutResult) -> Unit)? = null,
) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
    Text(
      item.name,
      style = MaterialTheme.typography.titleMedium,
      color = textColor,
      onTextLayout = onNameLayout,
    )
    if (item.nameEnglish != null) {
      Text(
        item.nameEnglish.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = textColor,
      )
    }
    Text(
      stringResource(R.string.history_detail_plan),
      style = MaterialTheme.typography.labelMedium,
      color = textColor,
    )
    val plan = doseParts(item.item)
    if (plan.isNotEmpty()) DoseChipRow(plan)
    when {
      logged ->
        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
          Text(
            stringResource(R.string.history_detail_done),
            style = MaterialTheme.typography.titleSmall,
            color = factColor,
          )
          // One chip row per completed set, in setIndex order from the mapper. A logged run
          // shows distance, time and computed pace; all other facts keep the generic dose.
          item.sets.forEach { fact ->
            if (fact.distanceM != null && fact.distanceM > 0) {
              DoseChipRow(runFactParts(fact.distanceM, fact.timeSec))
            } else {
              DoseChipRow(setFactParts(fact.kg, fact.reps, fact.timeSec))
            }
          }
        }
      !hasBlockResult ->
        Text(
          stringResource(R.string.history_detail_not_logged),
          style = MaterialTheme.typography.bodyMedium,
          color = textColor,
        )
    }
  }
}

@Composable
private fun LoggedCheck() {
  Icon(
    Icons.Default.Check,
    stringResource(R.string.history_detail_logged),
    tint = MaterialTheme.colorScheme.onPrimaryContainer,
  )
}

@Composable
private fun EditsIsland(
  edits: List<EditUi>,
  formatter: AppDateFormatter,
  onItemClick: (TechniqueSheetTarget) -> Unit,
  onBlockClick: (BlockSheetTarget) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(stringResource(R.string.history_detail_edits), count = edits.size)
    IslandGroup(null) {
      edits.forEachIndexed { index, edit ->
        row("edit:$index") {
          WordBreakAwareLayout(
            inline = { onTextLayout ->
              Row(
                Modifier.fillMaxWidth()
                  .padding(
                    horizontal = AppTheme.spacing.l,
                    vertical = AppTheme.spacing.m,
                  ),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
              ) {
                EditStamp(edit, formatter)
                EditContent(
                  edit,
                  index,
                  onTextLayout,
                  onItemClick,
                  onBlockClick,
                  Modifier.weight(1f),
                )
              }
            },
            stacked = {
              Column(
                Modifier.fillMaxWidth()
                  .padding(
                    horizontal = AppTheme.spacing.l,
                    vertical = AppTheme.spacing.m,
                  ),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
              ) {
                EditStamp(edit, formatter)
                EditContent(edit, index, null, onItemClick, onBlockClick, Modifier.fillMaxWidth())
              }
            },
            inputs = arrayOf<Any?>(edit.feedbackText, edit.source, edit.changes),
          )
        }
      }
    }
  }
}

/** Date and clock are separate lines: one combined string would squeeze the edit text. */
@Composable
private fun EditStamp(edit: EditUi, formatter: AppDateFormatter) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column {
      Text(
        formatter.short(edit.at.toLocalDate()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
      )
      Text(
        formatter.time(edit.at),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
      )
    }
    TimelineAnchor()
  }
}

/** Source, coach feedback and the change rows of one edit. */
@Composable
private fun EditContent(
  edit: EditUi,
  editIndex: Int,
  onTextLayout: ((TextLayoutResult) -> Unit)?,
  onItemClick: (TechniqueSheetTarget) -> Unit,
  onBlockClick: (BlockSheetTarget) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
    Text(
      edit.sourceText(),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
      onTextLayout = onTextLayout,
    )
    if (edit.source == EditSource.AiFeedback && edit.feedbackText != null) {
      Text(
        edit.feedbackText,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        onTextLayout = onTextLayout,
      )
    }
    edit.changes.forEachIndexed { changeIndex, change ->
      EditChangeRow(
        change,
        onTextLayout,
        blockLink = { name, block ->
          NameLink(
            name = name,
            tag = editBlockTag(editIndex, changeIndex),
            onClick = { onBlockClick(block) },
            opensBlock = true,
          )
        },
      ) { name, technique, note, side ->
        NameLink(
          name = name,
          tag = editNameTag(editIndex, changeIndex, side),
          // A sheet opened from the log shows no dose: the row already shows what changed.
          onClick = { onItemClick(TechniqueSheetTarget(content = technique, note = note)) },
        )
      }
    }
  }
}

/**
 * A tappable name in the edit log. An exercise opens its technique sheet (#443); with [opensBlock]
 * the name stands for a whole block and opens the list of its exercises (#627).
 */
private class NameLink(
  val name: String,
  val tag: String,
  val onClick: () -> Unit,
  val opensBlock: Boolean = false,
)

/** TalkBack action label of a [NameLink]; an exercise has the same string as a block item row. */
@Composable
private fun NameLink.label(): String =
  stringResource(
    if (opensBlock) CoreR.string.block_sheet_open else CoreR.string.technique_open,
    name,
  )

/**
 * One name as a button: at least a touch target tall, announced like a block item row. The text
 * keeps wrapping in full; the whole wrapped block is the target. [contentAlignment] places the text
 * inside the target without shrinking it.
 */
private fun Modifier.nameLink(
  link: NameLink,
  label: String,
  minHeight: Dp,
  contentAlignment: Alignment.Vertical = Alignment.CenterVertically,
): Modifier =
  clickable(onClick = link.onClick, onClickLabel = label, role = Role.Button)
    .heightIn(min = minHeight)
    .wrapContentHeight(contentAlignment)
    .testTag(link.tag)
    .then(
      if (link.opensBlock) Modifier.semantics { this[BlockSummary] = true } else Modifier,
    )

/** Builds the link of one exercise name: its shown name, sheet content, note and change side. */
private typealias NameLinkFactory = (String, TechniqueContent, String?, EditNameSide) -> NameLink

/**
 * One edit part rendered with icons, names and dose chips instead of a pre-glued string. A name
 * that still breaks inside a word on its own line reports to [onNameLayout], so the edit row can
 * give its content the full width. Every exercise name and every added or removed block is a
 * [NameLink].
 */
@Composable
private fun EditChangeRow(
  change: EditChangeUi,
  onNameLayout: ((TextLayoutResult) -> Unit)?,
  blockLink: (String, BlockSheetTarget) -> NameLink,
  link: NameLinkFactory,
) {
  when (change) {
    is EditChangeUi.ExerciseSwapped ->
      ExerciseSwapRow(
        change,
        link(change.from, change.fromTechnique, change.fromNote, EditNameSide.From),
        link(change.to, change.toTechnique, change.toNote, EditNameSide.To),
        onNameLayout,
      )
    is EditChangeUi.DoseChanged ->
      ChangeColumn(
        change.exercise,
        link(change.exercise, change.technique, change.note, EditNameSide.To),
        onNameLayout,
        { modifier ->
          ChangeDoseValue(dosePartFor(change.field, change.from), muted = true, modifier = modifier)
        },
        { modifier ->
          ChangeDoseValue(dosePartFor(change.field, change.to), muted = false, modifier = modifier)
        },
      )
    is EditChangeUi.LoadChanged ->
      ChangeColumn(
        change.exercise,
        link(change.exercise, change.technique, change.note, EditNameSide.To),
        onNameLayout,
        { modifier ->
          ChangeDoseValue(loadPartFor(change.from), muted = true, modifier = modifier)
        },
        { modifier -> ChangeDoseValue(loadPartFor(change.to), muted = false, modifier = modifier) },
      )
    is EditChangeUi.ItemAdded ->
      AddRemoveRow(
        change.exercise,
        Icons.Default.Add,
        stringResource(R.string.history_detail_edit_exercise_added),
        onNameLayout,
        link(change.exercise, change.technique, change.note, EditNameSide.To),
      )
    is EditChangeUi.ItemRemoved ->
      AddRemoveRow(
        change.exercise,
        AppIcons.Remove,
        stringResource(R.string.history_detail_edit_exercise_removed),
        onNameLayout,
        link(change.exercise, change.technique, change.note, EditNameSide.From),
      )
    is EditChangeUi.ItemChanged -> {
      // The localized sentence stays whole: the entire row is the one button of this exercise.
      val nameLink = link(change.exercise, change.technique, change.note, EditNameSide.To)
      Text(
        stringResource(R.string.history_detail_edit_exercise_changed, change.exercise),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
          Modifier.fillMaxWidth().nameLink(nameLink, nameLink.label(), AppTheme.sizes.touchTarget),
      )
    }
    is EditChangeUi.BlockAdded -> {
      val name = stringResource(change.block.kind.labelRes())
      AddRemoveRow(
        name,
        Icons.Default.Add,
        stringResource(R.string.history_detail_edit_block_added),
        onNameLayout,
        blockLink(name, change.block),
      )
    }
    is EditChangeUi.BlockRemoved -> {
      val name = stringResource(change.block.kind.labelRes())
      AddRemoveRow(
        name,
        AppIcons.Remove,
        stringResource(R.string.history_detail_edit_block_removed),
        onNameLayout,
        blockLink(name, change.block),
      )
    }
    is EditChangeUi.BlockChanged ->
      Text(
        pluralStringResource(
          R.plurals.history_detail_edit_block_changed,
          change.block,
          change.block,
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    EditChangeUi.PlanTextChanged ->
      Text(
        stringResource(R.string.history_detail_edit_plan_text_changed),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
  }
}

@Composable
private fun ExerciseSwapRow(
  change: EditChangeUi.ExerciseSwapped,
  from: NameLink,
  to: NameLink,
  onNameLayout: ((TextLayoutResult) -> Unit)?,
) {
  val target = AppTheme.sizes.touchTarget
  FlowRow(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      change.from,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textDecoration = TextDecoration.LineThrough,
      modifier = Modifier.nameLink(from, from.label(), target),
      onTextLayout = onNameLayout,
    )
    ChangeArrow(stringResource(R.string.history_detail_edit_replaced_with))
    Text(
      change.to,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.nameLink(to, to.label(), target),
      onTextLayout = onNameLayout,
    )
  }
}

@Composable
private fun ChangeColumn(
  title: String,
  titleLink: NameLink,
  onNameLayout: ((TextLayoutResult) -> Unit)?,
  before: @Composable (Modifier) -> Unit,
  after: @Composable (Modifier) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
    // The title stays a touch-target button, but its text sits on the bottom edge of the target:
    // the visible gap to the chips stays one spacing token instead of growing by the centring
    // slack (#534). The text is its own node, so a layout test can read its bounds (#534).
    Box(
      Modifier.nameLink(
        titleLink,
        titleLink.label(),
        AppTheme.sizes.touchTarget,
        Alignment.Bottom,
      ),
    ) {
      Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(editTitleTag(titleLink.tag)),
        onTextLayout = onNameLayout,
      )
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      before(Modifier.testTag(editValueTag(titleLink.tag, EditNameSide.From)))
      ChangeArrow(stringResource(R.string.history_detail_edit_changed_to))
      after(Modifier.testTag(editValueTag(titleLink.tag, EditNameSide.To)))
    }
  }
}

@Composable
private fun ChangeArrow(description: String) {
  Icon(
    Icons.AutoMirrored.Filled.ArrowForward,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.clearAndSetSemantics { contentDescription = description },
  )
}

/** Container and content colours of one dose value in an edit row. */
internal data class DoseValueColors(val container: Color, val content: Color)

/**
 * The "was" value recedes into the island row (same surface, variant text); the "now" value gets a
 * tonal chip with full on-surface text.
 */
internal fun ColorScheme.doseValueColors(muted: Boolean): DoseValueColors =
  if (muted) {
    DoseValueColors(container = surfaceContainer, content = onSurfaceVariant)
  } else {
    DoseValueColors(container = surfaceContainerHighest, content = onSurface)
  }

@Composable
private fun ChangeDoseValue(part: DosePart?, muted: Boolean, modifier: Modifier = Modifier) {
  val (container, content) = MaterialTheme.colorScheme.doseValueColors(muted)
  if (part == null) {
    Surface(
      color = container,
      contentColor = content,
      shape = MaterialTheme.shapes.small,
      modifier = modifier,
    ) {
      Text(
        stringResource(R.string.history_detail_none),
        style = MaterialTheme.typography.labelLarge,
        modifier =
          Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
      )
    }
  } else {
    DoseChip(part, modifier = modifier, containerColor = container, contentColor = content)
  }
}

@Composable
private fun AddRemoveRow(
  name: String,
  icon: ImageVector,
  description: String,
  onNameLayout: ((TextLayoutResult) -> Unit)?,
  link: NameLink,
) {
  val nameModifier = Modifier.nameLink(link, link.label(), AppTheme.sizes.touchTarget)
  WordBreakAwareLayout(
    inline = { onTextLayout ->
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        // The full name wraps: a line cap would cut a long exercise name with no visible sign.
        Text(
          name,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f, fill = false).then(nameModifier),
          onTextLayout = onTextLayout,
        )
      }
    },
    stacked = {
      Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
          name,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = nameModifier,
          onTextLayout = onNameLayout,
        )
      }
    },
    inputs = arrayOf(name),
  )
}

@Composable
private fun dosePartFor(field: DoseField, value: Int?): DosePart? {
  if (value == null) return null
  val item =
    when (field) {
      DoseField.Sets -> doseItem(sets = value)
      DoseField.Reps -> doseItem(reps = value)
      DoseField.TimeSec -> doseItem(timeSec = value)
      DoseField.DistanceM -> doseItem(distanceM = value)
      DoseField.Calories -> doseItem(calories = value)
      DoseField.RestSec -> doseItem(restSec = value)
    }
  return doseParts(item).single()
}

@Composable
private fun loadPartFor(value: Load?): DosePart? = value?.let {
  doseParts(doseItem(load = it)).firstOrNull()
}

private fun doseItem(
  sets: Int? = null,
  reps: Int? = null,
  timeSec: Int? = null,
  distanceM: Int? = null,
  calories: Int? = null,
  restSec: Int? = null,
  load: Load? = null,
): Item =
  Item(
    exerciseId = null,
    newExercise = null,
    sets = sets,
    reps = reps,
    timeSec = timeSec,
    distanceM = distanceM,
    calories = calories,
    load = load,
    restSec = restSec,
    note = null,
  )

@Composable
private fun TimelineAnchor() {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
      Modifier.height(AppTheme.spacing.s)
        .width(AppTheme.spacing.xxs)
        .background(
          MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
    )
    ShapedIcon(
      Icons.Default.Edit,
      shape = MaterialShapes.Cookie9Sided,
      size = AppTheme.sizes.shapedIcon,
      containerColor = MaterialTheme.colorScheme.secondaryContainer,
      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
  }
}

/** Source label only; the coach feedback is a separate text node beside it. */
@Composable
private fun EditUi.sourceText(): String =
  if (source == EditSource.Manual) {
    stringResource(R.string.history_detail_edit_manual)
  } else {
    stringResource(R.string.history_detail_edit_coach)
  }

@Composable
private fun FeedbackIsland(effort: Int?, howItWent: String?, followUp: List<FollowUpTurn>) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(stringResource(R.string.history_detail_feedback))
    IslandGroup(null) {
      if (effort != null) {
        row("effort") {
          val description =
            stringResource(R.string.history_detail_effort_description, effort, EFFORT_MAX)
          IslandRow(
            stringResource(R.string.history_detail_effort),
            headlineStyle = MaterialTheme.typography.titleMedium,
            headlineModifier = Modifier.testTag(DETAIL_FEEDBACK_EFFORT_HEADLINE_TAG),
            leadingContent = {
              HistoryRowAnchor(AppIcons.LocalFireDepartment, DETAIL_FEEDBACK_EFFORT_ANCHOR_TAG)
            },
            avoidCrowdedTrailing = true,
            trailing = {
              DoseChip(
                DosePart(
                  effort.toString(),
                  stringResource(R.string.history_detail_effort_of, EFFORT_MAX),
                ),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
              )
            },
          )
        }
      }
      if (howItWent != null || followUp.isNotEmpty()) {
        row("how") {
          IslandRow(
            stringResource(R.string.history_detail_how_it_went),
            headlineStyle = MaterialTheme.typography.titleMedium,
            headlineModifier = Modifier.testTag(DETAIL_FEEDBACK_HOW_HEADLINE_TAG),
            leadingContent = {
              HistoryRowAnchor(Icons.Default.Edit, DETAIL_FEEDBACK_HOW_ANCHOR_TAG)
            },
            supporting = howItWent,
            supportingMaxLines = Int.MAX_VALUE,
            supportingContent =
              if (followUp.isEmpty()) {
                null
              } else {
                {
                  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
                    followUp.forEach { turn ->
                      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                        Text(
                          text = turn.question.breakableAfterHyphens(),
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                          text = turn.answer.breakableAfterHyphens(),
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              },
          )
        }
      }
    }
  }
}

@StringRes
private fun WorkoutStatus.labelRes(): Int =
  when (this) {
    WorkoutStatus.Generated -> R.string.history_status_generated
    WorkoutStatus.InProgress -> R.string.history_status_in_progress
    WorkoutStatus.Completed -> R.string.history_status_completed
    WorkoutStatus.Cancelled -> R.string.history_status_cancelled
  }

@StringRes
private fun BlockRating.labelRes(): Int =
  when (this) {
    BlockRating.Easy -> R.string.history_detail_rating_easy
    BlockRating.Ok -> R.string.history_detail_rating_ok
    BlockRating.Hard -> R.string.history_detail_rating_hard
  }

/** Synthetic card for the standalone host, previews and screenshots. */
internal val sampleDetailContent =
  HistoryDetailUiState.Content(
    id = "dec-28",
    title = SAMPLE_DETAIL_TITLE,
    date = LocalDate.of(2026, 12, 28),
    status = WorkoutStatus.Completed,
    durationMin = 54,
    tonnageKg = 830.0,
    rationale = "Push and pull in balance, with a short interval finisher before stretching.",
    checkin = CheckinUi(60, 3, listOf(BodyArea.Shoulders), "Rack was busy"),
    blocks =
      listOf(
        DetailBlockUi(
          BlockKind.Strength,
          BlockFormat.Sets,
          TimerSpec(null, null, null, null, null, null),
          listOf(
            DetailItemUi(
              "Back squat",
              planItem("squat", 5, 5),
              listOf(
                SetFact(60.0, 5, null),
                SetFact(60.0, 5, null),
                SetFact(57.5, 4, null),
              ),
            ),
            DetailItemUi("Push-up", planItem("pushup"), emptyList()),
          ),
          null,
          BlockRating.Hard,
          true,
        ),
        DetailBlockUi(
          BlockKind.Metcon,
          BlockFormat.Intervals,
          TimerSpec(null, null, null, 40, 20, 8),
          listOf(DetailItemUi("Burpee", planItem("burpee", null, null), emptyList())),
          MetconResult(1, 8, 96, null, cappedOut = false),
          BlockRating.Ok,
          true,
        ),
      ),
    edits =
      listOf(
        EditUi(
          LocalDateTime.of(2026, 12, 28, 9, 12),
          EditSource.Manual,
          null,
          listOf(
            EditChangeUi.ExerciseSwapped("Bench press", "Push-up"),
            EditChangeUi.DoseChanged("Push-up", DoseField.Sets, 3, 2),
          ),
        ),
        EditUi(
          LocalDateTime.of(2026, 12, 28, 9, 20),
          EditSource.AiFeedback,
          "Shoulder hurts",
          listOf(EditChangeUi.ItemRemoved("Overhead press")),
        ),
      ),
    effort = 7,
    howItWent = "Heavy squats, finisher felt fast.",
    place = PlaceLabel.DefaultPlace,
  )

internal fun cancelledDetailContent(): HistoryDetailUiState.Content =
  sampleDetailContent.copy(
    status = WorkoutStatus.Cancelled,
    durationMin = null,
    tonnageKg = null,
    checkin = null,
    blocks =
      sampleDetailContent.blocks.map {
        it.copy(
          items = it.items.map { item -> item.copy(sets = emptyList()) },
          metconResult = null,
          rating = null,
        )
      },
    edits = emptyList(),
    effort = null,
    howItWent = null,
  )

private fun planItem(id: String, sets: Int? = 3, reps: Int? = 8): Item =
  Item(id, null, sets, reps, null, null, null, null, null, null)

/** Synthetic run session: 1000 m planned and logged in 330 s, so pace reads 5 min 30 s per km. */
internal fun runDetailContent(): HistoryDetailUiState.Content =
  sampleDetailContent.copy(
    title = SAMPLE_RUN_TITLE,
    rationale = "",
    isRunSession = true,
    tonnageKg = null,
    checkin = null,
    blocks =
      listOf(
        DetailBlockUi(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          TimerSpec(null, null, null, null, null, null),
          listOf(
            DetailItemUi(
              SAMPLE_RUN_TITLE,
              Item(
                "outdoor_run",
                null,
                1,
                null,
                null,
                SAMPLE_RUN_DISTANCE_M,
                null,
                null,
                null,
                null,
              ),
              listOf(SetFact(null, null, SAMPLE_RUN_TIME_SEC, SAMPLE_RUN_DISTANCE_M.toDouble())),
            ),
          ),
          null,
          null,
          true,
        ),
      ),
    edits = emptyList(),
    effort = null,
    howItWent = null,
  )

@Preview(name = "History detail, completed, light")
@Composable
private fun DetailLightPreview() {
  AppTheme { Surface { HistoryDetailScreen(sampleDetailContent, {}) } }
}

@Preview(name = "History detail, completed, dark")
@Composable
private fun DetailDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface { HistoryDetailScreen(sampleDetailContent, {}) }
  }
}

@Preview(name = "History detail, cancelled")
@Composable
private fun DetailCancelledPreview() {
  AppTheme { Surface { HistoryDetailScreen(cancelledDetailContent(), {}) } }
}

@Preview(name = "History detail, run")
@Composable
private fun DetailRunPreview() {
  AppTheme { Surface { HistoryDetailScreen(runDetailContent(), {}) } }
}

@Preview(name = "History detail, delete confirmation, light")
@Composable
private fun DetailDeleteLightPreview() {
  AppTheme {
    Surface {
      HistoryDetailScreen(
        sampleDetailContent.copy(deleteConfirmation = true),
        {},
        onDeleteClick = {},
      )
    }
  }
}

@Preview(name = "History detail, delete confirmation, dark")
@Composable
private fun DetailDeleteDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface {
      HistoryDetailScreen(
        sampleDetailContent.copy(deleteConfirmation = true),
        {},
        onDeleteClick = {},
      )
    }
  }
}

@Preview(name = "History detail, delete failed")
@Composable
private fun DetailDeleteErrorPreview() {
  AppTheme {
    Surface {
      HistoryDetailScreen(
        sampleDetailContent.copy(deleteConfirmation = true, deleteError = true),
        {},
        onDeleteClick = {},
      )
    }
  }
}

@Preview(name = "History detail, loading")
@Composable
private fun DetailLoadingPreview() {
  AppTheme { Surface { HistoryDetailScreen(HistoryDetailUiState.Loading, {}) } }
}

@Preview(name = "History detail, not found")
@Composable
private fun DetailNotFoundPreview() {
  AppTheme { Surface { HistoryDetailScreen(HistoryDetailUiState.NotFound, {}) } }
}

@Preview(name = "History detail, error")
@Composable
private fun DetailErrorPreview() {
  AppTheme {
    Surface {
      HistoryDetailScreen(
        HistoryDetailUiState.Error(stringResource(R.string.history_detail_error_body)),
        {},
      )
    }
  }
}
