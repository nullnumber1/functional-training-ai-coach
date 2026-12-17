package com.nullnumber1.aifit.features.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.BlockKindIcon
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MAX_EFFORT
import kotlin.math.roundToInt

/** No-op callbacks keep the standalone preview and the legacy screen unchanged. */
private val noDebriefCallbacks =
  DebriefCallbacks(
    onContinue = {},
    onAnswer = {},
    onSend = {},
    onEnough = {},
    onKgChanged = { _, _ -> },
    onRowEdited = { _, _ -> },
    onRetry = {},
    onSaveWithoutDetails = {},
    onSave = {},
    onDictate = {},
  )

/** Entry point used by navigation: shows the default state until a host supplies callbacks. */
@Composable
fun SummaryScreen(modifier: Modifier = Modifier) {
  SummaryScreen(
    state = SummaryUiState(workoutTitle = stringResource(R.string.summary_workout_title)),
    onEffort = {},
    onBlockRating = { _, _ -> },
    onHowItWent = {},
    onDictate = {},
    onSave = {},
    modifier = modifier,
  )
}

/** Stateless summary screen; the host owns [state] and reacts to the callbacks. */
@Composable
fun SummaryScreen(
  state: SummaryUiState,
  onEffort: (Int) -> Unit,
  onBlockRating: (Int, BlockRating?) -> Unit,
  onHowItWent: (String) -> Unit,
  onDictate: () -> Unit,
  onSave: () -> Unit,
  modifier: Modifier = Modifier,
  dictationButton: DictationButtonState = DictationButtonState.Idle,
  modelDownloadMb: Pair<Int, Int>? = null,
  /** Null keeps the legacy summary; a non-null phase enables the voice debrief (F19). */
  debrief: DebriefUiState? = null,
  debriefCallbacks: DebriefCallbacks = noDebriefCallbacks,
  /** Catalog text of both languages, used to resolve review titles in the current locale. */
  reviewNames: Map<String, ExerciseText> = emptyMap(),
) {
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  val scrollState = rememberScrollState()
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  TonalBackground(
    modifier = modifier.fillMaxSize(),
    onGeometry = { backgroundGeometry = it },
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
    ) {
      Column(
        modifier =
          // The fade wraps the scroll, not its content: its bounds must be the viewport,
          // otherwise the gradient lands below the visible edge.
          Modifier.weight(1f)
            .fillMaxWidth()
            .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
            .fadeOverflowToBackground(
              scrollState.canScrollForward,
              backgroundPainter,
              backgroundGeometry.size,
              viewportOrigin - backgroundGeometry.origin,
            )
            .verticalScroll(scrollState)
            .testTag(SummaryTags.SCROLL),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
      ) {
        Text(
          text = state.workoutTitle,
          style = MaterialTheme.typography.displaySmall,
          modifier = Modifier.semantics { heading() },
        )
        EffortField(effort = state.effort, onEffort = onEffort, modifier = Modifier.entrance(0))
        if (state.blocks.isNotEmpty()) {
          BlocksField(
            blocks = state.blocks,
            onBlockRating = onBlockRating,
            modifier = Modifier.entrance(1),
          )
        }
        HowItWentField(
          value = state.howItWent,
          onChange = onHowItWent,
          onDictate = onDictate,
          dictationButton = dictationButton,
          modelDownloadMb = modelDownloadMb,
          modifier = Modifier.entrance(if (state.blocks.isEmpty()) 1 else 2),
        )
        if (debrief != null) {
          DebriefSection(
            phase = debrief,
            callbacks = debriefCallbacks,
            dictationButton = dictationButton,
            modelDownloadMb = modelDownloadMb,
            reviewNames = reviewNames,
          )
        }
      }
      val bottomAction: (() -> Unit)? =
        when (debrief) {
          null -> onSave
          DebriefUiState.Idle -> debriefCallbacks.onContinue
          is DebriefUiState.Review -> debriefCallbacks.onSave
          else -> null
        }
      if (bottomAction != null) {
        Button(
          onClick = bottomAction,
          enabled = state.canSave,
          shape = MaterialTheme.shapes.extraLarge,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = AppTheme.sizes.primaryAction)
              .testTag(SummaryTags.PINNED),
        ) {
          Icon(imageVector = Icons.Default.Check, contentDescription = null)
          Spacer(Modifier.width(AppTheme.spacing.s))
          Text(
            text =
              stringResource(
                if (debrief == null || debrief is DebriefUiState.Review) {
                  R.string.summary_save
                } else {
                  R.string.summary_debrief_continue
                },
              ),
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}

/** One summary island: a tonal surface with an anchor, a section header and a group of controls. */
@Composable
private fun SummarySection(
  title: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  count: Int? = null,
  content: @Composable () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.large,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ShapedIcon(icon)
        SectionHeader(
          title = title,
          count = count,
          modifier = Modifier.weight(1f, fill = false),
        )
      }
      content()
    }
  }
}

@Composable
private fun EffortField(
  effort: Int?,
  onEffort: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  SummarySection(
    title = stringResource(R.string.summary_effort_label),
    icon = AppIcons.Bolt,
    modifier = modifier,
  ) {
    if (effort == null) {
      StatusBadge(stringResource(R.string.summary_effort_unset), BadgeTone.Secondary)
    } else {
      // One spoken phrase; the number keeps its tabular figures, the scale stays a normal word.
      val effortDescription = stringResource(R.string.summary_effort_value, effort, MAX_EFFORT)
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        modifier = Modifier.clearAndSetSemantics { contentDescription = effortDescription },
      ) {
        Text(
          text = effort.toString(),
          style = AppTheme.numerals.stat,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.alignByBaseline(),
        )
        Text(
          text = stringResource(R.string.summary_effort_scale, MAX_EFFORT),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.alignByBaseline(),
        )
      }
    }
    val sliderValue = (effort ?: 0).toFloat()
    val sliderState =
      rememberSliderState(
        value = sliderValue,
        steps = MAX_EFFORT - 1,
        trackRange = 0f..MAX_EFFORT.toFloat(),
      )
    LaunchedEffect(sliderValue) { sliderState.value = sliderValue }
    Slider(
      state = sliderState,
      onValueChange = { value ->
        sliderState.value = value
        onEffort(value.roundToInt())
      },
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun BlocksField(
  blocks: List<BlockSummary>,
  onBlockRating: (Int, BlockRating?) -> Unit,
  modifier: Modifier = Modifier,
) {
  SummarySection(
    title = stringResource(R.string.summary_blocks_label),
    icon = AppIcons.Stopwatch,
    count = blocks.size,
    modifier = modifier,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
      blocks.forEachIndexed { index, block ->
        BlockRatingField(index = index, block = block, onBlockRating = onBlockRating)
      }
    }
  }
}

@Composable
private fun BlockRatingField(
  index: Int,
  block: BlockSummary,
  onBlockRating: (Int, BlockRating?) -> Unit,
) {
  val labels =
    mapOf(
      BlockRating.Easy to stringResource(R.string.summary_rating_easy),
      BlockRating.Ok to stringResource(R.string.summary_rating_ok),
      BlockRating.Hard to stringResource(R.string.summary_rating_hard),
    )
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      block.kind?.let {
        BlockKindIcon(it, modifier = Modifier.testTag(SummaryTags.blockIcon(index)))
      }
      Text(
        text = block.title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f, fill = false),
      )
    }
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      if (ratingChoicesFit(labels, block.rating, maxWidth, density, measurer, style)) {
        ChoiceButtonGroup(
          options = labels.keys.toList(),
          selected = block.rating,
          optionLabel = { labels.getValue(it) },
          onSelect = { onBlockRating(index, it) },
          onDeselect = { onBlockRating(index, null) },
          // The island is surfaceContainer; unselected segments must stay one step above it.
          unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
      } else {
        // A long single-word label cannot wrap inside the connected group: stack the choices so
        // every word keeps one line at a large font in a narrow window.
        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs)) {
          labels.forEach { (rating, label) ->
            val checked = block.rating == rating
            FilledTonalToggleButton(
              checked = checked,
              onCheckedChange = { selected ->
                onBlockRating(index, if (selected) rating else null)
              },
              colors =
                FilledTonalToggleButtonDefaults.colors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                  contentColor = MaterialTheme.colorScheme.onSurface,
                  checkedContainerColor = MaterialTheme.colorScheme.primary,
                  checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              // Match the connected group's padding and leave room for a double-size label.
              contentPadding =
                PaddingValues(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = AppTheme.sizes.touchTarget + AppTheme.spacing.xs)
                  .semantics {
                    role = Role.RadioButton
                    this@semantics.selected = checked
                  },
            ) {
              if (checked) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = null,
                  modifier = Modifier.size(AppTheme.sizes.choiceCheck),
                )
                Spacer(Modifier.width(AppTheme.spacing.xxs))
              }
              Text(text = label, style = style)
            }
          }
        }
      }
    }
  }
}

/**
 * Whether every rating label keeps one line in the connected group. Mirrors the measurement
 * [ChoiceButtonGroup] uses so the stacked fallback appears exactly when the inline group would clip
 * or move a choice into its overflow menu.
 */
private fun ratingChoicesFit(
  labels: Map<BlockRating, String>,
  selected: BlockRating?,
  maxWidth: Dp,
  density: Density,
  measurer: TextMeasurer,
  style: TextStyle,
): Boolean {
  val check = if (selected != null) AppTheme.sizes.choiceCheck + AppTheme.spacing.xxs else 0.dp
  val gaps = ButtonGroupDefaults.ConnectedSpaceBetween * (labels.size - 1).coerceAtLeast(0)
  val widths =
    labels.values.map { label ->
      with(density) { measurer.measure(label, style).size.width.toDp() } +
        AppTheme.spacing.s * 2 +
        check
    }
  return widths.fold(0.dp) { sum, width -> sum + width } + gaps <= maxWidth
}

@Composable
private fun HowItWentField(
  value: String,
  onChange: (String) -> Unit,
  onDictate: () -> Unit,
  dictationButton: DictationButtonState,
  modelDownloadMb: Pair<Int, Int>?,
  modifier: Modifier = Modifier,
) {
  SummarySection(
    title = stringResource(R.string.summary_note_section),
    icon = Icons.Default.Edit,
    modifier = modifier,
  ) {
    OutlinedTextField(
      value = value,
      onValueChange = onChange,
      label = { Text(text = stringResource(R.string.summary_how_it_went)) },
      trailingIcon = { DictationButton(state = dictationButton, onClick = onDictate) },
      supportingText = {
        Column {
          Text(
            text =
              pluralStringResource(
                R.plurals.summary_how_it_went_length,
                value.length,
                value.length,
                FREE_TEXT_MAX_LENGTH,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          modelDownloadMb?.let { (downloaded, total) ->
            Text(
              text =
                stringResource(
                  R.string.summary_model_download_progress,
                  downloaded,
                  total,
                ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      },
      minLines = 3,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun filledPreviewState(): SummaryUiState =
  SummaryUiState(
    workoutTitle = stringResource(R.string.summary_preview_workout),
    blocks =
      listOf(
        BlockSummary(
          stringResource(R.string.summary_preview_block_warmup),
          BlockRating.Easy,
          BlockKind.Warmup,
        ),
        BlockSummary(
          stringResource(R.string.summary_preview_block_strength),
          BlockRating.Hard,
          BlockKind.Strength,
        ),
      ),
    effort = 8,
    howItWent = stringResource(R.string.summary_preview_note),
  )

@Preview
@Composable
private fun SummaryScreenPreview() {
  AppTheme { Surface { SummaryScreen() } }
}

@Preview
@Composable
private fun FilledSummaryScreenPreview() {
  AppTheme {
    Surface {
      SummaryScreen(
        state = filledPreviewState(),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = {},
        onDictate = {},
        onSave = {},
      )
    }
  }
}
