package com.nullnumber1.aifit.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.components.SquareIconButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.semantics.testTag
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.label.workoutTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val TAG = "NextWorkoutWidget"
private const val ROOT_TAG = "widget-root"
private const val TITLE_TAG = "widget-title"
private const val BLOCK_KIND_TAG = "block-kind-chip"
internal const val ACTION_TAG = "widget-action"
internal const val GENERATE_TAG = "generate-button"
private const val MAX_VISIBLE_BLOCK_KINDS = 3
private const val MAX_VISIBLE_BLOCK_KINDS_NARROW = 1

class NextWorkoutWidget : GlanceAppWidget() {

  override val sizeMode: SizeMode = SizeMode.Exact

  override val stateDefinition: GlanceStateDefinition<*> = WidgetRefreshDefinition

  /**
   * Glance does not call this again while a session runs, so the content follows [WidgetRefresh]
   * and loads the state itself. A newer request cancels the load of the previous one.
   *
   * Glance ends a session on time even when it has taken a request and not drawn it yet, and then
   * the request is gone. The end of the session cancels this function, so it asks again here.
   */
  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val frames = WidgetFrames(loadFrame(context))
    try {
      provideContent {
        val refresh = currentState<WidgetRefresh>()
        LaunchedEffect(refresh) { frames.follow(refresh) { loadFrame(context) } }
        val frame = frames.current
        key(frame) { WidgetContent(frame.state, frame.schemes) }
        SideEffect { frames.onDrawn(frame) }
      }
    } finally {
      if (frames.isBehind(WidgetRequests.latest)) {
        withContext(NonCancellable) { updateIfPinned(context, id) }
      }
    }
  }

  /** The session also ends when the widget is removed; then there is nothing to draw. */
  private suspend fun updateIfPinned(context: Context, id: GlanceId) {
    runCatching {
      if (id in GlanceAppWidgetManager(context).getGlanceIds(javaClass)) update(context, id)
    }
      .onFailure { Log.w(TAG, "Unable to repeat the widget update", it) }
  }
}

private val schemesCache = WidgetSchemesCache()

/** A failed load shows the empty state; the next update loads again. */
private suspend fun loadFrame(context: Context): WidgetFrame {
  // Read before the load: a request that arrives during it needs another frame.
  val request = WidgetRequests.latest
  val snapshot = runCatching {
    (context.applicationContext as WidgetDataSourceOwner).widgetDataSource.load()
  }
    .onFailure { error ->
      if (error is CancellationException) throw error
      Log.w(TAG, "Unable to load widget state", error)
    }
    .getOrDefault(WidgetSnapshot(WidgetState.NoNext(null)))
  val schemes = withContext(Dispatchers.Default) { schemesCache.get(context, snapshot.theme) }
  return WidgetFrame(snapshot.state, schemes, request)
}

/** Refreshes every pinned [NextWorkoutWidget] instance without leaking Glance onto `:app`. */
suspend fun updateAllNextWorkoutWidgets(context: Context) {
  WidgetRequests.register()
  NextWorkoutWidget().updateAll(context)
}

/**
 * Builds the app's launcher intent; the widget module does not depend on :app.
 *
 * Uses the resolved launcher component when installed and combines [Intent.FLAG_ACTIVITY_NEW_TASK],
 * [Intent.FLAG_ACTIVITY_CLEAR_TOP] and [Intent.FLAG_ACTIVITY_SINGLE_TOP] so extras reach
 * `onNewIntent` when the app is already running in the background.
 */
private fun launchIntent(context: Context): Intent =
  (context.packageManager.getLaunchIntentForPackage(context.packageName)
      ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER))
    .setPackage(context.packageName)
    .setFlags(
      Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_CLEAR_TOP or
        Intent.FLAG_ACTIVITY_SINGLE_TOP,
    )

internal fun openWorkoutIntent(context: Context, workoutId: String): Intent =
  launchIntent(context).putExtra(WidgetIntents.EXTRA_WORKOUT_ID, workoutId)

internal fun generateWorkoutIntent(context: Context): Intent =
  launchIntent(context).putExtra(WidgetIntents.EXTRA_GENERATE, true)

@Composable
internal fun WidgetContent(state: WidgetState, theme: WidgetTheme = WidgetTheme()) {
  WidgetContent(state, theme.colorSchemes(LocalContext.current))
}

@Composable
private fun WidgetContent(state: WidgetState, schemes: WidgetColorSchemes) {
  GlanceTheme(colors = schemes.glanceColors()) {
    val background = schemes.background()
    when (state) {
      is WidgetState.Next -> NextWorkoutContent(state, background)
      is WidgetState.NoNext -> NoNextWorkoutContent(state, background)
    }
  }
}

@Composable
internal fun NextWorkoutContent(state: WidgetState.Next, background: ColorProvider) {
  val context = LocalContext.current
  val size = LocalSize.current
  val narrow = size.width < wideChipWidth
  val chipFontSp = if (narrow) NARROW_CHIP_FONT_SP else CHIP_FONT_SP
  val title = workoutTitle(context.resources, state.title, state.isRunSession)
  val details = nextWorkoutDetails(context, state)
  val metrics =
    measureWidgetMetrics(
      context = context,
      title = title,
      chipLabel = context.getString(R.string.widget_block_warmup),
      detailSample = details.joinToString(" "),
      progressLabel = context.getString(R.string.widget_in_progress),
      chipFontSp = chipFontSp,
      actionSample =
        context.getString(
          if (state.inProgress) R.string.widget_action_continue else R.string.widget_action_start,
        ),
    )
  val actionHeight = actionHeightFor(size, metrics)
  val layout =
    layoutNextWorkout(
      size = size,
      metrics = metrics,
      wrappedTitleLines = wrapTitleLines(context, title, contentWidth(size)),
      details = details,
      hasChips = state.blockKinds.isNotEmpty(),
      inProgress = state.inProgress,
      chipRowHeight = chipRowHeight(metrics, narrow),
      detailTopPadding = DETAIL_TOP_PADDING_DP,
      actionHeight = actionHeight,
      detailWidthDp = { detailTextWidthDp(context, it) },
    )
  Column(
    modifier =
      GlanceModifier.fillMaxSize()
        .background(background)
        .padding(WIDGET_PADDING_DP.dp)
        .semantics { testTag = ROOT_TAG }
        .clickable(actionStartActivity(openWorkoutIntent(context, state.workoutId))),
    horizontalAlignment = Alignment.Horizontal.Start,
    verticalAlignment = Alignment.Vertical.Top,
  ) {
    Text(
      text = layout.title,
      maxLines = layout.titleLines,
      modifier =
        GlanceModifier.semantics {
          testTag = TITLE_TAG
          contentDescription = title
        },
      style =
        TextStyle(
          color = GlanceTheme.colors.onSurface,
          fontWeight = FontWeight.Bold,
          fontSize = TITLE_FONT_SP.sp,
        ),
    )
    if (layout.showChips) {
      BlockKindChips(state.blockKinds, chipFontSp, narrow, metrics.chip.charWidthDp)
    }
    if (layout.showProgress) {
      Text(
        text = context.getString(R.string.widget_in_progress),
        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = PROGRESS_FONT_SP.sp),
      )
    }
    if (layout.showAction) {
      Spacer(GlanceModifier.defaultWeight())
      if (layout.details.isNotEmpty()) WorkoutDetails(layout.details)
      Spacer(GlanceModifier.height(ACTION_GAP_DP.dp))
      WorkoutAction(state, showLabel = showActionLabel(size, metrics))
    } else if (layout.details.isNotEmpty()) {
      WorkoutDetails(layout.details)
    }
  }
}

@Composable
private fun WorkoutAction(state: WidgetState.Next, showLabel: Boolean) {
  val context = LocalContext.current
  ActionButton(
    label =
      context.getString(
        if (state.inProgress) R.string.widget_action_continue else R.string.widget_action_start,
      ),
    icon = R.drawable.widget_action_icon,
    onClick = actionStartActivity(openWorkoutIntent(context, state.workoutId)),
    showLabel = showLabel,
    tag = ACTION_TAG,
  )
}

/** The primary button of every widget state; without room for [label] only [icon] is drawn. */
@Composable
private fun ActionButton(
  label: String,
  @DrawableRes icon: Int,
  onClick: Action,
  showLabel: Boolean,
  tag: String,
  heightDp: Float = actionButtonHeight(showLabel),
) {
  val height = heightDp.dp
  if (showLabel) {
    FilledButton(
      text = label,
      onClick = onClick,
      modifier = GlanceModifier.fillMaxWidth().height(height).semantics { testTag = tag },
      icon = ImageProvider(icon),
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = GlanceTheme.colors.primary,
          contentColor = GlanceTheme.colors.onPrimary,
        ),
      maxLines = 1,
    )
  } else {
    SquareIconButton(
      imageProvider = ImageProvider(icon),
      contentDescription = label,
      onClick = onClick,
      modifier = GlanceModifier.size(height).semantics { testTag = tag },
      backgroundColor = GlanceTheme.colors.primary,
      contentColor = GlanceTheme.colors.onPrimary,
    )
  }
}

private fun nextWorkoutDetails(context: Context, state: WidgetState.Next): List<String> {
  val details = mutableListOf<String>()
  state.estimatedMinutes?.let { minutes ->
    details += context.getString(R.string.widget_planned_minutes, minutes)
  }
  if (state.exerciseCount > 0) {
    details +=
      context.resources.getQuantityString(
        R.plurals.widget_exercise_count,
        state.exerciseCount,
        state.exerciseCount,
      )
  }
  return details
}

/** Fills the free lower half of a tall cell with the plan details that fit whole. */
@Composable
private fun WorkoutDetails(details: List<String>) {
  Column(modifier = GlanceModifier.padding(top = DETAIL_TOP_PADDING_DP.dp)) {
    details.forEach { detail ->
      Text(
        text = detail,
        maxLines = 1,
        modifier = GlanceModifier.semantics { testTag = DETAIL_TAG },
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = DETAIL_FONT_SP.sp),
      )
    }
  }
}

@Composable
private fun BlockKindChips(
  kinds: List<BlockKind>,
  chipFontSp: Float,
  narrow: Boolean,
  chipCharWidthDp: Float,
) {
  val context = LocalContext.current
  val size = LocalSize.current
  val maxVisible = if (narrow) MAX_VISIBLE_BLOCK_KINDS_NARROW else MAX_VISIBLE_BLOCK_KINDS
  val budgetChars = charsPerLine(contentWidth(size), chipCharWidthDp)
  val (visible, _) = visibleKinds(kinds, maxVisible)
  val labels =
    fitChipLabels(
      labels = visible.map { blockLabel(context, it) },
      moreLabel = { hidden ->
        context.resources.getQuantityString(R.plurals.widget_more_blocks, hidden, hidden)
      },
      budgetChars = budgetChars,
      totalCount = kinds.size,
      gapChars = chipGapChars(CHIP_SPACING_DP, chipCharWidthDp),
    )
  Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
    labels.forEachIndexed { index, label ->
      // Padding of the chip lies inside its background, so the gap needs a view of its own.
      if (index > 0) Spacer(GlanceModifier.width(CHIP_SPACING_DP.dp))
      Box(
        modifier =
          GlanceModifier.background(GlanceTheme.colors.secondaryContainer)
            .cornerRadius(if (narrow) 4.dp else 8.dp)
            .semantics { testTag = BLOCK_KIND_TAG },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = label,
          modifier =
            GlanceModifier.padding(
              horizontal = if (narrow) 3.dp else 4.dp,
              vertical = if (narrow) 1.dp else 2.dp,
            ),
          style =
            TextStyle(
              color = GlanceTheme.colors.onSecondaryContainer,
              fontSize = chipFontSp.sp,
            ),
          maxLines = 1,
        )
      }
    }
  }
}

/** Splits block kinds into the chips to show and the number of hidden ones. */
internal fun visibleKinds(kinds: List<BlockKind>, maxChips: Int): Pair<List<BlockKind>, Int> {
  val visible = kinds.take(maxChips)
  return visible to (kinds.size - visible.size)
}

@Composable
internal fun NoNextWorkoutContent(state: WidgetState.NoNext, background: ColorProvider) {
  val context = LocalContext.current
  val size = LocalSize.current
  val status = lastWorkoutText(context, state.daysSinceLast)
  val label = context.getString(R.string.widget_generate)
  val showLabel = showGenerateLabel(context, size, label)
  // Generate is the only action here, so in a very small cell the text gives way, never the button.
  val room = contentHeight(size) - ACTION_GAP_DP
  val statusHeight = textHeightDp(context, status, STATUS_FONT_SP, contentWidth(size))
  val buttonHeight = generateButtonHeight(showLabel, statusHeight, room)
  val showStatus = statusHeight + buttonHeight <= room
  Column(
    modifier =
      GlanceModifier.fillMaxSize().background(background).padding(WIDGET_PADDING_DP.dp).semantics {
        testTag = ROOT_TAG
      },
    horizontalAlignment = Alignment.Horizontal.Start,
    verticalAlignment = Alignment.Vertical.CenterVertically,
  ) {
    if (showStatus) {
      Text(
        text = status,
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = STATUS_FONT_SP.sp),
      )
      Spacer(GlanceModifier.height(ACTION_GAP_DP.dp))
    }
    ActionButton(
      label = label,
      icon = R.drawable.widget_generate_icon,
      onClick = actionStartActivity(generateWorkoutIntent(context)),
      showLabel = showLabel,
      tag = GENERATE_TAG,
      heightDp = buttonHeight,
    )
  }
}

/** Where a workout has a button, Generate takes the same form; elsewhere its own width decides. */
private fun showGenerateLabel(context: Context, size: DpSize, label: String): Boolean =
  fitsActionLabel(
    size = size,
    fontSizeDp = measureTextMetrics(context, label, ACTION_FONT_SP, bold = true).fontSizeDp,
    labelWidthDp =
      if (hasActionSize(size)) widestActionLabelDp(context) else actionLabelWidthDp(context, label),
  )

private fun blockLabel(context: Context, kind: BlockKind): String =
  context.getString(
    when (kind) {
      BlockKind.Warmup -> R.string.widget_block_warmup
      BlockKind.Strength -> R.string.widget_block_strength
      BlockKind.Metcon -> R.string.widget_block_metcon
      BlockKind.Mobility -> R.string.widget_block_mobility
    },
  )

private fun lastWorkoutText(context: Context, days: Int?): String =
  when {
    days == null -> context.getString(R.string.widget_no_workouts_yet)
    days == 0 -> context.getString(R.string.widget_last_workout_today)
    else -> context.resources.getQuantityString(R.plurals.widget_last_workout_days_ago, days, days)
  }
