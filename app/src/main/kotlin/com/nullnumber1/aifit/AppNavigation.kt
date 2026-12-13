package com.nullnumber1.aifit

import androidx.annotation.StringRes
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.ui.motion.LocalSharedTransitionScope
import com.nullnumber1.aifit.core.ui.motion.ScreenNavDisplay
import com.nullnumber1.aifit.core.ui.motion.TabTransitionMetadata
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.vm.CatalogRoute
import com.nullnumber1.aifit.features.catalog.vm.CatalogViewModel
import com.nullnumber1.aifit.features.catalog.vm.ExerciseDetailRoute
import com.nullnumber1.aifit.features.catalog.vm.ExerciseDetailViewModel
import com.nullnumber1.aifit.features.checkin.vm.CheckinRoute
import com.nullnumber1.aifit.features.checkin.vm.CheckinViewModel
import com.nullnumber1.aifit.features.checkin.vm.TodayRoute
import com.nullnumber1.aifit.features.checkin.vm.TodayViewModel
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.vm.HistoryDetailRoute
import com.nullnumber1.aifit.features.history.vm.HistoryDetailViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryListViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryRoute
import com.nullnumber1.aifit.features.history.vm.ProgressRoute
import com.nullnumber1.aifit.features.history.vm.ProgressViewModel
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingRoute
import com.nullnumber1.aifit.features.onboarding.vm.defaultSeed
import com.nullnumber1.aifit.features.settings.vm.SettingsRoute
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.run.service.ServiceTimerController
import com.nullnumber1.aifit.features.workout.run.service.TimerRuntimeHolder
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.navigation.Destination
import java.util.Locale
import kotlin.math.roundToInt

private data class Tab(
  val destination: Destination,
  @StringRes val label: Int,
  val icon: ImageVector,
)

private val tabs =
  listOf(
    Tab(Destination.Home, R.string.tab_today, Icons.Filled.Home),
    Tab(Destination.History, R.string.tab_history, Icons.Filled.DateRange),
    Tab(Destination.Catalog, R.string.tab_exercises, Icons.Filled.Search),
    Tab(Destination.Settings, R.string.tab_settings, Icons.Filled.Settings),
  )

/**
 * Shared label size for every tab in the bar. Picks the largest step from [maxSize] down to
 * [minSize] at which every label fits in one line inside [slotWidthPx]; if even [minSize] does not
 * fit, returns [minSize] and the labels are clipped rather than wrapped or ellipsized.
 */
internal fun commonTabLabelSize(
  labels: List<String>,
  style: TextStyle,
  slotWidthPx: Int,
  measurer: TextMeasurer,
  density: Density,
  minSize: TextUnit,
  maxSize: TextUnit,
  step: TextUnit = 0.5.sp,
): TextUnit {
  fun fits(size: TextUnit): Boolean = labels.all { label ->
    measurer
      .measure(
        text = label,
        style = style.copy(fontSize = size),
        density = density,
        maxLines = 1,
        softWrap = false,
      )
      .size
      .width <= slotWidthPx
  }
  var size = maxSize
  while (size.value > minSize.value) {
    if (fits(size)) return size
    size = (size.value - step.value).sp
  }
  return minSize
}

/**
 * Bottom tab bar. All labels share one measured size (a single style for the same role), stay on a
 * single line without ellipsis, and keep a spacing token away from the screen edges even when the
 * user doubles the font.
 */
@Composable
internal fun BottomTabBar(selectedTab: Destination, onSelect: (Destination) -> Unit) {
  val labelStyle = MaterialTheme.typography.labelMedium
  val density = LocalDensity.current
  val fontScale = density.fontScale.coerceAtLeast(1f)
  val labels = tabs.map { stringResource(it.label) }
  val measurer = rememberTextMeasurer()
  BoxWithConstraints {
    val horizontalPadding = AppTheme.spacing.xs
    val paddingPx = with(density) { horizontalPadding.toPx().roundToInt() }
    val gapPx = with(density) { AppTheme.spacing.s.toPx().roundToInt() }
    // Material 3 separates tabs by 8.dp and pads each item by 4.dp on both sides. Reserve those
    // shares too, otherwise a measured label overruns the width the label really gets.
    val reservedPx = gapPx * (tabs.size - 1) / tabs.size + 4 * paddingPx
    val slotWidthPx = constraints.maxWidth / tabs.size - reservedPx
    val commonSize =
      remember(labels, slotWidthPx, fontScale) {
        commonTabLabelSize(
          labels = labels,
          style = labelStyle,
          slotWidthPx = slotWidthPx,
          measurer = measurer,
          density = density,
          minSize = labelStyle.fontSize / fontScale,
          maxSize = labelStyle.fontSize,
        )
      }
    // A Text laid out wider than its own paragraph reports visual overflow. Give every label its
    // measured width so the shared size stays crisp and no ellipsis or clipping is involved.
    val labelWidths = labels.associateWith { label ->
      with(density) {
        measurer
          .measure(
            text = label,
            style = labelStyle.copy(fontSize = commonSize),
            density = density,
            maxLines = 1,
            softWrap = false,
          )
          .size
          .width
          .toDp()
      }
    }
    NavigationBar {
      tabs.forEachIndexed { index, tab ->
        NavigationBarItem(
          selected = tab.destination == selectedTab,
          onClick = { onSelect(tab.destination) },
          icon = { Icon(tab.icon, contentDescription = null) },
          label = {
            // Padding goes on the wrapper: on Text itself the padded layout box is wider than the
            // paragraph and TextLayoutResult reports a visual overflow even for a short label.
            Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
              Text(
                text = labels[index],
                modifier = Modifier.width(labelWidths.getValue(labels[index])),
                style = labelStyle.copy(fontSize = commonSize),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
              )
            }
          },
        )
      }
    }
  }
}

@Preview
@Composable
private fun BottomTabBarPreview() {
  AppTheme { BottomTabBar(Destination.Home) {} }
}

/** The tab a destination belongs to, or null for screens without a bottom bar. */
internal fun tabFor(destination: Destination): Destination? =
  when (destination) {
    Destination.Home -> Destination.Home
    Destination.History -> Destination.History
    Destination.Catalog -> Destination.Catalog
    Destination.Settings -> Destination.Settings
    is Destination.HistoryDetail -> Destination.History
    Destination.Progress -> Destination.History
    is Destination.ExerciseDetail -> Destination.Catalog
    else -> null
  }

/**
 * Selects a tab without recreating Home: it stays at the bottom of the stack, keeping its saved
 * state and ViewModel. Screens opened above a tab are discarded.
 */
internal fun selectTab(backStack: MutableList<NavKey>, tab: NavKey) {
  if (backStack.firstOrNull() != Destination.Home) {
    backStack.clear()
    backStack.add(Destination.Home)
  } else {
    while (backStack.size > 1) {
      backStack.removeAt(backStack.lastIndex)
    }
  }
  if (tab != Destination.Home) backStack.add(tab)
}

/** Reselecting the History tab returns its shared view to Workouts; any other tab keeps it. */
internal fun historyViewAfterTabSelect(
  tab: Destination,
  top: NavKey?,
  current: HistoryView,
): HistoryView =
  if (tab == Destination.History && top == Destination.History) {
    HistoryView.Workouts
  } else {
    current
  }

/** ViewModels read their dependencies from the Metro graph of the application. */
@Composable
private fun appGraph(): AppGraph {
  val context = LocalContext.current
  return (context.applicationContext as AifitApp).graph
}

/** The first screen: onboarding until it is completed, then Today. */
internal fun startDestination(onboardingCompleted: Boolean): Destination =
  if (onboardingCompleted) Destination.Home else Destination.Onboarding

/** Leaves the main flow for Today: the stack is cleared down to Home. */
internal fun backToHome(backStack: MutableList<NavKey>) {
  backStack.clear()
  backStack.add(Destination.Home)
}

/** Replaces the top screen, so Back skips it (check-in or preview once the next step opened). */
internal fun replaceTop(backStack: MutableList<NavKey>, destination: Destination) {
  popIfNotRoot(backStack)
  backStack.add(destination)
}

/**
 * Opens a widget destination above [Destination.Home] without duplicating it on the back stack.
 *
 * Keeps [Destination.Onboarding] intact until onboarding finishes, ignores repeated intents
 * targeting the current top screen so active screen state is preserved, and otherwise collapses
 * intermediate screens down to [Destination.Home] (without recreating Home) before pushing
 * [destination].
 */
internal fun navigateFromWidget(backStack: MutableList<NavKey>, destination: Destination) {
  if (backStack.firstOrNull() == Destination.Onboarding) return
  if (backStack.lastOrNull() == destination) return
  if (backStack.firstOrNull() != Destination.Home) {
    backStack.clear()
    backStack.add(Destination.Home)
  } else {
    while (backStack.size > 1) {
      backStack.removeAt(backStack.lastIndex)
    }
  }
  if (destination != Destination.Home) {
    backStack.add(destination)
  }
}

/**
 * The navigation graph: the only place that knows every feature. Nothing is drawn until DataStore
 * reports whether onboarding is done, so the wrong first screen never flashes.
 */
@Composable
fun AppNavigation(
  modifier: Modifier = Modifier,
  widgetLaunch: WidgetLaunchEvent? = null,
  onWidgetLaunchHandled: (Long) -> Unit = {},
) {
  val graph = appGraph()
  val completed by
    graph.settings.onboardingCompleted.collectAsStateWithLifecycle(initialValue = null)
  completed?.let {
    AppNavHost(
      start = startDestination(it),
      modifier = modifier,
      widgetLaunch = widgetLaunch,
      onWidgetLaunchHandled = onWidgetLaunchHandled,
    )
  }
}

@Composable
internal fun AppNavHost(
  start: Destination,
  modifier: Modifier = Modifier,
  widgetLaunch: WidgetLaunchEvent? = null,
  onWidgetLaunchHandled: (Long) -> Unit = {},
) {
  val graph = appGraph()
  val backStack = rememberNavBackStack(start)
  // Both History views share one destination; keeping the selection here lets a tab reselection
  // return to Workouts while preserving it across navigation to a workout detail and back.
  var historyView by rememberSaveable { mutableStateOf(HistoryView.Workouts) }
  LaunchedEffect(widgetLaunch?.id) {
    val event = widgetLaunch ?: return@LaunchedEffect
    val destination = resolveWidgetDestination(event.launch, graph.workouts)
    if (destination != null) {
      navigateFromWidget(backStack, destination)
    }
    onWidgetLaunchHandled(event.id)
  }
  val current = backStack.lastOrNull()
  val selectedTab = (current as? Destination)?.let(::tabFor)
  Scaffold(
    modifier = modifier,
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
    bottomBar = {
      if (selectedTab != null) {
        BottomTabBar(selectedTab) { tab ->
          historyView = selectTabAndUpdateHistoryView(backStack, tab, historyView)
        }
      }
    },
  ) { padding ->
    val bottomPadding = PaddingValues(bottom = padding.calculateBottomPadding())
    SharedTransitionLayout {
      CompositionLocalProvider(LocalSharedTransitionScope provides this) {
        ScreenNavDisplay(
          backStack = backStack,
          onBack = { popIfNotRoot(backStack) },
          modifier =
            Modifier.fillMaxSize().padding(bottomPadding).consumeWindowInsets(bottomPadding),
          entryDecorators =
            listOf(
              rememberSaveableStateHolderNavEntryDecorator(),
              rememberViewModelStoreNavEntryDecorator(),
            ),
          entryProvider =
            entryProvider<NavKey> {
              entry<Destination.Onboarding> {
                val graph = appGraph()
                val seed = defaultSeed(LocalContext.current)
                OnboardingRoute(
                  viewModel = viewModel(factory = onboardingViewModelFactory(graph, seed)),
                  onDone = { backToHome(backStack) },
                )
              }
              entry<Destination.Home>(metadata = TabTransitionMetadata) {
                val graph = appGraph()
                TodayRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            TodayViewModel(
                              workouts = graph.workouts,
                              settings = graph.settings,
                              generator = graph.workoutGenerator,
                              clock = graph.clock(),
                              zone = graph.zone(),
                            )
                          }
                        },
                    ),
                  onOpenPreview = { id ->
                    addIfNotTop(backStack, Destination.WorkoutPreview(id))
                  },
                  onOpenRun = { id -> addIfNotTop(backStack, Destination.WorkoutRun(id)) },
                  onCheckin = { addIfNotTop(backStack, Destination.Checkin) },
                  onOpenSettings = { selectTab(backStack, Destination.Settings) },
                )
              }
              entry<Destination.Checkin> {
                val graph = appGraph()
                CheckinRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            CheckinViewModel(
                              generator = graph.workoutGenerator,
                              dictation = graph.dictation,
                              speechModels = graph.speechModels,
                              savedState = createSavedStateHandle(),
                            )
                          }
                        },
                    ),
                  onOpenPreview = { id -> replaceTop(backStack, Destination.WorkoutPreview(id)) },
                  onOpenSettings = { selectTab(backStack, Destination.Settings) },
                  onBack = { popIfNotRoot(backStack) },
                )
              }
              entry<Destination.WorkoutPreview> { key ->
                val graph = appGraph()
                val workoutId = key.workoutId
                WorkoutPreviewRoute(
                  viewModel = viewModel(factory = workoutPreviewViewModelFactory(graph, workoutId)),
                  onBack = { popIfNotRoot(backStack) },
                  onOpenRun = { id -> replaceTop(backStack, Destination.WorkoutRun(id)) },
                  workoutId = workoutId,
                )
              }
              entry<Destination.WorkoutRun> { key ->
                val graph = appGraph()
                val context = LocalContext.current.applicationContext
                val workoutId = key.workoutId
                WorkoutRunRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            // The timer stays in its process-wide holder; the service shares it.
                            val timer =
                              ServiceTimerController(context, TimerRuntimeHolder.get(context))
                            WorkoutRunViewModel(
                              workoutId = workoutId,
                              workouts = graph.workouts,
                              catalog = graph.catalog,
                              timer = timer,
                              savedState = createSavedStateHandle(),
                              text = { resId -> context.getString(resId) },
                              reworker = graph.workoutReworker,
                              clock = graph.clock(),
                              appScope = graph.applicationScope,
                              dictation = graph.dictation,
                              speechModels = graph.speechModels,
                              // The app language, not the process default that lags behind it.
                              locale = {
                                graph.settings.resolvedLocales.value.firstOrNull()
                                  ?: Locale.getDefault()
                              },
                            )
                          }
                        },
                    ),
                  onOpenSummary = { id -> replaceTop(backStack, Destination.Summary(id)) },
                  onBack = { popIfNotRoot(backStack) },
                  workoutId = workoutId,
                )
              }
              entry<Destination.Summary> { key ->
                val graph = appGraph()
                val workoutId = key.workoutId
                SummaryRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            SummaryViewModel(
                              workoutId = workoutId,
                              workouts = graph.workouts,
                              journal = graph.coachJournalUpdater,
                              clock = graph.clock(),
                              zone = graph.zone(),
                              savedStateHandle = createSavedStateHandle(),
                              appScope = graph.applicationScope,
                              dictation = graph.dictation,
                              speechModels = graph.speechModels,
                              debriefRunnerFactory = graph.debriefRunnerFactory,
                              catalog = graph.catalog,
                              language = {
                                if (
                                  graph.settings.resolvedLocales.value.firstOrNull()?.language ==
                                    "ru"
                                ) {
                                  TextLanguage.RU
                                } else {
                                  TextLanguage.EN
                                }
                              },
                            )
                          }
                        },
                    ),
                  onDone = { backToHome(backStack) },
                )
              }
              entry<Destination.History>(metadata = TabTransitionMetadata) {
                val graph = appGraph()
                HistoryRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer { HistoryListViewModel(graph.workouts, graph.zone()) }
                        },
                    ),
                  progressViewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            ProgressViewModel(
                              workouts = graph.workouts,
                              catalog = graph.catalog,
                              clock = graph.clock(),
                              zone = graph.zone(),
                            )
                          }
                        },
                    ),
                  view = historyView,
                  onViewChange = { historyView = it },
                  onOpen = { id -> addIfNotTop(backStack, Destination.HistoryDetail(id)) },
                )
              }
              entry<Destination.HistoryDetail> { key ->
                val graph = appGraph()
                val workoutId = key.workoutId
                HistoryDetailRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            HistoryDetailViewModel(
                              workoutId,
                              graph.workouts,
                              graph.catalog,
                              graph.zone(),
                            )
                          }
                        },
                    ),
                  onBack = { popIfNotRoot(backStack) },
                )
              }
              entry<Destination.Progress> {
                val graph = appGraph()
                ProgressRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            ProgressViewModel(
                              workouts = graph.workouts,
                              catalog = graph.catalog,
                              clock = graph.clock(),
                              zone = graph.zone(),
                            )
                          }
                        },
                    ),
                  onBack = { popIfNotRoot(backStack) },
                )
              }
              entry<Destination.Catalog>(metadata = TabTransitionMetadata) {
                val graph = appGraph()
                CatalogRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            CatalogViewModel(
                              catalog = graph.catalog,
                              equipment = graph.equipment,
                              workouts = graph.workouts,
                              confirmer = graph.newExerciseConfirmer,
                            )
                          }
                        },
                    ),
                  onOpen = { id -> addIfNotTop(backStack, Destination.ExerciseDetail(id)) },
                )
              }
              entry<Destination.ExerciseDetail> { key ->
                val graph = appGraph()
                val exerciseId = key.exerciseId
                ExerciseDetailRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            ExerciseDetailViewModel(
                              exerciseId,
                              graph.catalog,
                              graph.workouts,
                              graph.zone(),
                            )
                          }
                        },
                    ),
                  onBack = { popIfNotRoot(backStack) },
                )
              }
              entry<Destination.Settings>(metadata = TabTransitionMetadata) {
                val graph = appGraph()
                SettingsRoute(
                  viewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            SettingsViewModel(
                              settings = graph.settings,
                              profile = graph.profile,
                              equipment = graph.equipment,
                              backup = graph.backup,
                              checker = graph.connectionChecker,
                              clients = graph.chatClients,
                              documents = graph.documentIo,
                              clock = graph.clock(),
                              zone = graph.zone(),
                              dictation = graph.dictation,
                              speechModels = graph.speechModels,
                              appScope = graph.applicationScope,
                              speechDownloads = graph.speechDownloads,
                              places = graph.places,
                              pool = graph.equipmentPool,
                              carried = graph.carriedEquipment,
                              geocoder = graph.geocoder,
                            )
                          }
                        },
                    ),
                )
              }
            },
        )
      }
    }
  }
}

@Preview
@Composable
private fun AppNavigationPreview() {
  AppTheme { AppNavigation() }
}
