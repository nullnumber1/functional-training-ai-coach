package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `every phase in both themes`() {
    var current by mutableStateOf(sampleRunState())
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    render({ current }, settings = { settings.value })
    RunPhase.entries.forEach { phase ->
      listOf(ThemeMode.Light, ThemeMode.Dark).forEach { theme ->
        current =
          when (phase) {
            RunPhase.Ready -> sampleRunState(withTimer = false)
            RunPhase.Rest -> sampleRestState()
            else -> sampleRunState(phase)
          }
        settings.value = ThemeSettings(mode = theme)
        compose.waitForIdle()
        val phaseName = if (phase == RunPhase.Ready) "ready_strength" else phase.name.lowercase()
        compose.assertScreenLayout()
        compose.assertContrastGuard()
        compose
          .onRoot()
          .captureRoboImage(
            "src/test/screenshots/run_${phaseName}_${theme.name.lowercase()}.png",
          )
        compose.assertContrastGuardAcrossThemes(settings)
      }
    }
  }

  @Test
  fun restartDialogLight() =
    captureDialog(
      R.string.run_restart_title,
      R.string.run_restart_body,
      R.string.run_restart_confirm,
      "run_restart_dialog_light",
    )

  @Test
  fun cancelDialogDark() =
    captureDialog(
      R.string.run_cancel_title,
      R.string.run_cancel_body,
      R.string.run_cancel_confirm,
      "run_cancel_dialog_dark",
      ThemeMode.Dark,
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun restartDialogLargeFontLight() =
    captureDialog(
      R.string.run_restart_title,
      R.string.run_restart_body,
      R.string.run_restart_confirm,
      "run_restart_dialog_large_font_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun cancelDialogLargeFontLight() =
    captureDialog(
      R.string.run_cancel_title,
      R.string.run_cancel_body,
      R.string.run_cancel_confirm,
      "run_cancel_dialog_large_font_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun strengthRestLargeFontLight() =
    capture(ThemeMode.Light, sampleRestState(), "run_rest_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun strengthRestLargeFontDark() =
    capture(ThemeMode.Dark, sampleRestState(), "run_rest_large_font_dark")

  /** A block with its own clock keeps the ring; a Sets block moves rest out of the hero card. */
  @Test
  fun `rest bar replaces the ring only in blocks without a timer`() {
    var current by
      mutableStateOf(
        sampleRestState().copy(block = sampleRestState().block.copy(format = BlockFormat.Emom)),
      )
    render({ current })
    compose.waitForIdle()
    compose.onNodeWithTag(RUN_TIMER_RING_TAG).assertIsDisplayed()
    compose.onNodeWithTag(REST_BAR_TAG).assertDoesNotExist()

    current = sampleRestState()
    compose.waitForIdle()
    compose.onNodeWithTag(REST_BAR_TAG).assertIsDisplayed()
    compose.onNodeWithTag(RUN_TIMER_RING_TAG).assertDoesNotExist()
  }

  /** Same wording as the ring: one node, no separate digits or units for TalkBack. */
  @Test
  fun `rest bar announces one phrase`() {
    val state =
      sampleRestState().copy(timer = sampleRestState().timer!!.copy(remaining = 2.seconds))
    render({ state })
    compose.waitForIdle()
    compose.onAllNodesWithContentDescription("Rest, 2 seconds remaining").assertCountEquals(1)
    compose.onAllNodesWithContentDescription("2 sec").assertCountEquals(0)
  }

  /** The bar reads m:ss, the same rounded clock the ring uses, without a padded minute. */
  @Test
  fun `rest bar clock keeps the m ss format`() {
    val clocks = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        Surface {
          RestBar(
            sampleRestState().timer,
            visible = true,
            onClockLayout = { clocks += it.layoutInput.text.toString() },
          )
        }
      }
    }
    compose.waitForIdle()
    assertTrue("1:15" in clocks, "clock texts: $clocks")
  }

  @Test fun loadingLight() = captureState(RunScreenState.Loading, "run_loading_light")

  @Test fun loadingDark() = captureState(RunScreenState.Loading, "run_loading_dark", ThemeMode.Dark)

  @Test
  fun errorLight() = captureState(RunScreenState.Error("Workout unavailable"), "run_error_light")

  @Test
  fun errorDark() =
    captureState(RunScreenState.Error("Workout unavailable"), "run_error_dark", ThemeMode.Dark)

  @Test
  fun readyWithCurrentPositionLight() =
    captureState(
      RunScreenState.Ready(sampleRunState().copy(itemIndex = 1)),
      "run_ready_item_index_light",
    )

  @Test
  fun readyWithCurrentPositionDark() =
    captureState(
      RunScreenState.Ready(sampleRunState().copy(itemIndex = 1)),
      "run_ready_item_index_dark",
      ThemeMode.Dark,
    )

  @Test
  fun readyWithMinutesLight() =
    captureState(
      RunScreenState.Ready(sampleRunState().copy(timer = minutesTimer())),
      "run_ready_minutes_light",
    )

  @Test
  fun readyWithMinutesDark() =
    captureState(
      RunScreenState.Ready(sampleRunState().copy(timer = minutesTimer())),
      "run_ready_minutes_dark",
      ThemeMode.Dark,
    )

  /** The list section calls plan items exercises, as the Today and preview blocks do. */
  @Test
  fun `list header names items as exercises`() {
    render({ sampleRunState() })
    compose.onNodeWithText("Exercises").assertIsDisplayed()
    compose.onNodeWithText("2").assertIsDisplayed()
  }

  @Test
  fun `hero follows the current item index`() {
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(sampleRunState().copy(itemIndex = 1), {}, {}, {}, {}, {}, {})
      }
    }
    compose.onAllNodes(hasText("Romanian deadlift")).assertCountEquals(2)
    compose.onAllNodes(hasText("Back squat")).assertCountEquals(1)
  }

  @Test
  fun `hero follows the third position in a three-item block`() {
    val third =
      ItemUi(
        2,
        "Walking lunge",
        Item("walking_lunge", null, null, null, null, null, null, null, null, null),
        false,
      )
    val state =
      sampleRunState()
        .copy(itemIndex = 2, block = sampleBlock().copy(items = sampleBlock().items + third))
    var exercise: TextLayoutResult? = null
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          state,
          {},
          {},
          {},
          {},
          {},
          {},
          onExerciseLayout = { exercise = it },
        )
      }
    }
    compose.waitForIdle()
    assertEquals("Walking lunge", checkNotNull(exercise).layoutInput.text.toString())
  }

  @Test
  fun `error state reports back`() {
    val events = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(
          RunScreenState.Error("Workout unavailable"),
          {},
          {},
          {},
          {},
          {},
          {},
          { events += "back" },
        )
      }
    }
    compose.onNodeWithText("Workout unavailable").assertIsDisplayed()
    compose.onNodeWithText(label(R.string.run_back)).performClick()
    assertEquals(listOf("back"), events)
  }

  @Test
  fun `loading state announces a loading indicator`() {
    compose.setContent {
      AppTheme { WorkoutRunScreen(RunScreenState.Loading, {}, {}, {}, {}, {}, {}, {}) }
    }
    compose.onNodeWithContentDescription(label(R.string.run_loading)).assertIsDisplayed()
  }

  /**
   * The current position gets the secondary container roles; the other rows keep plain onSurface
   * text on the island. The tonal fill is checked by the light and dark Ready screenshots.
   */
  @Test
  fun `current position text uses the secondary container on-color`() {
    var scheme: ColorScheme? = null
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        scheme = MaterialTheme.colorScheme
        WorkoutRunScreenContent(sampleRunState().copy(itemIndex = 1), {}, {}, {}, {}, {}, {})
      }
    }
    compose.waitForIdle()
    val colors = checkNotNull(scheme)
    // The name also appears in the hero; index 1 is the highlighted position row. The bottom bar
    // covers the lower part of the scroll viewport, so bring the row into the clear area first.
    compose.onAllNodes(hasText("Romanian deadlift"))[1].performScrollTo()
    // Lift the row above the bottom bar: performScrollTo aligns it with the viewport edge, which
    // the Rest button and toolbar now cover.
    compose.onNode(hasScrollAction()).performTouchInput {
      swipeUp(startY = height * 0.7f, endY = height * 0.45f)
    }
    compose.waitForIdle()
    assertEquals(colors.onSecondaryContainer, textColor("Romanian deadlift", 1))
    assertEquals(colors.secondaryContainer, rowBackground("Romanian deadlift", 1))
    // "Back squat" is now only in the list; the hero follows itemIndex.
    assertEquals(colors.onSurface, textColor("Back squat"))
    assertEquals(colors.surfaceContainer, rowBackground("Back squat"))
  }

  @Test
  fun amrapCounterLight() = capture(ThemeMode.Light, sampleAmrapState(), "run_amrap_counter_light")

  @Test
  fun `block header shows the kind without markup and the position only at the scale`() {
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(
          RunScreenState.Ready(sampleAmrapState().copy(blockCount = 3)),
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
    compose.onAllNodesWithText("Block 2 of 3").assertCountEquals(1)
    compose.onNodeWithText("Metcon").assertIsDisplayed()
    compose.onAllNodes(hasText("·", substring = true)).assertCountEquals(0)
  }

  /**
   * On a phase-tinted background the small caption must use that phase's on-role, never the muted
   * `onSurfaceVariant`: the latter is reserved for body text and larger (DESIGN.md, color rules).
   */
  @Test
  fun `block position uses the phase on-color instead of onSurfaceVariant`() {
    val expected = mutableMapOf<RunPhase, Color>()
    var variant = Color.Unspecified
    var current by mutableStateOf(sampleRunState(RunPhase.Work))
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        variant = MaterialTheme.colorScheme.onSurfaceVariant
        val phase = current.timer?.phase ?: RunPhase.Ready
        expected[phase] = phaseColors(phase).content
        WorkoutRunScreenContent(current, {}, {}, {}, {}, {}, {})
      }
    }
    RunPhase.entries.forEach { phase ->
      current =
        if (phase == RunPhase.Ready) sampleRunState(withTimer = false) else sampleRunState(phase)
      compose.waitForIdle()
      // The colour the caption is drawn with now, read from the text node itself.
      val results = mutableListOf<TextLayoutResult>()
      val laidOut =
        compose
          .onNodeWithText("Block ", substring = true)
          .fetchSemanticsNode()
          .config[SemanticsActions.GetTextLayoutResult]
          .action
          ?.invoke(results)
      assertEquals(true, laidOut, "phase $phase")
      val actual = results.single().layoutInput.style.color
      assertEquals(expected.getValue(phase), actual, "phase $phase")
      assertNotEquals(variant, actual, "phase $phase")
    }
  }

  @Test
  fun `timed block shows one chip and one phrase per duration`() {
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(
          RunScreenState.Ready(timedState()),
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

    compose.onAllNodesWithContentDescription("1 min 30 s").assertCountEquals(1)
    compose.onNodeWithContentDescription("1 min").assertDoesNotExist()
    compose.onNodeWithContentDescription("30 s").assertDoesNotExist()
    compose.onNodeWithText("1:30").assertDoesNotExist()
  }

  @Test
  fun amrapTimerParametersLight() =
    capture(ThemeMode.Light, timedState(), "run_amrap_timer_params_light")

  @Test
  fun amrapTimerParametersDark() =
    capture(ThemeMode.Dark, timedState(), "run_amrap_timer_params_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun amrapTimerParametersLargeFontLight() =
    capture(ThemeMode.Light, timedState(), "run_amrap_timer_params_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontLight() = capture(ThemeMode.Light, sampleRunState(), "run_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontScrolledLight() {
    render({ sampleRunState() })
    compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/run_large_font_scrolled_light.png")
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `large font wraps text without visual overflow`() {
    var title: TextLayoutResult? = null
    var exercise: TextLayoutResult? = null
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        WorkoutRunScreenContent(
          sampleRunState(),
          {},
          {},
          {},
          {},
          {},
          {},
          onTitleLayout = { title = it },
          onExerciseLayout = { exercise = it },
        )
      }
    }
    compose.waitForIdle()
    val titleLayout = checkNotNull(title)
    assertFalse(titleLayout.hasVisualOverflow)
    assertFalse(checkNotNull(exercise).hasVisualOverflow)
    assertTrue(titleLayout.lineCount >= 1)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `content scrolls clear of the floating toolbar`() {
    render({ sampleRunState() })
    compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
    compose.waitForIdle()
    val lastPosition = compose.onNodeWithText("Romanian deadlift").fetchSemanticsNode().boundsInRoot
    val action =
      compose.onNodeWithText(label(R.string.run_next_block)).fetchSemanticsNode().boundsInRoot
    assertTrue(lastPosition.bottom < action.top)
  }

  @Test
  fun `screen on flag is set and restored on disposal`() {
    val hostView = arrayOfNulls<View>(1)
    var mounted by mutableStateOf(true)
    compose.setContent {
      hostView[0] = LocalView.current
      AppTheme { if (mounted) KeepScreenOn() }
    }
    compose.waitForIdle()
    val view = checkNotNull(hostView[0])
    assertTrue(view.keepScreenOn)
    mounted = false
    compose.waitForIdle()
    assertFalse(view.keepScreenOn)
  }

  @Test
  fun `phase background and toolbar components`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        PhaseBackground(RunPhase.Work) {
          KeepScreenOn()
          RunToolbar(sampleAmrapState().copy(canFinishEarly = true), {}, {}, {}, {})
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/run_toolbar_light.png")
  }

  @Test
  fun `phase colors use the documented roles`() {
    val observed = mutableMapOf<RunPhase, Pair<Color, Color>>()
    var scheme: ColorScheme? = null
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        scheme = MaterialTheme.colorScheme
        RunPhase.entries.forEach {
          observed[it] = phaseColors(it).let { c -> c.container to c.content }
        }
      }
    }
    val colors = checkNotNull(scheme)
    assertEquals(colors.primaryContainer to colors.onPrimaryContainer, observed[RunPhase.Work])
    assertEquals(colors.tertiaryContainer to colors.onTertiaryContainer, observed[RunPhase.Rest])
    assertEquals(colors.surfaceContainerHighest to colors.onSurface, observed[RunPhase.Countdown])
    assertEquals(colors.surface to colors.onSurface, observed[RunPhase.Ready])
    assertEquals(colors.surface to colors.onSurface, observed[RunPhase.Finished])
  }

  @Test
  fun `toolbar actions and states report the right events`() {
    val events = mutableListOf<String>()
    var current by mutableStateOf(sampleRunState())
    render({ current }, events = events, logContent = { Text("Log slot") })
    compose.onNodeWithContentDescription(label(R.string.run_pause)).performClick()
    compose.onNodeWithContentDescription(label(R.string.run_adjust)).performClick()
    compose.onAllNodes(hasText("Back squat"))[0].performClick()
    compose.onNodeWithText(label(R.string.run_next_block)).performClick()
    // The log slot ends the scrolling content; the bottom controls sit outside the viewport.
    compose.onNodeWithText("Log slot").performScrollTo().assertIsDisplayed()

    current = sampleAmrapState().copy(canFinishEarly = true)
    compose.waitForIdle()
    compose.onNodeWithText(label(R.string.run_add_round)).performClick()
    compose.onNodeWithText(label(R.string.run_finish)).performClick()

    current = sampleRunState().copy(isLastBlock = true, canFinishEarly = true)
    compose.waitForIdle()
    // The last block has one finish control: it routes to the metcon result, not to the summary.
    compose.onNodeWithText(label(R.string.run_finish)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.run_finish_workout)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.run_finish_workout)).performClick()

    current = sampleRunState().copy(timer = sampleRunState().timer!!.copy(paused = true))
    compose.waitForIdle()
    compose.onNodeWithContentDescription(label(R.string.run_resume)).performClick()

    // A timed block whose clock is not currently showing still offers Start.
    current = sampleRunState(withTimer = false, timerAvailable = true)
    compose.waitForIdle()
    compose.onNodeWithContentDescription(label(R.string.run_start)).performClick()

    current = sampleRunState(RunPhase.Finished)
    compose.waitForIdle()
    compose.onNodeWithContentDescription(label(R.string.run_start)).performClick()

    assertEquals(
      listOf(
        "pause",
        "adjust",
        "item:0",
        "next",
        "round",
        "finish",
        "finish",
        "pause",
        "pause",
        "pause",
      ),
      events,
    )
  }

  /** The play control belongs only to formats the timer engine supports. */
  @Test
  fun `play control is present only for timed blocks`() {
    val events = mutableListOf<String>()
    var current by mutableStateOf(sampleAmrapState())
    render({ current }, events = events)
    compose.waitForIdle()
    compose.onNodeWithTag(RUN_START_PAUSE_TAG).assertIsDisplayed().performClick()
    assertEquals(listOf("pause"), events)

    // A Sets block keeps its rest bar, but no start or pause control, even while resting.
    current = sampleRestState()
    compose.waitForIdle()
    compose.onNodeWithTag(RUN_START_PAUSE_TAG).assertDoesNotExist()
    listOf(R.string.run_start, R.string.run_pause, R.string.run_resume).forEach { res ->
      compose.onAllNodesWithContentDescription(label(res)).assertCountEquals(0)
    }
    assertEquals(listOf("pause"), events)
  }

  /** One minute five seconds left: the ring must show "1 min" and "5 sec" as separate groups. */
  private fun minutesTimer() = sampleRunState().timer!!.copy(remaining = 65.seconds)

  /**
   * A 90-second AMRAP of bodyweight moves, 54 s left on the clock: the hero reads one chip "1 min
   * 30 s" that matches the ring.
   */
  private fun timedState(): RunUiState {
    val amrap = sampleAmrapState()
    return amrap.copy(
      block =
        amrap.block.copy(
          timer = TimerSpec(AMRAP_SEC, null, null, null, null, null),
          items =
            listOf(
              metconItem(0, "Burpee", "burpee", reps = 10),
              metconItem(1, "Air squat", "air_squat", reps = 15),
            ),
        ),
      timer = amrap.timer?.copy(remaining = AMRAP_LEFT_SEC.seconds, progress = AMRAP_LEFT_RATIO),
    )
  }

  private fun metconItem(index: Int, name: String, id: String, reps: Int) =
    ItemUi(index, name, Item(id, null, null, reps, null, null, null, null, null, null), false)

  private fun capture(mode: ThemeMode, state: RunUiState, name: String) {
    render({ state }, { mode })
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun captureDialog(
    title: Int,
    body: Int,
    confirm: Int,
    name: String,
    mode: ThemeMode = ThemeMode.Light,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface(Modifier.fillMaxWidth()) {
          RunConfirmationDialogContent(
            title = stringResource(title),
            body = stringResource(body),
            confirmLabel = stringResource(confirm),
            onConfirm = {},
            onDismiss = {},
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun captureState(state: RunScreenState, name: String, mode: ThemeMode = ThemeMode.Light) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { WorkoutRunScreen(state, {}, {}, {}, {}, {}, {}, {}) }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun textColor(text: String, index: Int = 0): Color {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      compose
        .onAllNodes(hasText(text))[index]
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    assertEquals(true, laidOut, "text $text")
    return results.single().layoutInput.style.color
  }

  /** Pixel at the row's left edge, clear of its text and chips. */
  private fun rowBackground(text: String, index: Int = 0): Color {
    val bitmap = compose.onAllNodes(hasText(text))[index].captureToImage().asAndroidBitmap()
    return Color(bitmap.getPixel(2, bitmap.height / 2))
  }

  private fun render(
    state: () -> RunUiState,
    mode: () -> ThemeMode = { ThemeMode.Light },
    events: MutableList<String> = mutableListOf(),
    logContent: @Composable () -> Unit = {},
    settings: () -> ThemeSettings = { ThemeSettings(mode = mode()) },
  ) {
    compose.setContent {
      AppTheme(settings()) {
        WorkoutRunScreen(
          RunScreenState.Ready(state()),
          { events += "pause" },
          { events += "next" },
          { events += "round" },
          { events += "finish" },
          { events += "item:$it" },
          { events += "adjust" },
          { events += "back" },
          logContent = logContent,
        )
      }
    }
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}

private const val AMRAP_SEC = 90
private const val AMRAP_LEFT_SEC = 54
private const val AMRAP_LEFT_RATIO = 0.4f
