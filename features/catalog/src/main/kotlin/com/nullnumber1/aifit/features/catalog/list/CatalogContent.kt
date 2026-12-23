package com.nullnumber1.aifit.features.catalog.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.CountBadge
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.TonalBackgroundGeometry
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.component.entrance
import com.nullnumber1.aifit.core.ui.component.fadeOverflowToBackground
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandSegment
import com.nullnumber1.aifit.core.ui.component.island.segmentedShape
import com.nullnumber1.aifit.core.ui.component.rememberTonalBackgroundPainter
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.motion.SettledFlexibleTopAppBar
import com.nullnumber1.aifit.core.ui.motion.exerciseTitleKey
import com.nullnumber1.aifit.core.ui.motion.rememberTwoRowsTopBar
import com.nullnumber1.aifit.core.ui.motion.sharedTitle
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetHost
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.R
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent

/** Test seams: the list, its two sections and every rendered exercise row. */
internal const val EXERCISES_LIST_TAG = "catalog_exercises_list"
internal const val SUGGESTIONS_TAG = "catalog_suggestions"
internal const val EXERCISES_HEADER_TAG = "catalog_exercises_header"
internal const val EXERCISE_ROW_TAG = "catalog_exercise_row"
internal const val FILTERS_BUTTON_TAG = "catalog_filters_button"
internal const val FILTERS_BADGE_TAG = "catalog_filters_badge"

/** Stateless catalog (F12/F5); the host owns state, filtering and every callback. */
@Composable
fun CatalogContent(
  state: CatalogUiState,
  onQuery: (String) -> Unit,
  onTogglePattern: (MovementPattern) -> Unit,
  onToggleEquipment: (Equipment) -> Unit,
  onClearFilters: () -> Unit,
  onOpen: (String) -> Unit,
  onConfirm: (SuggestionUi) -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var sheetOpen by rememberSaveable { mutableStateOf(false) }
  var openSuggestion by rememberSaveable { mutableStateOf<String?>(null) }
  LaunchedEffect(state) { if (state !is CatalogUiState.Content) sheetOpen = false }
  // Above the loading state: the header is settled against the position the list will have.
  val listState = rememberLazyListState()
  val (scroll, topBarSettle) =
    rememberTwoRowsTopBar(showsContent = state is CatalogUiState.Content, listState)
  var backgroundGeometry by remember {
    mutableStateOf(TonalBackgroundGeometry(Size.Zero, Offset.Zero))
  }
  TonalBackground(
    modifier = modifier.fillMaxSize().imePadding(),
    onGeometry = { backgroundGeometry = it },
  ) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        SettledFlexibleTopAppBar(
          title = {
            Text(
              stringResource(R.string.catalog_title),
              style = MaterialTheme.typography.headlineLarge,
            )
          },
          subtitle = { Text(stringResource(R.string.catalog_subtitle)) },
          settle = topBarSettle,
          scrollBehavior = scroll,
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = Color.Transparent,
              scrolledContainerColor = Color.Transparent,
            ),
        )
      },
    ) { padding ->
      when (state) {
        CatalogUiState.Loading ->
          Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            LoadingIndicator()
          }
        CatalogUiState.Error -> ErrorBody(onRetry, Modifier.padding(padding))
        is CatalogUiState.Content ->
          ContentBody(
            state,
            padding,
            scroll,
            listState,
            backgroundGeometry,
            onQuery,
            onClearFilters,
            onOpen,
            onConfirm,
            onOpenSuggestion = { openSuggestion = it.key() },
            onOpenFilters = { sheetOpen = true },
          )
      }
    }
  }
  // A proposal has no catalog card yet: its sheet shows the coach's description. Once it is
  // confirmed it leaves the state, and the sheet goes with it.
  val suggestion =
    (state as? CatalogUiState.Content)?.suggestions?.firstOrNull { it.key() == openSuggestion }
  TechniqueSheetHost(
    target =
      suggestion?.let {
        TechniqueSheetTarget(
          TechniqueContent(it.name, emptyList(), emptyList()),
          note = it.description.takeIf(String::isNotBlank),
        )
      },
    onDismiss = { openSuggestion = null },
  )
  if (sheetOpen && state is CatalogUiState.Content) {
    FilterSheet(
      state.filter,
      state.patternCounts,
      state.equipmentCounts,
      onTogglePattern,
      onToggleEquipment,
      onClearFilters,
      { sheetOpen = false },
    )
  }
}

@Composable
private fun ContentBody(
  state: CatalogUiState.Content,
  padding: PaddingValues,
  scroll: TopAppBarScrollBehavior,
  listState: LazyListState,
  backgroundGeometry: TonalBackgroundGeometry,
  onQuery: (String) -> Unit,
  onClearFilters: () -> Unit,
  onOpen: (String) -> Unit,
  onConfirm: (SuggestionUi) -> Unit,
  onOpenSuggestion: (SuggestionUi) -> Unit,
  onOpenFilters: () -> Unit,
) {
  val activeFilters = state.filter.patterns.size + state.filter.equipment.size
  val sectionTitle =
    stringResource(
      if (state.filter.query.isNotBlank() || activeFilters > 0) R.string.catalog_results
      else R.string.catalog_all_exercises,
    )
  Column(
    modifier = Modifier.fillMaxSize().padding(padding).nestedScroll(scroll.nestedScrollConnection),
  ) {
    // The filter button has its own row: the search field keeps full width at fontScale 2.
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      val searchLabel = stringResource(R.string.catalog_search_label)
      OutlinedTextField(
        value = state.filter.query,
        onValueChange = onQuery,
        // The icon already gives the name, and the placeholder would repeat it in an empty field.
        placeholder = {
          Text(searchLabel, Modifier.semantics { hideFromAccessibility() }, maxLines = 1)
        },
        // The icon carries the name of the field. On the field itself the name would replace the
        // typed text for a screen reader, and the cursor would move through the name.
        leadingIcon = {
          Icon(
            Icons.Default.Search,
            contentDescription = null,
            modifier = Modifier.semantics { contentDescription = searchLabel },
          )
        },
        // The collapsed header moves the search and the filters onto the strongest patch of the
        // TonalBackground, too dark for onSurfaceVariant (DESIGN.md, "Color and contrast").
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurface,
            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurface,
          ),
        maxLines = 1,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget).semantics { contentDescription = searchLabel },
      )
      val filtersDescription =
        pluralStringResource(R.plurals.catalog_filters_count, activeFilters, activeFilters)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        OutlinedButton(
          onClick = onOpenFilters,
          modifier =
            Modifier.heightIn(min = AppTheme.sizes.touchTarget)
              .testTag(FILTERS_BUTTON_TAG)
              .semantics { contentDescription = filtersDescription },
          colors =
            ButtonDefaults.outlinedButtonColors(
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
          ButtonIconLabel(
            icon = Icons.AutoMirrored.Filled.List,
            label = stringResource(R.string.catalog_filters),
            gap = AppTheme.spacing.xs,
          )
          if (activeFilters > 0) {
            Spacer(Modifier.width(AppTheme.spacing.xs))
            CountBadge(activeFilters, Modifier.testTag(FILTERS_BADGE_TAG))
          }
        }
      }
    }
    // With no suggestions this is the first section; the empty body is never animated.
    val exercisesIndex = if (state.suggestions.isNotEmpty()) 1 else 0
    // Call unconditionally: leaving composition would drop "already shown" and replay the
    // entrance after an empty filter result. The single modifier is shared by the header and the
    // rows; the empty body carries no entrance at all.
    val reveal = Modifier.entrance(exercisesIndex)
    // One gap between the two sections, independent of whether the exercise result is empty.
    val sectionTop = if (state.suggestions.isNotEmpty()) AppTheme.spacing.xl else 0.dp
    val backgroundPainter = rememberTonalBackgroundPainter()
    var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
    LazyColumn(
      state = listState,
      // Rows pass under the pinned search and filters, so the top edge fades into the tonal
      // background those are drawn on. The bottom edge meets the opaque tab bar and has no fade.
      modifier =
        Modifier.weight(1f)
          .testTag(EXERCISES_LIST_TAG)
          .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
          .fadeOverflowToBackground(
            listState.canScrollBackward,
            backgroundPainter,
            backgroundGeometry.size,
            viewportOrigin - backgroundGeometry.origin,
            fromTop = true,
          ),
      contentPadding =
        PaddingValues(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
    ) {
      if (state.suggestions.isNotEmpty()) {
        item(key = "suggestions") {
          SuggestionIsland(
            state.suggestions,
            state.confirming,
            onConfirm,
            onOpenSuggestion,
            Modifier.entrance(0).testTag(SUGGESTIONS_TAG),
          )
        }
      }
      if (state.rows.isEmpty()) {
        item(key = "exercises_empty") {
          Column(
            modifier = Modifier.padding(top = sectionTop),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
          ) {
            SectionHeader(
              sectionTitle,
              count = state.rows.size,
              modifier = Modifier.testTag(EXERCISES_HEADER_TAG),
            )
            EmptyBody(onClearFilters)
          }
        }
      } else {
        item(key = "exercises_header") {
          // The gap sits on the wrapper so the header's own bounds stay at the real text position.
          Box(Modifier.padding(top = sectionTop)) {
            SectionHeader(
              sectionTitle,
              count = state.rows.size,
              modifier = reveal.testTag(EXERCISES_HEADER_TAG),
            )
          }
        }
        // The island shape and the two gaps come from IslandGroup; LazyColumn needs them per row.
        itemsIndexed(state.rows, key = { _, row -> row.id }) { index, row ->
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .padding(top = if (index == 0) AppTheme.spacing.s else AppTheme.spacing.xxs)
                .then(reveal)
                .clip(segmentedShape(index, state.rows.size))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .islandSegment(index, state.rows.size)
                .testTag(EXERCISE_ROW_TAG),
          ) {
            ExerciseRow(row, onOpen)
          }
        }
      }
    }
  }
}

@Composable
private fun SuggestionIsland(
  suggestions: List<SuggestionUi>,
  confirming: Set<String>,
  onConfirm: (SuggestionUi) -> Unit,
  onOpenSuggestion: (SuggestionUi) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    shape = MaterialTheme.shapes.extraLarge,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      Modifier.padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      val headerTitle = stringResource(R.string.catalog_suggested_by_coach)
      val headerIcon: @Composable () -> Unit = {
        ShapedIcon(
          Icons.Default.Add,
          size = AppTheme.sizes.shapedIconLarge,
          containerColor = MaterialTheme.colorScheme.surfaceBright,
          contentColor = MaterialTheme.colorScheme.onSurface,
        )
      }
      val headerBadge: @Composable () -> Unit = {
        StatusBadge(suggestions.size.toString(), BadgeTone.Secondary)
      }
      BoxWithConstraints(Modifier.fillMaxWidth()) {
        var stackHeader by
          remember(headerTitle, suggestions.size, maxWidth, LocalDensity.current) {
            mutableStateOf(false)
          }
        if (stackHeader) {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              headerIcon()
              headerBadge()
            }
            Text(headerTitle, style = MaterialTheme.typography.titleLarge)
          }
        } else {
          Row(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            headerIcon()
            Text(
              headerTitle,
              style = MaterialTheme.typography.titleLarge,
              onTextLayout = { if (it.breaksWord()) stackHeader = true },
              modifier = Modifier.weight(1f),
            )
            headerBadge()
          }
        }
      }
      suggestions.forEach { suggestion ->
        val confirmingLabel = stringResource(R.string.catalog_confirming)
        // The action has its own line: at double font a trailing button squeezed the title into
        // mid-word breaks. Both the text and the action use the full island width.
        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
          // The whole text is one target: it opens the proposed exercise, the button adds it.
          Column(
            Modifier.fillMaxWidth()
              .clickable(
                onClick = { onOpenSuggestion(suggestion) },
                onClickLabel = stringResource(CoreR.string.technique_open, suggestion.name),
                role = Role.Button,
              ),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          ) {
            Text(suggestion.name, style = MaterialTheme.typography.titleMedium)
            Text(
              stringResource(suggestion.pattern.labelRes()),
              style = MaterialTheme.typography.bodyMedium,
            )
            Text(suggestion.description, style = MaterialTheme.typography.bodyMedium)
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (suggestion.key() in confirming) {
              LoadingIndicator(Modifier.semantics { contentDescription = confirmingLabel })
            } else {
              TextButton(
                onClick = { onConfirm(suggestion) },
                modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget),
                colors =
                  ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  ),
              ) {
                Text(
                  stringResource(R.string.catalog_add_to_catalog),
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExerciseRow(row: ExerciseRowUi, onOpen: (String) -> Unit) {
  BoxWithConstraints {
    var stackLeading by remember(row, maxWidth, LocalDensity.current) { mutableStateOf(false) }
    val onBadgeLayout: ((TextLayoutResult) -> Unit)? =
      if (!stackLeading) {
        { if (it.breaksWord()) stackLeading = true }
      } else null
    IslandRow(
      headline = row.name,
      headlineStyle =
        MaterialTheme.typography.titleMedium.copy(
          color = rowColor(MaterialTheme.colorScheme, row.available),
        ),
      headlineModifier = Modifier.sharedTitle(exerciseTitleKey(row.id)),
      supporting = stringResource(row.pattern.labelRes()),
      leadingContent = {
        ShapedIcon(
          AppIcons.Dumbbell,
          containerColor =
            if (row.available) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHighest,
          contentColor =
            if (row.available) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
        )
      },
      supportingContent = {
        // Name and caption are separate elements so neither needs a separator character. A long
        // caption wraps; neither line has a maxLine limit at double font size.
        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
          if (row.nameEnglish != null) {
            Text(
              row.nameEnglish.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          ) {
            row.equipment.forEach {
              StatusBadge(
                stringResource(it.labelRes()),
                BadgeTone.Secondary,
                wrapLabel = true,
                onTextLayout = onBadgeLayout,
              )
            }
            if (!row.available) {
              StatusBadge(
                stringResource(R.string.catalog_not_available),
                BadgeTone.Secondary,
                icon = Icons.Default.Close,
                wrapLabel = true,
                onTextLayout = onBadgeLayout,
              )
            }
          }
        }
      },
      trailing = {
        if (row.custom) {
          StatusBadge(
            stringResource(R.string.catalog_custom),
            BadgeTone.Primary,
            wrapLabel = true,
            onTextLayout = onBadgeLayout,
          )
        }
      },
      onClick = { onOpen(row.id) },
      avoidCrowdedTrailing = true,
      stackLeading = stackLeading,
      availableWidth = maxWidth,
    )
  }
}

private fun rowColor(colors: ColorScheme, available: Boolean) =
  if (available) colors.onSurface else colors.onSurfaceVariant

@Composable
private fun EmptyBody(onClearFilters: () -> Unit) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = AppTheme.spacing.xl),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    ShapedIcon(
      Icons.Default.Search,
      size = AppTheme.sizes.emptyStateIcon,
      containerColor = MaterialTheme.colorScheme.primaryContainer,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    Text(
      stringResource(R.string.catalog_nothing_matches),
      style = MaterialTheme.typography.displaySmall,
      textAlign = TextAlign.Center,
    )
    Text(
      stringResource(R.string.catalog_empty_body),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Button(
      onClick = onClearFilters,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction),
      shape = MaterialTheme.shapes.extraLarge,
    ) {
      ButtonIconLabel(
        icon = Icons.Default.Close,
        label = stringResource(R.string.catalog_clear_filters),
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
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
      stringResource(R.string.catalog_error_title),
      style = MaterialTheme.typography.displaySmall,
      textAlign = TextAlign.Center,
    )
    Text(
      stringResource(R.string.catalog_error_body),
      style = MaterialTheme.typography.bodyLarge,
      textAlign = TextAlign.Center,
    )
    Button(
      onClick = onRetry,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction),
      shape = MaterialTheme.shapes.extraLarge,
    ) {
      ButtonIconLabel(
        icon = Icons.Default.Refresh,
        label = stringResource(R.string.catalog_retry),
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

@Preview
@Composable
private fun CatalogContentPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    CatalogContent(
      sampleCatalogContent(),
      {},
      {},
      {},
      {},
      {},
      {},
      {},
    )
  }
}
