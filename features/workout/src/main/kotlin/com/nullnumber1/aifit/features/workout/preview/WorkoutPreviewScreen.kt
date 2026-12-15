package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.BlockHeaderState
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatTileFlowRow
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.workoutStatParts
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.timerParts
import com.nullnumber1.aifit.core.ui.motion.flexibleTitlePlacement
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.motion.twoRowsTitleEndInset
import com.nullnumber1.aifit.core.ui.motion.workoutTitleKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import kotlin.time.TimeSource

/** Test hooks for the two title rows of the collapsing header. */
internal const val PREVIEW_TITLE_EXPANDED = "preview_title_expanded"
internal const val PREVIEW_TITLE_COLLAPSED = "preview_title_collapsed"
internal const val PREVIEW_CONTENT_COLUMN_TAG = "preview_content_column"
private const val PREVIEW_PLAN_TITLE = "Full body strength"

/**
 * Stateless F4/F6 preview: rationale, blocks and the rework field. The host owns the state and
 * turns every callback into an event.
 */
@Composable
fun WorkoutPreviewScreen(
  state: PreviewUiState,
  onBack: () -> Unit,
  onStart: () -> Unit,
  onItemClick: (block: Int, item: Int) -> Unit,
  onTimerClick: (block: Int) -> Unit,
  onAddItem: (block: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
  onFeedbackChange: (String) -> Unit,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  modifier: Modifier = Modifier,
  onDictate: () -> Unit = {},
  workoutId: String = "",
  timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
  onCancelRework: (() -> Unit)? = null,
) {
  TonalBackground(modifier = modifier.fillMaxSize()) {
    when (state) {
      PreviewUiState.Loading -> LoadingBody()
      PreviewUiState.NotFound -> NotFoundBody()
      is PreviewUiState.Content ->
        ContentBody(
          state,
          onBack,
          onStart,
          onItemClick,
          onTimerClick,
          onAddItem,
          onConfirmSuggestion,
          onFeedbackChange,
          onRework,
          onDismissConfirmError,
          onDictate,
          workoutId,
          timeSource,
          onCancelRework,
        )
    }
  }
}

@Composable
private fun LoadingBody() {
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
}

@Composable
private fun NotFoundBody() {
  EmptyState(
    title = stringResource(R.string.preview_not_found_title),
    body = stringResource(R.string.preview_not_found_body),
    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
  )
}

@Composable
private fun ContentBody(
  state: PreviewUiState.Content,
  onBack: () -> Unit,
  onStart: () -> Unit,
  onItemClick: (block: Int, item: Int) -> Unit,
  onTimerClick: (block: Int) -> Unit,
  onAddItem: (block: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
  onFeedbackChange: (String) -> Unit,
  onRework: () -> Unit,
  onDismissConfirmError: () -> Unit,
  onDictate: () -> Unit,
  workoutId: String,
  timeSource: TimeSource.WithComparableMarks,
  onCancelRework: (() -> Unit)?,
) {
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  val (titleBottomPadding, titleRowHeight) =
    with(LocalDensity.current) {
      (AppTheme.spacing.l + AppTheme.spacing.m).roundToPx() to
        (TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight -
            TopAppBarDefaults.LargeAppBarCollapsedHeight)
          .roundToPx()
    }
  val titleEndInset =
    with(LocalDensity.current) { (AppTheme.spacing.l - AppTheme.spacing.s).roundToPx() }
  Column(Modifier.fillMaxSize()) {
    // LargeFlexibleTopAppBar composes its title slot twice (expanded and collapsed rows), so a
    // shared key on both would never let the nav settle. Keep it on the expanded row only.
    TwoRowsTopAppBar(
      title = { expanded ->
        val placement =
          if (expanded) {
            Modifier.twoRowsTitleEndInset(titleEndInset)
              .flexibleTitlePlacement(titleBottomPadding, titleRowHeight)
          } else {
            Modifier
          }
        Text(
          text = state.title,
          style =
            if (expanded) MaterialTheme.typography.displaySmall
            else MaterialTheme.typography.titleLarge,
          modifier =
            placement
              .testTag(if (expanded) PREVIEW_TITLE_EXPANDED else PREVIEW_TITLE_COLLAPSED)
              .then(
                if (expanded) Modifier.sharedTitle(workoutTitleKey(workoutId)) else Modifier,
              ),
        )
      },
      navigationIcon = {
        IconButton(onClick = onBack) {
          Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.preview_back),
          )
        }
      },
      collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
      expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight,
      colors =
        TopAppBarDefaults.topAppBarColors(
          containerColor = Color.Transparent,
          scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
      scrollBehavior = scrollBehavior,
    )
    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .nestedScroll(scrollBehavior.nestedScrollConnection)
          .verticalScroll(rememberScrollState())
          .padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
    ) {
      StatTileFlowRow(
        workoutStatParts(
          minutes = state.estimatedMinutes,
          blocks = state.blocks.size,
          exercises = state.blocks.sumOf { it.items.size },
        ),
        modifier = Modifier.fillMaxWidth().entrance(0).testTag(PREVIEW_CONTENT_COLUMN_TAG),
      )
      CoachNote(state.rationale, Modifier.entrance(1))
      // Presentation-only highlight of the next editable block: a locked block has recorded
      // facts (F6, D19) and is frozen, so it is never the one offered for editing here. The run has
      // not started, so this block is "up next", not the current block of a live workout.
      val currentIndex = state.blocks.indexOfFirst { !it.completed && !it.locked }
      state.blocks.forEachIndexed { index, block ->
        BlockIsland(
          block,
          currentIndex,
          onItemClick,
          onTimerClick,
          onAddItem,
          onConfirmSuggestion,
          modifier = Modifier.entrance(index + 2),
        )
      }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
      Column(
        Modifier.fillMaxWidth()
          .windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
          ),
      ) {
        FeedbackBar(
          feedback = state.feedback,
          reworking = state.reworking,
          error = state.reworkError,
          confirmError = state.confirmError,
          onFeedbackChange = onFeedbackChange,
          onRework = onRework,
          onDismissConfirmError = onDismissConfirmError,
          onCancel = onCancelRework,
          onDictate = onDictate,
          dictationButton = state.dictationButton,
          modelDownloadMb = state.modelDownloadMb,
          timeSource = timeSource,
          modifier =
            Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
        )
        Button(
          onClick = onStart,
          modifier =
            Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
              .fillMaxWidth()
              .heightIn(min = AppTheme.sizes.primaryAction),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null)
          Spacer(Modifier.width(AppTheme.spacing.s))
          Text(
            stringResource(R.string.preview_start_workout),
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}

@Composable
private fun CoachNote(rationale: String, modifier: Modifier = Modifier) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
    ) {
      ShapedIcon(
        icon = Icons.Default.Person,
        shape = MaterialShapes.Cookie9Sided,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      )
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(
          text = stringResource(R.string.preview_coach_note),
          style = MaterialTheme.typography.titleMedium,
        )
        Text(text = rationale, style = MaterialTheme.typography.bodyLarge)
      }
    }
  }
}

@Composable
private fun TimerSegment(onClick: (() -> Unit)?) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        AppIcons.Stopwatch,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = stringResource(R.string.preview_timer),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f),
      )
      Icon(
        Icons.Default.Edit,
        contentDescription = stringResource(R.string.preview_edit_timer),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun BlockIsland(
  block: BlockUi,
  currentIndex: Int,
  onItemClick: (block: Int, item: Int) -> Unit,
  onTimerClick: (block: Int) -> Unit,
  onAddItem: (block: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val timer = timerParts(block.format, block.timer)
  val state =
    when {
      block.completed -> BlockHeaderState.Completed
      block.locked -> BlockHeaderState.Locked
      block.index == currentIndex -> BlockHeaderState.UpNext
      else -> BlockHeaderState.Upcoming
    }
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    BlockHeader(
      kind = block.kind,
      format = block.format,
      timerParts = timer,
      state = state,
    )
    IslandGroup(title = null) {
      if (timer.isNotEmpty()) {
        row("timer:${block.index}") {
          TimerSegment(
            onClick =
              if (block.locked) null
              else {
                { onTimerClick(block.index) }
              },
          )
        }
      }
      block.items.forEach { item ->
        row("item:${block.index}:${item.index}") {
          ItemLine(block, item, onItemClick, onConfirmSuggestion)
        }
      }
      row("add:${block.index}") {
        val addDescription =
          stringResource(R.string.preview_add_exercise_description, block.index + 1)
        IslandRow(
          headline = stringResource(R.string.preview_add_exercise),
          modifier = Modifier.semantics { contentDescription = addDescription },
          leading = Icons.Default.Add,
          onClick =
            if (block.locked) null
            else {
              { onAddItem(block.index) }
            },
        )
      }
    }
  }
}

@Composable
private fun ItemLine(
  block: BlockUi,
  item: ItemUi,
  onItemClick: (block: Int, item: Int) -> Unit,
  onConfirmSuggestion: (block: Int, item: Int) -> Unit,
) {
  val dose = doseParts(item.item)
  IslandRow(
    headline = item.name,
    headlineStyle = MaterialTheme.typography.titleMedium,
    supporting = if (item.suggestion) stringResource(R.string.preview_suggested_by_coach) else null,
    supportingContent =
      if (dose.isEmpty() && item.nameEnglish == null && !item.suggestion) null
      else {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            if (item.nameEnglish != null) {
              Text(
                item.nameEnglish.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            if (dose.isNotEmpty()) DoseChipRow(dose)
            // The action owns its line: a trailing button took half the row at normal font and
            // squeezed the name into mid-word breaks at double font (audit of 11 December).
            if (item.suggestion) {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                  onClick = { onConfirmSuggestion(block.index, item.index) },
                  enabled = !block.locked,
                  modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
                ) {
                  Text(stringResource(R.string.preview_add_to_catalog))
                }
              }
            }
          }
        }
      },
    onClick =
      if (block.locked) null
      else {
        { onItemClick(block.index, item.index) }
      },
  )
}

private fun planItem(exerciseId: String? = null, suggested: String? = null) =
  Item(
    exerciseId = exerciseId,
    newExercise =
      suggested?.let {
        NewExercise(it, MovementPattern.Core, emptyList(), "Bodyweight movement")
      },
    sets = 3,
    reps = 8,
    timeSec = null,
    distanceM = null,
    calories = null,
    load = null,
    restSec = null,
    note = null,
  )

private val previewPlan =
  WorkoutPlan(
    title = PREVIEW_PLAN_TITLE,
    rationale = "Push and pull in balance, with a short interval finisher.",
    estimatedMinutes = 45,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Warmup,
          format = BlockFormat.Flow,
          timer = TimerSpec(null, null, null, null, null, null),
          items = listOf(planItem("cat_cow"), planItem(suggested = "Bird dog")),
          note = null,
        ),
      ),
  )

@Preview
@Composable
private fun WorkoutPreviewScreenPreview() {
  val blocks = PlanUiMapper.map(previewPlan, mapOf("cat_cow" to "Cat cow"), emptySet(), emptySet())
  AppTheme {
    Surface {
      WorkoutPreviewScreen(
        PreviewUiState.Content(
          title = previewPlan.title,
          rationale = previewPlan.rationale,
          estimatedMinutes = previewPlan.estimatedMinutes,
          blocks = blocks,
          feedback = "",
          reworking = false,
          reworkError = null,
        ),
        {},
        {},
        { _, _ -> },
        {},
        {},
        { _, _ -> },
        {},
        {},
        {},
      )
    }
  }
}
