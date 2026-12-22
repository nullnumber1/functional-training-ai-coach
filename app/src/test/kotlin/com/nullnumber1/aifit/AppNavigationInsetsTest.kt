package com.nullnumber1.aifit

import android.content.Context
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.R as CatalogR
import com.nullnumber1.aifit.features.checkin.R as CheckinR
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.NextWorkoutUi
import com.nullnumber1.aifit.features.checkin.today.TodayScreen
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import com.nullnumber1.aifit.features.history.R as HistoryR
import com.nullnumber1.aifit.features.onboarding.OnboardingContent
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import com.nullnumber1.aifit.features.onboarding.OnboardingUiState
import com.nullnumber1.aifit.features.onboarding.R as OnboardingR
import com.nullnumber1.aifit.features.settings.R as SettingsR
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryUiState
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.WorkoutPreviewScreen
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.ui.TimerUi
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen
import com.nullnumber1.aifit.navigation.Destination
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Edge-to-edge inset guard (#254): the outer Scaffold in [AppNavHost] must not eat the status bar
 * inset, so every screen draws its own background under the status bar from the first frame while
 * keeping its title strictly below the status bar.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class AppNavigationInsetsTest {

  @get:Rule val compose = createComposeRule()

  private var surface = Color.Unspecified
  private var primaryContainer = Color.Unspecified
  private var statusBarPx = 0

  @Test
  fun `Today tab draws TonalBackground under the status bar on the first frame`() {
    renderFirstFrame { AppNavHost(Destination.Home) }
    assertTonalInStatusBar()
  }

  @Test
  fun `History tab draws TonalBackground under the status bar and places its title below it`() {
    renderFirstFrame { AppNavHost(Destination.History) }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(label(HistoryR.string.history_title))
  }

  @Test
  fun `Exercises tab draws TonalBackground under the status bar and places its title below it`() {
    renderFirstFrame { AppNavHost(Destination.Catalog) }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(label(CatalogR.string.catalog_title))
  }

  @Test
  fun `Settings tab draws TonalBackground under the status bar and places its title below it`() {
    renderFirstFrame { AppNavHost(Destination.Settings) }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(label(SettingsR.string.settings_title))
  }

  @Test
  fun `Checkin route draws TonalBackground under the status bar and places its title below it`() {
    renderFirstFrame { AppNavHost(Destination.Checkin) }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(label(CheckinR.string.checkin_title))
  }

  @Test
  fun `Today screen without TopAppBar keeps its greeting below the status bar`() {
    renderFirstFrame {
      TodayScreen(
        state =
          TodayUiState.Ready(
            next = NextWorkoutUi("w1", "Full body strength", 45, emptyList(), false),
            daysSinceLast = 2,
            generating = false,
            error = null,
            dayPart = DayPart.Morning,
          ),
        onOpenNext = {},
        onCheckin = {},
        onGenerateWithoutCheckin = {},
        onOpenSettings = {},
        onRetry = {},
      )
    }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(label(CheckinR.string.today_greeting_morning))
  }

  @Test
  fun `Onboarding draws TonalBackground under the status bar and keeps content below it`() {
    renderFirstFrame {
      OnboardingContent(
        state = OnboardingUiState(step = OnboardingStep.Frequency),
        onEvent = {},
        onCheckConnection = {},
        onFinish = {},
      )
    }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(label(OnboardingR.string.onboarding_frequency_question))
  }

  @Test
  fun `WorkoutPreview draws TonalBackground under the status bar and places its title below it`() {
    val title = "Upper body strength"
    renderFirstFrame {
      WorkoutPreviewScreen(
        state =
          PreviewUiState.Content(
            title = title,
            rationale = "Balanced push and pull.",
            estimatedMinutes = 40,
            blocks = emptyList(),
            feedback = "",
            reworking = false,
            reworkError = null,
          ),
        onBack = {},
        onStart = {},
        onItemClick = { _, _ -> },
        onTimerClick = {},
        onAddItem = {},
        onConfirmSuggestion = { _, _ -> },
        feedbackField = rememberTextFieldState(),
        onRework = {},
        onDismissConfirmError = {},
      )
    }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(title)
  }

  @Test
  fun `WorkoutRun draws PhaseBackground under the status bar and places its header below it`() {
    renderFirstFrame {
      WorkoutRunScreen(
        state =
          RunScreenState.Ready(
            RunUiState(
              title = "Full body strength",
              blockIndex = 0,
              blockCount = 2,
              block =
                BlockUi(
                  index = 0,
                  kind = BlockKind.Strength,
                  format = BlockFormat.Sets,
                  timer = TimerSpec(null, null, null, null, null, null),
                  items = emptyList(),
                  note = null,
                  completed = false,
                  locked = false,
                ),
              timer = TimerUi(RunPhase.Work, 30.seconds, 0.5f, 1, 3, false),
              remainingMinutes = 20,
              timerAvailable = true,
              roundsCounted = 0,
              canCountRounds = false,
              canFinishEarly = false,
              isLastBlock = false,
            ),
          ),
        onStartPause = {},
        onNextBlock = {},
        onRoundTap = {},
        onFinish = {},
        onItemClick = {},
        onAdjust = {},
        onBack = {},
      )
    }
    val pixel = statusBarTopRightPixel()
    assertTrue(
      "Expected Work phase primaryContainer ($primaryContainer) in status bar, got $pixel " +
        "(surface=$surface)",
      colorDistance(pixel, primaryContainer) < colorDistance(pixel, surface) &&
        colorDistance(pixel, surface) > MIN_COLOR_DELTA,
    )
    assertHeadingBelowStatusBar()
  }

  @Test
  fun `Summary draws TonalBackground under the status bar and places its title below it`() {
    val title = "Morning strength"
    renderFirstFrame {
      SummaryScreen(
        state = SummaryUiState(workoutTitle = title),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = {},
        onDictate = {},
        onSave = {},
      )
    }
    assertTonalInStatusBar()
    assertTextBelowStatusBar(title)
  }

  @Test
  fun `switching tabs keeps TonalBackground under the status bar and the new title below it`() {
    renderFirstFrame { AppNavHost(Destination.Home) }
    assertTonalInStatusBar()

    compose.onAllNodesWithText(label(R.string.tab_history)).onFirst().performClick()
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()

    assertTonalInStatusBar()
    assertTextBelowStatusBar(label(HistoryR.string.history_title))
  }

  private fun renderFirstFrame(content: @Composable () -> Unit) {
    val density =
      ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
    statusBarPx = (STATUS_BAR_DP.value * density).toInt()
    val navBarPx = (NAV_BAR_DP.value * density).toInt()
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBarPx, 0, 0))
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navBarPx))
        .build()

    compose.mainClock.autoAdvance = false
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
          surface = MaterialTheme.colorScheme.surface
          primaryContainer = MaterialTheme.colorScheme.primaryContainer
          content()
        }
      }
    }
    compose.mainClock.advanceTimeByFrame()
  }

  private fun statusBarTopRightPixel(): Color {
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val x = (bitmap.width - SAMPLE_EDGE_OFFSET_PX).coerceAtLeast(0)
    val y = (statusBarPx / 2).coerceIn(0, bitmap.height - 1)
    return Color(bitmap.getPixel(x, y))
  }

  /**
   * [com.nullnumber1.aifit.core.ui.component.TonalBackground] places a `primaryContainer` radial
   * patch at the top-right corner, so a pixel in the top-right of the status bar must match that
   * tonal tint rather than the flat `surface` of an outer container.
   */
  private fun assertTonalInStatusBar() {
    val pixel = statusBarTopRightPixel()
    val expectedTonal = primaryContainer.copy(alpha = LIGHT_PATCH_ALPHA).compositeOver(surface)
    val distToSurface = colorDistance(pixel, surface)
    val distToTonal = colorDistance(pixel, expectedTonal)
    assertTrue(
      "Status bar pixel $pixel stayed flat surface ($surface); expected tonal tint near " +
        "$expectedTonal (distToSurface=$distToSurface, distToTonal=$distToTonal)",
      distToSurface > MIN_COLOR_DELTA && distToTonal < distToSurface,
    )
  }

  private fun assertTextBelowStatusBar(text: String) {
    val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue("Expected at least one node with text '$text'", nodes.isNotEmpty())
    nodes.forEach { node ->
      assertTrue(
        "Expected '$text' entirely below status bar ($statusBarPx px), " +
          "but top was ${node.boundsInRoot.top}",
        node.boundsInRoot.top >= statusBarPx.toFloat(),
      )
    }
  }

  private fun assertHeadingBelowStatusBar() {
    val bounds =
      compose
        .onAllNodes(
          SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
          useUnmergedTree = true,
        )
        .onFirst()
        .fetchSemanticsNode()
        .boundsInRoot
    assertTrue(
      "Expected heading entirely below status bar ($statusBarPx px), but top was ${bounds.top}",
      bounds.top >= statusBarPx.toFloat(),
    )
  }

  private fun colorDistance(a: Color, b: Color): Float {
    val dr = a.red - b.red
    val dg = a.green - b.green
    val db = a.blue - b.blue
    return sqrt(dr * dr + dg * dg + db * db)
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private companion object {
    val STATUS_BAR_DP = 48.dp
    val NAV_BAR_DP = 24.dp
    const val SAMPLE_EDGE_OFFSET_PX = 4
    const val LIGHT_PATCH_ALPHA = 0.85f
    const val MIN_COLOR_DELTA = 0.04f
  }
}
