package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TIMER_RING_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen
import com.nullnumber1.aifit.features.workout.run.ui.sampleAmrapState
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val PAUSE_PHONE = "w411dp-h891dp-xxhdpi"
private const val PAUSE_NARROW = "w320dp-h891dp-xxhdpi"
private const val PAUSE_LOW = "w891dp-h411dp-land-xxhdpi"

/** Acceptance tests of #716, part 3, criterion 4: the paused run screen in every window. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$PAUSE_PHONE")
class PausedClockLayoutAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `English phone`() = assertPausedLayout("Paused")

  @Test @Config(fontScale = 2f) fun `English phone at double font`() = assertPausedLayout("Paused")

  @Test @Config(qualifiers = "ru-$PAUSE_PHONE") fun `Russian phone`() = assertPausedLayout("Пауза")

  @Test
  @Config(qualifiers = "ru-$PAUSE_PHONE", fontScale = 2f)
  fun `Russian phone at double font`() = assertPausedLayout("Пауза")

  @Test
  @Config(qualifiers = "en-$PAUSE_NARROW")
  fun `English narrow window`() = assertPausedLayout("Paused")

  @Test
  @Config(qualifiers = "en-$PAUSE_NARROW", fontScale = 2f)
  fun `English narrow window at double font`() = assertPausedLayout("Paused")

  @Test
  @Config(qualifiers = "ru-$PAUSE_NARROW")
  fun `Russian narrow window`() = assertPausedLayout("Пауза")

  @Test
  @Config(qualifiers = "ru-$PAUSE_NARROW", fontScale = 2f)
  fun `Russian narrow window at double font`() = assertPausedLayout("Пауза")

  @Test
  @Config(qualifiers = "en-$PAUSE_LOW")
  fun `English low window`() = assertPausedLayout("Paused")

  @Test
  @Config(qualifiers = "en-$PAUSE_LOW", fontScale = 2f)
  fun `English low window at double font`() = assertPausedLayout("Paused")

  @Test
  @Config(qualifiers = "ru-$PAUSE_LOW")
  fun `Russian low window`() = assertPausedLayout("Пауза")

  @Test
  @Config(qualifiers = "ru-$PAUSE_LOW", fontScale = 2f)
  fun `Russian low window at double font`() = assertPausedLayout("Пауза")

  private fun assertPausedLayout(caption: String) {
    val running = sampleAmrapState()
    val state = running.copy(timer = running.timer?.copy(paused = true))
    compose.setContent {
      AppTheme {
        Surface { WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {}) }
      }
    }
    compose.waitForIdle()

    val captions =
      compose
        .onAllNodes(
          hasText(caption) and hasAnyAncestor(hasTestTag(RUN_TIMER_RING_TAG)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
    assertEquals(
      1,
      captions.size,
      "captions \"$caption\" in ${RunControlsStage.clockTexts(compose)}",
    )
    val layouts = mutableListOf<TextLayoutResult>()
    val action = captions.single().config[SemanticsActions.GetTextLayoutResult].action
    assertTrue(action?.invoke(layouts) == true, "setup: the text is laid out")
    assertTrue(layouts.isNotEmpty(), "setup: the caption has no layout")
    layouts.forEach { layout ->
      assertEquals(1, layout.lineCount, "lines of \"$caption\"")
      assertFalse(layout.hasVisualOverflow, "\"$caption\" is clipped")
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }
}
