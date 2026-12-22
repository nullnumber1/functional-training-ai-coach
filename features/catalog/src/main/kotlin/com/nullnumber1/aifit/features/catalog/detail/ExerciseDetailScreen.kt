package com.nullnumber1.aifit.features.catalog.detail

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.AssetImage
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.HeroCard
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatTile
import com.nullnumber1.aifit.core.ui.component.StatTileRow
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.component.chart.LineChart
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowHeadline
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.formatValueWithUnit
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.label.rememberAppDateFormatter
import com.nullnumber1.aifit.core.ui.label.runFactParts
import com.nullnumber1.aifit.core.ui.label.setFactParts
import com.nullnumber1.aifit.core.ui.label.workoutTitle
import com.nullnumber1.aifit.core.ui.motion.TwoRowsTopBarSettle
import com.nullnumber1.aifit.core.ui.motion.exerciseTitleKey
import com.nullnumber1.aifit.core.ui.motion.flexibleTitlePlacement
import com.nullnumber1.aifit.core.ui.motion.rememberTwoRowsTopBar
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.motion.twoRowsTitleEndInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.R
import java.time.LocalDate
import java.util.Locale
import kotlin.math.ceil

private const val IMAGE_WIDTH_TOKENS = 2
private const val LARGE_FONT_SCALE = 1.5f
private const val REGULAR_TITLE_MAX_LINES = 4
private const val LARGE_TITLE_MAX_LINES = 6

/**
 * The expanded title wraps whole words in [REGULAR_TITLE_MAX_LINES] lines at normal text size and
 * grows with the font size up to [LARGE_TITLE_MAX_LINES], reached at 1.3x. This covers the longest
 * localized name on a 360 dp window at every accessibility size; beyond the limit the fade is a
 * guard, not the normal way to read the name. The collapsed row cuts a single line at the reading
 * edge: it never wraps, so the rest of the name is dropped beside the End fade instead of below it.
 */
internal fun expandedTitleMaxLines(fontScale: Float): Int =
  ceil(REGULAR_TITLE_MAX_LINES * fontScale)
    .toInt()
    .coerceIn(REGULAR_TITLE_MAX_LINES, LARGE_TITLE_MAX_LINES)

internal const val DETAIL_TOP_BAR_TAG = "detail_top_bar"
internal const val DETAIL_SCROLL_TAG = "detail_scroll"
internal const val DETAIL_TITLE_EXPANDED_TAG = "detail_title_expanded"
internal const val DETAIL_TITLE_COLLAPSED_TAG = "detail_title_collapsed"
internal const val DETAIL_SUBTITLE_TAG = "detail_subtitle"
internal const val DETAIL_OVERVIEW_CARD_TAG = "detail_overview_card"
internal const val DETAIL_SESSION_ROW_TAG = "detail_session_row"

/** "62.3", not the binary tail of the float ("62.29999923706055"). */
internal fun Float.kgLabel(locale: Locale): String = formatNumber(toString().toDouble(), locale)

/**
 * Stateless exercise card (F12/F13): bundled technique images, movement metadata and weight
 * history. The host owns [state] and reacts to [onBack].
 */
@Composable
fun ExerciseDetailScreen(
  state: ExerciseDetailUiState,
  onBack: () -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()
  val (scrollBehavior, topBarSettle) =
    rememberTwoRowsTopBar(showsContent = state is ExerciseDetailUiState.Content, scrollState)
  val title =
    if (state is ExerciseDetailUiState.Content) state.exercise.name
    else stringResource(R.string.catalog_detail_title)
  val sharedKey = (state as? ExerciseDetailUiState.Content)?.exercise?.id?.let(::exerciseTitleKey)
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  TonalBackground(modifier.fillMaxSize(), onGeometry = { backgroundGeometry = it }) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = { DetailTopBar(title, sharedKey, scrollBehavior, topBarSettle, onBack) },
    ) { padding ->
      when (state) {
        ExerciseDetailUiState.Loading ->
          Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            LoadingIndicator()
          }
        ExerciseDetailUiState.NotFound ->
          EmptyState(
            title = stringResource(R.string.catalog_detail_not_found_title),
            body = stringResource(R.string.catalog_detail_not_found_body),
            icon = Icons.Default.Search,
            modifier = Modifier.padding(padding),
          )
        ExerciseDetailUiState.Error ->
          ErrorBody(onRetry = onRetry, modifier = Modifier.padding(padding))
        is ExerciseDetailUiState.Content ->
          DetailContent(state, padding, scrollBehavior, scrollState, backgroundGeometry)
      }
    }
  }
}

@Composable
private fun DetailTopBar(
  title: String,
  sharedKey: String?,
  scrollBehavior: TopAppBarScrollBehavior,
  settle: TwoRowsTopBarSettle,
  onBack: () -> Unit,
) {
  val density = LocalDensity.current
  val expandedMaxLines = expandedTitleMaxLines(density.fontScale)
  val (titleBottomPadding, titleRowHeight) =
    with(density) {
      (AppTheme.spacing.l + AppTheme.spacing.m).roundToPx() to
        (TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight -
            TopAppBarDefaults.LargeAppBarCollapsedHeight)
          .roundToPx()
    }
  val titleEndInset = with(density) { (AppTheme.spacing.l - AppTheme.spacing.s).roundToPx() }
  // LargeFlexibleTopAppBar composes its title slot twice (expanded and collapsed rows), which
  // would register two shared elements with the same key and never settle after the
  // transition.
  TwoRowsTopAppBar(
    title = { expanded ->
      if (expanded) {
        ExpandedDetailTitle(
          title = title,
          maxLines = expandedMaxLines,
          sharedKey = sharedKey,
          endInset = titleEndInset,
          bottomPadding = titleBottomPadding,
          rowHeight = titleRowHeight,
          // The expanded row is as tall as its title, never lower than its own height.
          onHeight = { settle.expandedRowHeight = maxOf(titleRowHeight, it) },
        )
      } else {
        CollapsedDetailTitle(title = title, endInset = titleEndInset)
      }
    },
    navigationIcon = {
      IconButton(onClick = onBack) {
        Icon(
          Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = stringResource(R.string.catalog_detail_back),
        )
      }
    },
    collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
    expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight,
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        // The fade below the bar ends in the pixels behind it, so the scrolled bar has no tint.
        scrolledContainerColor = Color.Transparent,
      ),
    scrollBehavior = scrollBehavior,
    modifier = Modifier.testTag(DETAIL_TOP_BAR_TAG),
  )
}

@Composable
private fun ExpandedDetailTitle(
  title: String,
  maxLines: Int,
  sharedKey: String?,
  endInset: Int,
  bottomPadding: Int,
  rowHeight: Int,
  onHeight: (Int) -> Unit,
) {
  // Measure the title in the content column so both rows keep an end inset of spacing.l
  // from the screen edge: the bar has a navigation action but no trailing one.
  // LargeFlexibleTopAppBar pads the expanded title from its last baseline, not from its
  // bottom. TwoRowsTopAppBar has no such padding, so move that text up by the same amount
  // without changing its measured height: the header and its screenshot stay put.
  val placement =
    Modifier.twoRowsTitleEndInset(endInset).flexibleTitlePlacement(bottomPadding, rowHeight)
  val expandedStyles =
    listOf(
      MaterialTheme.typography.headlineLarge,
      MaterialTheme.typography.headlineMedium,
      MaterialTheme.typography.headlineSmall,
      MaterialTheme.typography.titleLarge,
    )
  val density = LocalDensity.current
  val windowWidth = LocalWindowInfo.current.containerSize.width
  var styleIndex by remember(title, density, windowWidth) { mutableIntStateOf(0) }
  var titleOverflowing by remember { mutableStateOf(false) }
  Text(
    text = title,
    style = expandedStyles[styleIndex],
    maxLines = maxLines,
    softWrap = true,
    overflow = TextOverflow.Clip,
    onTextLayout = { result ->
      titleOverflowing = result.hasVisualOverflow
      if (styleIndex < expandedStyles.lastIndex && result.breaksWord()) {
        styleIndex++
      }
    },
    modifier =
      Modifier.onSizeChanged { onHeight(it.height) }
        .then(placement)
        .then(if (sharedKey != null) Modifier.sharedTitle(sharedKey) else Modifier)
        .testTag(DETAIL_TITLE_EXPANDED_TAG)
        .fadeOverflow(titleOverflowing, FadeOverflowOrientation.Bottom),
  )
}

@Composable
private fun CollapsedDetailTitle(title: String, endInset: Int) {
  var titleOverflowing by remember { mutableStateOf(false) }
  Text(
    text = title,
    style = MaterialTheme.typography.headlineLarge,
    maxLines = 1,
    // A wrapped collapsed title drops whole words to a second line that never shows;
    // cut sideways instead so the End fade marks the place where the name is cut.
    softWrap = false,
    overflow = TextOverflow.Clip,
    onTextLayout = { result -> titleOverflowing = result.hasVisualOverflow },
    modifier =
      Modifier.twoRowsTitleEndInset(endInset)
        .testTag(DETAIL_TITLE_COLLAPSED_TAG)
        .fadeOverflow(titleOverflowing, FadeOverflowOrientation.End),
  )
}

@Composable
private fun ErrorBody(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.fillMaxSize().padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    ShapedIcon(
      Icons.Default.Warning,
      size = AppTheme.sizes.emptyStateIcon,
      containerColor = MaterialTheme.colorScheme.errorContainer,
      contentColor = MaterialTheme.colorScheme.onErrorContainer,
    )
    Text(
      stringResource(R.string.catalog_detail_error_title),
      style = MaterialTheme.typography.displaySmall,
      textAlign = TextAlign.Center,
    )
    Text(
      stringResource(R.string.catalog_detail_error_body),
      style = MaterialTheme.typography.bodyLarge,
      textAlign = TextAlign.Center,
    )
    Button(
      onClick = onRetry,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction),
      shape = MaterialTheme.shapes.extraLarge,
    ) {
      Icon(Icons.Default.Refresh, contentDescription = null)
      Spacer(Modifier.width(AppTheme.spacing.s))
      Text(stringResource(R.string.catalog_retry), style = MaterialTheme.typography.titleMedium)
    }
  }
}

@Composable
private fun DetailContent(
  state: ExerciseDetailUiState.Content,
  padding: PaddingValues,
  scrollBehavior: TopAppBarScrollBehavior,
  scrollState: ScrollState,
  backgroundGeometry: TonalBackgroundGeometry,
) {
  val exercise = state.exercise
  val kgUnit = stringResource(CoreR.string.dose_unit_kg)
  val formatter = rememberAppDateFormatter()
  val weights = state.topKg.map { it.kg }.filter { it.isFinite() }
  val backgroundPainter = rememberTonalBackgroundPainter()
  var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
  Column(
    modifier =
      Modifier.fillMaxSize()
        .padding(padding)
        .testTag(DETAIL_SCROLL_TAG)
        .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
        .fadeOverflowToBackground(
          scrollState.canScrollBackward,
          backgroundPainter,
          backgroundGeometry.size,
          viewportOrigin - backgroundGeometry.origin,
          fromTop = true,
        )
        .nestedScroll(scrollBehavior.nestedScrollConnection)
        .verticalScroll(scrollState)
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
  ) {
    // A separate caption line, not a separator inside the title. bodySmall uses onSurface
    // rather than onSurfaceVariant (DESIGN.md, color and contrast).
    if (exercise.nameEnglish != null) {
      Text(
        exercise.nameEnglish.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(DETAIL_SUBTITLE_TAG),
      )
    }
    // A flat zero is not a key number: with no sessions there is no hero, and the History
    // empty row stays the single place that says the exercise has not been logged.
    if (state.sessionCount > 0) {
      ExerciseHero(
        exercise,
        weights,
        state.sessionCount,
        Modifier.testTag(DETAIL_OVERVIEW_CARD_TAG),
      )
    }
    if (exercise.custom) CustomNotice()
    else if (exercise.images.isNotEmpty()) ImageCarousel(exercise.images)
    MetadataIsland(exercise)
    HistoryIsland(state, weights, kgUnit, formatter)
    if (exercise.instructions.isNotEmpty()) {
      TechniqueIsland(exercise.instructions, exercise.source)
    }
  }
}

/**
 * The hero carries the key numbers: best and latest load plus the number of logged sessions. Shown
 * only for exercises with at least one session; without one the screen starts at the images and
 * details and the History empty row says it once.
 */
@Composable
private fun ExerciseHero(
  exercise: ExerciseDetailUi,
  weights: List<Float>,
  sessions: Int,
  modifier: Modifier = Modifier,
) {
  val locale = LocalConfiguration.current.locales[0]
  val parts = buildList {
    if (weights.isNotEmpty()) {
      // Two bare "65 kg" tiles would not say which is which: the unit names the figure.
      add(
        DosePart(
          weights.max().kgLabel(locale),
          stringResource(R.string.catalog_detail_unit_best_kg),
        ),
      )
      add(
        DosePart(
          weights.last().kgLabel(locale),
          stringResource(R.string.catalog_detail_unit_last_kg),
        ),
      )
    }
    add(
      DosePart(
        sessions.toString(),
        pluralStringResource(R.plurals.catalog_detail_sessions, sessions),
      ),
    )
  }
  HeroCard(modifier) {
    Text(
      stringResource(R.string.catalog_detail_overview),
      style = MaterialTheme.typography.labelLarge,
    )
    // StatTile keeps its unit on one line: enlarged text gets full-width tiles, never a cut unit.
    if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) {
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        parts.forEach { StatTile(it, Modifier.fillMaxWidth()) }
      }
    } else {
      StatTileRow(parts)
    }
    if (exercise.custom) {
      StatusBadge(stringResource(R.string.catalog_detail_custom), BadgeTone.Neutral)
    }
  }
}

@Composable
private fun CustomNotice() {
  Surface(
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    shape = MaterialTheme.shapes.extraLarge,
  ) {
    Row(
      Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ShapedIcon(Icons.Filled.Info)
      Text(
        stringResource(R.string.catalog_detail_custom_no_images),
        style = MaterialTheme.typography.bodyLarge,
      )
    }
  }
}

@Composable
private fun ImageCarousel(paths: List<String>) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(stringResource(R.string.catalog_detail_images), count = paths.size)
    HorizontalMultiBrowseCarousel(
      state = rememberCarouselState { paths.size },
      preferredItemWidth = AppTheme.sizes.emptyStateIcon * IMAGE_WIDTH_TOKENS,
      itemSpacing = AppTheme.spacing.s,
      modifier = Modifier.fillMaxWidth(),
    ) { index ->
      AssetImage(
        path = paths[index],
        contentDescription = stringResource(R.string.catalog_detail_image, index + 1),
        modifier = Modifier.height(AppTheme.sizes.emptyStateIcon * IMAGE_WIDTH_TOKENS),
      )
    }
  }
}

/** Resolves raw catalog keys to localized names; unknown keys get a readable fallback. */
@Composable
private fun musclesValue(muscles: List<String>): String {
  val labels = ArrayList<String>(muscles.size)
  for (key in muscles) {
    val resId = key.muscleLabelRes()
    labels.add(if (resId == null) key.readableMuscleLabel() else stringResource(resId))
  }
  // Labels are sentence-style so the joined value reads as one phrase; only its first letter is
  // capitalized: "lower back, quadriceps, lats".
  val locale = LocalConfiguration.current.locales[0]
  return labels.joinToString(", ").replaceFirstChar {
    if (it.isLowerCase()) it.titlecase(locale) else it.toString()
  }
}

@Composable
internal fun MetadataIsland(exercise: ExerciseDetailUi) {
  // A missing muscles list is not an empty value: the whole row is omitted.
  val localizedMuscles = if (exercise.muscles.isEmpty()) "" else musclesValue(exercise.muscles)
  val rows = buildList {
    add(
      Triple(
        stringResource(R.string.catalog_detail_pattern),
        stringResource(exercise.pattern.labelRes()),
        AppIcons.Bolt,
      ),
    )
    add(
      Triple(
        stringResource(R.string.catalog_detail_equipment),
        exercise.equipment.map { stringResource(it.labelRes()) }.joinToString(", "),
        AppIcons.Dumbbell,
      ),
    )
    // An absent level is unknown, not beginner: no row rather than an invented value.
    exercise.level?.let { level ->
      add(
        Triple(
          stringResource(R.string.catalog_detail_level),
          stringResource(level.labelRes()),
          AppIcons.SelfImprovement,
        ),
      )
    }
    if (localizedMuscles.isNotEmpty()) {
      add(
        Triple(
          stringResource(R.string.catalog_detail_muscles),
          localizedMuscles,
          Icons.Filled.Person,
        ),
      )
    }
  }
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(stringResource(R.string.catalog_detail_details))
    IslandGroup(title = null) {
      rows.forEach { (label, value, icon) ->
        row(label) { IslandRow(label, supporting = value, leadingContent = { ShapedIcon(icon) }) }
      }
    }
  }
}

@Composable
private fun HistoryIsland(
  state: ExerciseDetailUiState.Content,
  weights: List<Float>,
  kgUnit: String,
  formatter: AppDateFormatter,
) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(
      stringResource(R.string.catalog_detail_history),
      count = state.sessionCount.takeIf { it > 0 },
    )
    IslandGroup(title = null) {
      if (weights.isEmpty() && state.lastSessions.isEmpty()) {
        row("empty") {
          IslandRow(
            stringResource(R.string.catalog_detail_not_done_yet),
            leadingContent = { ShapedIcon(Icons.Filled.DateRange) },
          )
        }
      } else {
        when {
          weights.size >= 2 -> row("chart") { WeightChart(state.topKg, weights, kgUnit, formatter) }
          weights.size == 1 -> row("single") { SingleWeight(weights.single(), kgUnit) }
        }
        state.lastSessions.forEachIndexed { index, session ->
          row("session:$index") {
            SessionRow(session, formatter, Modifier.testTag("$DETAIL_SESSION_ROW_TAG:$index"))
          }
        }
      }
    }
  }
}

@Composable
private fun WeightChart(
  points: List<WeightPoint>,
  weights: List<Float>,
  kgUnit: String,
  formatter: AppDateFormatter,
) {
  val locale = LocalConfiguration.current.locales[0]
  val best = weights.max().kgLabel(locale)
  val latest = weights.last().kgLabel(locale)
  val chartPoints = points.map { ChartPoint(formatter.short(it.date), it.kg) }
  Column(
    Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(
      stringResource(R.string.catalog_detail_top_weight),
      style = MaterialTheme.typography.titleMedium,
    )
    val pattern = stringResource(CoreR.string.value_with_unit)
    LineChart(
      chartPoints,
      stringResource(R.string.catalog_detail_chart_description, best, kgUnit, latest, kgUnit),
      Modifier.fillMaxWidth(),
      valueLabel = {
        formatValueWithUnit(pattern, it.kgLabel(locale), kgUnit)
      },
    )
  }
}

/** One recorded weight is a tile, not an empty island waiting for a second point. */
@Composable
private fun SingleWeight(kg: Float, kgUnit: String) {
  IslandRow(
    stringResource(R.string.catalog_detail_top_weight),
    headlineStyle = MaterialTheme.typography.titleMedium,
    leadingContent = { ShapedIcon(Icons.Filled.DateRange) },
    trailing = {
      StatTile(DosePart(kg.kgLabel(LocalConfiguration.current.locales[0]), kgUnit))
    },
  )
}

/**
 * Date above the workout title; each done set gets its own chip row in setIndex order. A session
 * with no facts says so instead of leaving an empty supporting area: two rows on one date would
 * otherwise read as duplicates.
 */
@Composable
private fun SessionRow(
  session: SessionFacts,
  formatter: AppDateFormatter,
  modifier: Modifier = Modifier,
) {
  IslandRow(
    formatter.short(session.date),
    headlineStyle = MaterialTheme.typography.titleMedium,
    // One line: a long plan title is cut sideways with an end fade, never wrapped or elided.
    supporting =
      workoutTitle(session.workoutTitle, session.isRunSession).takeIf { it.isNotEmpty() },
    supportingMaxLines = 1,
    supportingContent =
      if (session.sets.isEmpty()) {
        {
          Text(
            stringResource(R.string.catalog_detail_not_logged),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            session.sets.forEach { fact ->
              DoseChipRow(
                if (fact.distanceM != null) runFactParts(fact.distanceM, fact.timeSec)
                else setFactParts(fact.kg, fact.reps, fact.timeSec),
              )
            }
          }
        }
      },
    leadingContent = { ShapedIcon(Icons.Filled.DateRange) },
    modifier = modifier,
  )
}

/** Width of the widest step number, so that every step starts at one x past nine steps too. */
@Composable
private fun stepNumberWidth(count: Int): Dp {
  val measurer = rememberTextMeasurer()
  val style = MaterialTheme.typography.titleLarge
  val density = LocalDensity.current
  return remember(count, style, density, measurer) {
    val widest = (1..count).maxOfOrNull { measurer.measure(it.toString(), style).size.width } ?: 0
    with(density) { widest.toDp() }
  }
}

/** One step: the number and the first line of the text share a baseline, however long the text. */
@Composable
private fun TechniqueStepRow(number: Int, step: String, numberWidth: Dp) {
  val stepLabel = stringResource(R.string.catalog_detail_step, number)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = AppTheme.sizes.touchTarget)
        .semantics(mergeDescendants = true) {}
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(
      number.toString(),
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.primary,
      textAlign = TextAlign.End,
      softWrap = false,
      modifier =
        Modifier.alignBy(FirstBaseline).widthIn(min = numberWidth).semantics {
          contentDescription = stepLabel
        },
    )
    Text(
      step,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f).alignBy(FirstBaseline).islandRowHeadline(),
    )
  }
}

@Composable
private fun TechniqueIsland(instructions: List<String>, source: Source?) {
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    SectionHeader(stringResource(R.string.catalog_detail_technique), count = instructions.size)
    val numberWidth = stepNumberWidth(instructions.size)
    IslandGroup(title = null) {
      instructions.forEachIndexed { index, step ->
        row("step:$index") {
          TechniqueStepRow(index + 1, step, numberWidth)
        }
      }
    }
    if (source != null) {
      // The source is its own island: the license sits below it in a Column, never stacked on
      // top of the row inside the island Box (where both children would overlap).
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = MaterialTheme.shapes.large,
        ) {
          val uriHandler = LocalUriHandler.current
          IslandRow(
            stringResource(R.string.catalog_detail_source),
            supporting = source.title,
            leadingContent = { ShapedIcon(Icons.Filled.Info) },
            onClick =
              if (source.url.isNotBlank()) {
                { uriHandler.openUri(source.url) }
              } else null,
          )
        }
        if (source.mode == TextMode.CC_BY_SA) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            modifier = Modifier.padding(horizontal = AppTheme.spacing.l),
          ) {
            Text(
              stringResource(R.string.catalog_detail_license),
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              stringResource(R.string.catalog_detail_license_cc_by_sa),
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      }
    }
  }
}

internal val sampleDetailContent =
  ExerciseDetailUiState.Content(
    exercise =
      ExerciseDetailUi(
        "barbell_back_squat",
        "Barbell Back Squat",
        MovementPattern.Squat,
        listOf(Equipment.Barbell),
        listOf("Quadriceps", "Glutes"),
        listOf("Brace your core.", "Descend below your knees.", "Drive through your heels."),
        emptyList(),
        false,
      ),
    topKg =
      listOf(
        WeightPoint(LocalDate.of(2026, 11, 30), 60f),
        WeightPoint(LocalDate.of(2026, 12, 12), 65f),
      ),
    lastSessions =
      listOf(
        SessionFacts(
          LocalDate.of(2026, 12, 12),
          listOf(SetFact(60.0, 5), SetFact(62.5, 3)),
        ),
      ),
    sessionCount = 1,
  )

internal val sampleCustomContent =
  ExerciseDetailUiState.Content(
    sampleDetailContent.exercise.copy(
      name = "Bear Crawl",
      pattern = MovementPattern.Locomotion,
      equipment = listOf(Equipment.Bodyweight),
      custom = true,
    ),
    emptyList(),
    emptyList(),
    sessionCount = 0,
  )

/** Bodyweight reps, a timed hold and a run: the three non-weight fact kinds of a session. */
internal val sampleMixedFactsContent =
  ExerciseDetailUiState.Content(
    exercise =
      ExerciseDetailUi(
        "mixed_facts",
        "Bodyweight Circuit",
        MovementPattern.PullVertical,
        listOf(Equipment.Bodyweight),
        listOf("Latissimus dorsi", "Core"),
        listOf("Pull up.", "Hold the plank.", "Run one kilometre."),
        emptyList(),
        false,
      ),
    topKg = emptyList(),
    lastSessions =
      listOf(
        SessionFacts(
          LocalDate.of(2026, 12, 12),
          listOf(SetFact(kg = null, reps = null, timeSec = 330, distanceM = 1_000.0)),
        ),
        SessionFacts(
          LocalDate.of(2026, 12, 8),
          listOf(SetFact(kg = null, reps = null, timeSec = 60)),
        ),
        SessionFacts(
          LocalDate.of(2026, 12, 3),
          listOf(SetFact(kg = null, reps = 8), SetFact(kg = null, reps = 10)),
        ),
      ),
    sessionCount = 3,
  )

@Preview(name = "Exercise detail with history")
@Composable
private fun DetailPreview() {
  AppTheme { Surface { ExerciseDetailScreen(sampleDetailContent, {}, {}) } }
}

@Preview(name = "Exercise detail with mixed facts")
@Composable
private fun MixedFactsPreview() {
  AppTheme { Surface { ExerciseDetailScreen(sampleMixedFactsContent, {}, {}) } }
}
