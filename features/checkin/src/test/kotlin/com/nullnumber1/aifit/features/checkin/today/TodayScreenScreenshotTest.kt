package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.generation.GenerationProgress
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  // The block row measures an unplaced copy of itself; only the placed nodes are on screen.
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val originalScale = animatorDurationScale(resolver)

  // Infinite animations would make a golden depend on the captured frame.
  @Before
  fun pinMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, originalScale)
  }

  @Test fun loadingLight() = capture(TodayUiState.Loading, ThemeMode.Light, "today_loading_light")

  @Test fun loadingDark() = capture(TodayUiState.Loading, ThemeMode.Dark, "today_loading_dark")

  @Test
  fun readErrorLight() = capture(TodayUiState.Error, ThemeMode.Light, "today_read_error_light")

  @Test fun readErrorDark() = capture(TodayUiState.Error, ThemeMode.Dark, "today_read_error_dark")

  @Test
  fun needsSetupLight() =
    capture(TodayUiState.NeedsSetup, ThemeMode.Light, "today_needs_setup_light")

  @Test
  fun needsSetupDark() = capture(TodayUiState.NeedsSetup, ThemeMode.Dark, "today_needs_setup_dark")

  @Test fun readyLight() = capture(ready(nextWorkout), ThemeMode.Light, "today_ready_light")

  @Test fun readyDark() = capture(ready(nextWorkout), ThemeMode.Dark, "today_ready_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources in every state`() {
    val current = mutableStateOf<TodayUiState>(TodayUiState.Loading)
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface { TodayScreen(current.value, {}, {}, {}, {}, {}) }
      }
    }
    listOf(
        "loading" to TodayUiState.Loading,
        "read error" to TodayUiState.Error,
        "needs setup" to TodayUiState.NeedsSetup,
        "ready" to ready(nextWorkout),
        "no workout" to ready(),
        "no workouts" to ready(days = null),
        "first workout" to ready(nextWorkout, days = null),
        "first workout in progress" to ready(nextWorkout.copy(inProgress = true), days = null),
        "workout today" to ready(nextWorkout, days = 0),
        "generating" to ready(generating = true),
        "generating late" to ready(generating = true, late = true),
        "generation error" to ready(error = GenerationErrorKind.Offline),
        "generation error with workout" to
          ready(next = nextWorkout, error = GenerationErrorKind.Offline),
        "unfinished" to ready(unfinishedWorkout),
        "long data" to ready(longWorkout),
      )
      .forEach { (name, state) ->
        current.value = state
        compose.waitForIdle()
        try {
          assertAllTextFromResources(
            compose,
            allow = { text ->
              // Synthetic workout titles, AI-generated content, not app copy.
              text == nextWorkout.title ||
                text == longWorkout.title ||
                // A stored start date formatted by java.time, not app copy.
                text ==
                  AppDateFormatter(Locale.ENGLISH)
                    .short(requireNotNull(unfinishedWorkout.unfinishedStart)) ||
                // Block count in its own Text; the label beside it comes from resources.
                text == nextWorkout.blocks.size.toString()
            },
          )
        } catch (failure: IllegalStateException) {
          throw IllegalStateException("State '$name': ${failure.message}", failure)
        }
      }
  }

  @Test
  @Config(fontScale = 2f)
  fun readyLargeFontLight() =
    capture(ready(nextWorkout), ThemeMode.Light, "today_ready_large_font_light")

  @Test
  @Config(fontScale = 2f)
  fun readyLargeFontDark() =
    capture(ready(nextWorkout), ThemeMode.Dark, "today_ready_large_font_dark")

  @Test
  fun unfinishedLight() =
    capture(ready(unfinishedWorkout), ThemeMode.Light, "today_unfinished_light")

  @Test
  fun unfinishedDark() = capture(ready(unfinishedWorkout), ThemeMode.Dark, "today_unfinished_dark")

  @Test
  @Config(fontScale = 2f)
  fun unfinishedLargeFontLight() =
    capture(ready(unfinishedWorkout), ThemeMode.Light, "today_unfinished_large_font_light")

  @Test
  @Config(fontScale = 2f)
  fun unfinishedLargeFontDark() =
    capture(ready(unfinishedWorkout), ThemeMode.Dark, "today_unfinished_large_font_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun unfinishedRussian() =
    capture(ready(unfinishedWorkout), ThemeMode.Light, "today_unfinished_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun unfinishedRussianDark() =
    capture(ready(unfinishedWorkout), ThemeMode.Dark, "today_unfinished_ru_dark_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun unfinishedRussianLargeFont() =
    capture(ready(unfinishedWorkout), ThemeMode.Light, "today_unfinished_ru_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun unfinishedRussianDarkLargeFont() =
    capture(ready(unfinishedWorkout), ThemeMode.Dark, "today_unfinished_ru_dark_font_2")

  @Test fun noWorkoutLight() = capture(ready(), ThemeMode.Light, "today_no_workout_light")

  @Test fun noWorkoutDark() = capture(ready(), ThemeMode.Dark, "today_no_workout_dark")

  @Test
  @Config(fontScale = 2f)
  fun noWorkoutLargeFontLight() = capture(ready(), ThemeMode.Light, "today_no_workout_en_font_2")

  @Test
  @Config(fontScale = 2f)
  fun noWorkoutLargeFontDark() = capture(ready(), ThemeMode.Dark, "today_no_workout_en_dark_font_2")

  @Test
  fun noWorkoutNeverTrainedEnglish() =
    capture(ready(days = null), ThemeMode.Light, "today_no_workout_never_en_font_1")

  @Test
  @Config(fontScale = 2f)
  fun noWorkoutNeverTrainedEnglishLargeFont() =
    capture(ready(days = null), ThemeMode.Light, "today_no_workout_never_en_font_2")

  @Test
  fun noWorkoutTodayEnglish() =
    capture(ready(days = 0), ThemeMode.Light, "today_no_workout_today_en_font_1")

  @Test
  @Config(fontScale = 2f)
  fun noWorkoutTodayEnglishLargeFont() =
    capture(ready(days = 0), ThemeMode.Light, "today_no_workout_today_en_font_2")

  @Test
  fun workoutTodayLight() = capture(ready(days = 0), ThemeMode.Light, "today_workout_today_light")

  @Test
  fun workoutTodayDark() = capture(ready(days = 0), ThemeMode.Dark, "today_workout_today_dark")

  @Test
  fun generatingLight() =
    capture(ready(generating = true), ThemeMode.Light, "today_generating_light")

  @Test
  fun generatingDark() = capture(ready(generating = true), ThemeMode.Dark, "today_generating_dark")

  @Test
  fun generatingLateLight() =
    capture(ready(generating = true, late = true), ThemeMode.Light, "today_generating_late_light")

  @Test
  fun generatingLateDark() =
    capture(ready(generating = true, late = true), ThemeMode.Dark, "today_generating_late_dark")

  @Test
  fun errorLight() =
    capture(ready(error = GenerationErrorKind.Offline), ThemeMode.Light, "today_error_light")

  @Test
  fun errorDark() =
    capture(ready(error = GenerationErrorKind.Offline), ThemeMode.Dark, "today_error_dark")

  @Test
  @Config(fontScale = 2f)
  fun errorLargeFontLight() =
    capture(ready(error = GenerationErrorKind.Offline), ThemeMode.Light, "today_error_font_2_light")

  @Test
  @Config(fontScale = 2f)
  fun errorLargeFontDark() =
    capture(ready(error = GenerationErrorKind.Offline), ThemeMode.Dark, "today_error_font_2_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun errorRussianLight() =
    capture(
      ready(error = GenerationErrorKind.Offline),
      ThemeMode.Light,
      "today_error_ru_font_1_light",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun errorRussianDark() =
    capture(
      ready(error = GenerationErrorKind.Offline),
      ThemeMode.Dark,
      "today_error_ru_font_1_dark",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun errorRussianLargeFontLight() =
    capture(
      ready(error = GenerationErrorKind.Offline),
      ThemeMode.Light,
      "today_error_ru_font_2_light",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun errorRussianLargeFontDark() =
    capture(
      ready(error = GenerationErrorKind.Offline),
      ThemeMode.Dark,
      "today_error_ru_font_2_dark",
    )

  @Test
  fun errorWithWorkoutLight() =
    capture(
      ready(next = nextWorkout, error = GenerationErrorKind.Offline),
      ThemeMode.Light,
      "today_error_with_workout_light",
    )

  @Test
  fun errorWithWorkoutDark() =
    capture(
      ready(next = nextWorkout, error = GenerationErrorKind.Offline),
      ThemeMode.Dark,
      "today_error_with_workout_dark",
    )

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun compactInProgressLight() {
    capture(
      ready(nextWorkout.copy(inProgress = true)),
      ThemeMode.Light,
      "today_compact_in_progress_light",
    )
    val hero =
      compose
        .onNode(
          hasText(label(R.string.today_workout_of_the_day)) and placed,
          useUnmergedTree = true,
        )
        .fetchSemanticsNode()
        .boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "Workout of the day starts below the compact viewport: $hero",
      hero.top < screen.height.toFloat(),
    )
  }

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun compactFirstWorkoutLight() =
    capture(ready(nextWorkout, days = null), ThemeMode.Light, "today_compact_first_workout_light")

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun compactGenerationErrorLight() =
    capture(
      ready(next = nextWorkout, error = GenerationErrorKind.Offline),
      ThemeMode.Light,
      "today_compact_generation_error_light",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun readyRussian() = capture(ready(nextWorkout), ThemeMode.Light, "today_ready_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun readyRussianLargeFont() {
    capture(ready(nextWorkout), ThemeMode.Light, "today_ready_ru_font_2")
    // At this scale the secondary actions move to the end of the scroll, below the fold.
    listOf(
        label(R.string.today_greeting_evening),
        quantity(R.plurals.today_last_workout_days, 5),
        label(R.string.today_workout_of_the_day),
        label(R.string.today_start),
      )
      .forEach { assertWithinScreen(it) }
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun readyRussianLongData() =
    capture(ready(longWorkout), ThemeMode.Light, "today_ready_ru_long_data_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun readyRussianLongDataLargeFont() =
    capture(ready(longWorkout), ThemeMode.Light, "today_ready_ru_long_data_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun readyBlocksRussian() =
    captureScrolledToBlocks(ready(nextWorkout), ThemeMode.Light, "today_blocks_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun readyBlocksRussianLargeFont() =
    captureScrolledToBlocks(ready(nextWorkout), ThemeMode.Light, "today_blocks_ru_font_2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `block section title starts at the first card edge`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface { TodayScreen(ready(nextWorkout), {}, {}, {}, {}, {}) }
      }
    }
    compose.onAllNodes(hasTestTag(BlockRowTags.ROOT))[0].performScrollTo()
    val title =
      compose
        .onNode(hasText(label(R.string.today_blocks)) and placed, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val card =
      compose
        .onAllNodes(hasTestTag(BlockRowTags.ROOT) and placed, useUnmergedTree = true)[0]
        .fetchSemanticsNode()
        .boundsInRoot
    assertSameStartEdge("Block section title", title, card)
  }

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi")
  fun readyBlocksRussianNarrow() =
    captureScrolledToBlocks(ready(mobilityWorkout), ThemeMode.Light, "today_blocks_ru_w360_font_1")

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun readyBlocksRussianNarrowLargeFont() =
    captureScrolledToBlocks(ready(mobilityWorkout), ThemeMode.Light, "today_blocks_ru_w360_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun noWorkoutRussian() = capture(ready(days = 21), ThemeMode.Light, "today_no_workout_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun noWorkoutRussianLargeFont() =
    capture(ready(days = 21), ThemeMode.Light, "today_no_workout_ru_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun noWorkoutRussianDark() =
    capture(ready(days = 21), ThemeMode.Dark, "today_no_workout_ru_dark_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun noWorkoutRussianDarkLargeFont() =
    capture(ready(days = 21), ThemeMode.Dark, "today_no_workout_ru_dark_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun noWorkoutNeverTrainedRussian() =
    capture(ready(days = null), ThemeMode.Light, "today_no_workout_never_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun noWorkoutNeverTrainedRussianLargeFont() =
    capture(ready(days = null), ThemeMode.Light, "today_no_workout_never_ru_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun noWorkoutTodayRussian() =
    capture(ready(days = 0), ThemeMode.Light, "today_no_workout_today_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun noWorkoutTodayRussianLargeFont() =
    capture(ready(days = 0), ThemeMode.Light, "today_no_workout_today_ru_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun readErrorRussian() =
    capture(TodayUiState.Error, ThemeMode.Light, "today_read_error_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun readErrorRussianLargeFont() =
    capture(TodayUiState.Error, ThemeMode.Light, "today_read_error_ru_font_2")

  @Test
  fun generationProgressConnectingEnFont1() =
    captureProgress(
      ProgressState.Connecting,
      ThemeMode.Light,
      "generation_progress_connecting_en_font_1",
    )

  @Test
  @Config(fontScale = 2f)
  fun generationProgressConnectingEnFont2() =
    captureProgress(
      ProgressState.Connecting,
      ThemeMode.Light,
      "generation_progress_connecting_en_font_2",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun generationProgressConnectingRuFont1() =
    captureProgress(
      ProgressState.Connecting,
      ThemeMode.Light,
      "generation_progress_connecting_ru_font_1",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun generationProgressConnectingRuFont2() =
    captureProgress(
      ProgressState.Connecting,
      ThemeMode.Light,
      "generation_progress_connecting_ru_font_2",
    )

  @Test
  fun generationProgressReceivingEnFont1() =
    captureProgress(
      ProgressState.Receiving,
      ThemeMode.Light,
      "generation_progress_receiving_en_font_1",
    )

  @Test
  @Config(fontScale = 2f)
  fun generationProgressReceivingEnFont2() =
    captureProgress(
      ProgressState.Receiving,
      ThemeMode.Light,
      "generation_progress_receiving_en_font_2",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun generationProgressReceivingRuFont1() =
    captureProgress(
      ProgressState.Receiving,
      ThemeMode.Light,
      "generation_progress_receiving_ru_font_1",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun generationProgressReceivingRuFont2() =
    captureProgress(
      ProgressState.Receiving,
      ThemeMode.Light,
      "generation_progress_receiving_ru_font_2",
    )

  @Test
  fun generationProgressBlocksReadyEnFont1() =
    captureProgress(
      ProgressState.BlocksReady,
      ThemeMode.Light,
      "generation_progress_blocks_ready_en_font_1",
    )

  @Test
  @Config(fontScale = 2f)
  fun generationProgressBlocksReadyEnFont2() =
    captureProgress(
      ProgressState.BlocksReady,
      ThemeMode.Light,
      "generation_progress_blocks_ready_en_font_2",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun generationProgressBlocksReadyRuFont1() =
    captureProgress(
      ProgressState.BlocksReady,
      ThemeMode.Light,
      "generation_progress_blocks_ready_ru_font_1",
    )

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun generationProgressBlocksReadyRuFont2() =
    captureProgress(
      ProgressState.BlocksReady,
      ThemeMode.Light,
      "generation_progress_blocks_ready_ru_font_2",
    )

  @Test
  fun generationProgressBlocksReadyDarkEnFont1() =
    captureProgress(
      ProgressState.BlocksReady,
      ThemeMode.Dark,
      "generation_progress_blocks_ready_dark_en_font_1",
    )

  @Test
  fun generationProgressLateEnFont1() =
    captureProgress(ProgressState.Late, ThemeMode.Light, "generation_progress_late_en_font_1")

  @Test
  @Config(fontScale = 2f)
  fun generationProgressLateEnFont2() =
    captureProgress(ProgressState.Late, ThemeMode.Light, "generation_progress_late_en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun generationProgressLateRuFont1() =
    captureProgress(ProgressState.Late, ThemeMode.Light, "generation_progress_late_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun generationProgressLateRuFont2() =
    captureProgress(ProgressState.Late, ThemeMode.Light, "generation_progress_late_ru_font_2")

  private enum class ProgressState {
    Connecting,
    Receiving,
    BlocksReady,
    Late,
  }

  private fun captureProgress(state: ProgressState, mode: ThemeMode, name: String) {
    val progress =
      when (state) {
        ProgressState.Connecting,
        ProgressState.Late -> WorkoutStreamProgress(WorkoutStreamStage.Connecting)
        ProgressState.Receiving ->
          WorkoutStreamProgress(WorkoutStreamStage.Receiving, receivedChars = 432)
        ProgressState.BlocksReady ->
          WorkoutStreamProgress(
            WorkoutStreamStage.Receiving,
            receivedChars = 540,
            completedBlocks = 2,
          )
      }
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          GenerationProgress(
            late = state == ProgressState.Late,
            onCancel = {},
            progress = progress,
            elapsedSeconds = if (state == ProgressState.Connecting) 4 else 12,
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun quantity(id: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(id, count, count)

  private fun assertSameStartEdge(name: String, title: Rect, card: Rect) {
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "$name starts at ${title.left} while the first card starts at ${card.left}",
      abs(title.left - card.left) <= tolerance,
    )
  }

  private fun assertWithinScreen(text: String) {
    val bounds =
      compose
        .onNode(hasText(text) and placed, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "$text is clipped horizontally: $bounds",
      bounds.left >= 0f && bounds.right <= screen.width.toFloat(),
    )
    assertTrue(
      "$text is clipped vertically: $bounds",
      bounds.top >= 0f && bounds.bottom <= screen.height.toFloat(),
    )
  }

  private val nextWorkout =
    NextWorkoutUi(
      "synthetic-workout",
      "Air Runner Intervals",
      45,
      listOf(
        BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3),
        BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
        BlockLine(BlockKind.Metcon, BlockFormat.Intervals, 4),
      ),
      false,
    )

  private val unfinishedWorkout =
    NextWorkoutUi(
      "synthetic-unfinished",
      "Air Runner Intervals",
      45,
      nextWorkout.blocks,
      true,
      unfinishedStart = LocalDate.of(2026, 12, 9),
    )

  private val longWorkout =
    NextWorkoutUi(
      "synthetic-workout-long",
      "Интервальная тренировка на беговой дорожке с гантелями",
      45,
      nextWorkout.blocks,
      false,
    )

  private val mobilityWorkout =
    NextWorkoutUi(
      "synthetic-workout-mobility",
      "Интервальная тренировка на беговой дорожке с гантелями",
      45,
      listOf(
        BlockLine(BlockKind.Mobility, BlockFormat.Flow, 3),
        BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
        BlockLine(BlockKind.Metcon, BlockFormat.Intervals, 4),
      ),
      false,
    )

  private fun ready(
    next: NextWorkoutUi? = null,
    days: Int? = 5,
    generating: Boolean = false,
    error: GenerationErrorKind? = null,
    late: Boolean = false,
  ) = TodayUiState.Ready(next, days, generating, error, DayPart.Evening, late)

  private fun capture(state: TodayUiState, mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun captureScrolledToBlocks(state: TodayUiState, mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } }
    }
    val chip =
      label(CoreR.string.value_with_unit)
        .format(
          "3",
          ApplicationProvider.getApplicationContext<Context>()
            .resources
            .getQuantityString(CoreR.plurals.stat_unit_exercises, 3, 3),
        )
    compose.onNode(hasContentDescription(chip) and placed, useUnmergedTree = true).performScrollTo()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
