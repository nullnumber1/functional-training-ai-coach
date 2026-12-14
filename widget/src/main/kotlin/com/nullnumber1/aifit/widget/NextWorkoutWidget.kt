package com.nullnumber1.aifit.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.semantics.semantics
import androidx.glance.semantics.testTag
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.nullnumber1.aifit.core.model.BlockKind
import kotlinx.coroutines.CancellationException

private const val TAG = "NextWorkoutWidget"
private const val ROOT_TAG = "widget-root"
private const val TITLE_TAG = "widget-title"
private const val BLOCK_KIND_TAG = "block-kind-chip"
private const val PLANNED_MINUTES_TAG = "widget-planned-minutes"
private const val EXERCISE_COUNT_TAG = "widget-exercise-count"
private const val MAX_VISIBLE_BLOCK_KINDS = 3
private const val MAX_VISIBLE_BLOCK_KINDS_NARROW = 1
private const val SHORT_TITLE_LINES = 2
private const val TALL_TITLE_LINES = 4
private const val TITLE_CHAR_DP = 8.2f
private const val WIDGET_PADDING_DP = 8f
private const val CHIP_CHAR_DP = 7f
private const val NARROW_CHIP_CHAR_DP = 6f
private const val CHIP_OVERHEAD_CHARS = 2

private val tallWidgetHeight = 180.dp
private val narrowWidgetSize = DpSize(110.dp, 110.dp)
private val mediumWidgetSize = DpSize(150.dp, 110.dp)
private val wideWidgetSize = DpSize(250.dp, 110.dp)
private val narrowTallWidgetSize = DpSize(110.dp, tallWidgetHeight)
private val mediumTallWidgetSize = DpSize(150.dp, tallWidgetHeight)
private val wideTallWidgetSize = DpSize(250.dp, tallWidgetHeight)

/** Built from code points so no markup glyph is written into production sources. */
private val ellipsisGlyph = Char(0x2026).toString()
private val tripleDot = Char(0x2E).toString().repeat(3)

class NextWorkoutWidget : GlanceAppWidget() {

  override val sizeMode: SizeMode =
    SizeMode.Responsive(
      setOf(
        narrowWidgetSize,
        mediumWidgetSize,
        wideWidgetSize,
        narrowTallWidgetSize,
        mediumTallWidgetSize,
        wideTallWidgetSize,
      ),
    )

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val state = runCatching {
      (context.applicationContext as WidgetDataSourceOwner).widgetDataSource.load()
    }
      .onFailure { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "Unable to load widget state", error)
      }
      .getOrDefault(WidgetState.NoNext(null))
    provideContent { WidgetContent(state) }
  }
}

/** Refreshes every pinned [NextWorkoutWidget] instance without leaking Glance onto `:app`. */
suspend fun updateAllNextWorkoutWidgets(context: Context) {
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
internal fun WidgetContent(state: WidgetState) {
  GlanceTheme {
    when (state) {
      is WidgetState.Next -> NextWorkoutContent(state)
      is WidgetState.NoNext -> NoNextWorkoutContent(state)
    }
  }
}

/** Number of title lines that fit: short cells get two, cells of 180.dp and taller get four. */
internal fun titleMaxLines(height: Dp): Int =
  if (height < tallWidgetHeight) SHORT_TITLE_LINES else TALL_TITLE_LINES

/**
 * Characters that fit on one title line. The root column takes [WIDGET_PADDING_DP] on each side,
 * and bold scaled characters take proportionally more room. Below scale 1 the default applies.
 */
internal fun titleCharsPerLine(width: Dp, fontScale: Float): Int =
  ((width.value - 2 * WIDGET_PADDING_DP) / (TITLE_CHAR_DP * fontScale.coerceAtLeast(1f)))
    .toInt()
    .coerceAtLeast(1)

/**
 * Picks whole chip labels that fit in [budgetChars], each charged for its own padding. When at
 * least one label is hidden, the count label replaces the tail; trailing visible labels are dropped
 * until the count label fits. The first visible label is never dropped: if the count cannot fit
 * next to it, the count is omitted instead. No returned label is ever cut. [totalCount] is the
 * number of blocks, which may exceed [labels] when only a few kinds are shown.
 */
internal fun fitChipLabels(
  labels: List<String>,
  moreLabel: (hidden: Int) -> String,
  budgetChars: Int,
  totalCount: Int = labels.size,
): List<String> {
  var used = 0
  var visible = 0
  while (visible < labels.size) {
    val cost = labels[visible].length + CHIP_OVERHEAD_CHARS
    if (used + cost > budgetChars) break
    used += cost
    visible++
  }
  if (visible == totalCount) return labels.take(visible)
  var hidden = totalCount - visible
  var more = moreLabel(hidden)
  var moreCost = more.length + CHIP_OVERHEAD_CHARS
  while (visible > 1 && used + moreCost > budgetChars) {
    used -= labels[visible - 1].length + CHIP_OVERHEAD_CHARS
    visible--
    hidden = totalCount - visible
    more = moreLabel(hidden)
    moreCost = more.length + CHIP_OVERHEAD_CHARS
  }
  return if (used + moreCost <= budgetChars) labels.take(visible) + more else labels.take(visible)
}

/**
 * Wraps a title greedily into at most [maxLines] lines of [charsPerLine] characters, the way a text
 * view breaks words: a word joins the current line only if it fits together with the separator. A
 * word wider than a line keeps its own line whole instead of being cut. Wrapping stops at the first
 * word that cannot be placed, so the result stays a contiguous prefix of the title. The kept lines
 * are joined with spaces, so no substitute glyph or line break is introduced.
 */
internal fun wrapTitle(title: String, charsPerLine: Int, maxLines: Int): String {
  if (charsPerLine <= 0 || maxLines <= 0) return ""
  val clean = title.replace(ellipsisGlyph, "").replace(tripleDot, "")
  val words = clean.split(' ').filter { it.isNotEmpty() }
  val lines = mutableListOf<String>()
  var index = 0
  var canPlace = true
  while (index < words.size && canPlace) {
    val word = words[index]
    when {
      word.length > charsPerLine -> {
        canPlace = lines.size < maxLines
        if (canPlace) lines.add(word)
      }
      lines.isEmpty() -> lines.add(word)
      lines.last().length + 1 + word.length <= charsPerLine ->
        lines[lines.lastIndex] = "${lines.last()} $word"
      lines.size < maxLines -> lines.add(word)
      else -> canPlace = false
    }
    index++
  }
  return lines.joinToString(" ")
}

@Composable
internal fun NextWorkoutContent(state: WidgetState.Next) {
  val context = LocalContext.current
  val size = LocalSize.current
  val lines = titleMaxLines(size.height)
  val fontScale = context.resources.configuration.fontScale
  Column(
    modifier =
      GlanceModifier.fillMaxSize()
        .background(GlanceTheme.colors.widgetBackground)
        .padding(WIDGET_PADDING_DP.dp)
        .semantics { testTag = ROOT_TAG }
        .clickable(actionStartActivity(openWorkoutIntent(context, state.workoutId))),
    horizontalAlignment = Alignment.Horizontal.Start,
    verticalAlignment = Alignment.Vertical.Top,
  ) {
    Text(
      text = wrapTitle(state.title, titleCharsPerLine(size.width, fontScale), lines),
      maxLines = lines,
      modifier = GlanceModifier.semantics { testTag = TITLE_TAG },
      style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold),
    )
    BlockKindChips(state.blockKinds)
    val hasDetails = state.estimatedMinutes != null || state.exerciseCount > 0
    if (size.height >= tallWidgetHeight && hasDetails) {
      WorkoutDetails(state)
    }
    if (state.inProgress) {
      Text(
        text = context.getString(R.string.widget_in_progress),
        style = TextStyle(color = GlanceTheme.colors.primary),
      )
    }
  }
}

/** Fills the free lower half of a tall cell with the next workout's plan details. */
@Composable
private fun WorkoutDetails(state: WidgetState.Next) {
  val context = LocalContext.current
  Column(modifier = GlanceModifier.padding(top = 4.dp)) {
    state.estimatedMinutes?.let { minutes ->
      Text(
        text = context.getString(R.string.widget_planned_minutes, minutes),
        modifier = GlanceModifier.semantics { testTag = PLANNED_MINUTES_TAG },
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp),
      )
    }
    if (state.exerciseCount > 0) {
      Text(
        text =
          context.resources.getQuantityString(
            R.plurals.widget_exercise_count,
            state.exerciseCount,
            state.exerciseCount,
          ),
        modifier = GlanceModifier.semantics { testTag = EXERCISE_COUNT_TAG },
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp),
      )
    }
  }
}

@Composable
private fun BlockKindChips(kinds: List<BlockKind>) {
  val context = LocalContext.current
  val size = LocalSize.current
  val narrow = size.width < wideWidgetSize.width
  val maxVisible = if (narrow) MAX_VISIBLE_BLOCK_KINDS_NARROW else MAX_VISIBLE_BLOCK_KINDS
  val fontScale = context.resources.configuration.fontScale
  val chipCharDp = if (narrow) NARROW_CHIP_CHAR_DP else CHIP_CHAR_DP
  val budgetChars =
    ((size.width.value - 2 * WIDGET_PADDING_DP) / (chipCharDp * fontScale.coerceAtLeast(1f)))
      .toInt()
  val (visible, _) = visibleKinds(kinds, maxVisible)
  val labels =
    fitChipLabels(
      labels = visible.map { blockLabel(context, it) },
      moreLabel = { hidden ->
        context.resources.getQuantityString(R.plurals.widget_more_blocks, hidden, hidden)
      },
      budgetChars = budgetChars,
      totalCount = kinds.size,
    )
  Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
    labels.forEach { label ->
      Box(
        modifier =
          GlanceModifier.padding(end = 2.dp)
            .background(GlanceTheme.colors.secondaryContainer)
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
              fontSize = if (narrow) 11.sp else 13.sp,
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
internal fun NoNextWorkoutContent(state: WidgetState.NoNext) {
  val context = LocalContext.current
  Column(
    modifier =
      GlanceModifier.fillMaxSize()
        .background(GlanceTheme.colors.widgetBackground)
        .padding(8.dp)
        .semantics { testTag = ROOT_TAG },
    horizontalAlignment = Alignment.Horizontal.Start,
    verticalAlignment = Alignment.Vertical.CenterVertically,
  ) {
    Text(
      text = lastWorkoutText(context, state.daysSinceLast),
      style = TextStyle(color = GlanceTheme.colors.onSurface),
    )
    Button(
      text = context.getString(R.string.widget_generate),
      onClick = actionStartActivity(generateWorkoutIntent(context)),
      modifier = GlanceModifier.semantics { testTag = "generate-button" },
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = GlanceTheme.colors.primary,
          contentColor = GlanceTheme.colors.onPrimary,
        ),
    )
  }
}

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
