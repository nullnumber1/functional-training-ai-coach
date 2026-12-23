package com.nullnumber1.aifit.features.workout.acceptance

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.PreviewActionTags
import com.nullnumber1.aifit.features.workout.preview.vm.FakeDictation
import com.nullnumber1.aifit.features.workout.preview.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheetEvent
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import java.io.IOException
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val PORTRAIT = "w411dp-h891dp-xxhdpi"
private const val WINDOW = "acceptance-window"
private const val FIRST = 0
private const val LAST = 3

/**
 * Acceptance tests of #708: the error of a failed "Add to catalog" is visible where the owner has
 * just tapped, also when a large font makes the feedback field scroll with the plan.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$PORTRAIT", fontScale = 2f)
class LargeFontConfirmErrorAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val savedState = SavedStateHandle()
  private val confirmer = FailingConfirmer()
  private val opened = mutableListOf<String>()
  private var viewModel by mutableStateOf(newViewModel())

  /** The preview also measures a copy of its actions that is never placed. */
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @After
  fun tearDown() {
    appScope.cancel()
  }

  // Acceptance criterion 1.
  @Test fun `the error of the first exercise is visible`() = assertErrorVisible(FIRST)

  @Test fun `the error of the last exercise is visible`() = assertErrorVisible(LAST)

  @Test
  @Config(qualifiers = "ru-$PORTRAIT")
  fun `the error of the first exercise is visible in Russian`() = assertErrorVisible(FIRST)

  @Test
  @Config(qualifiers = "ru-$PORTRAIT")
  fun `the error of the last exercise is visible in Russian`() = assertErrorVisible(LAST)

  // Acceptance criterion 2.
  @Test
  fun `the error is shown once when the feedback field is on the screen`() {
    open()
    fail(FIRST)

    compose.onNodeWithTag(PreviewActionTags.REWORK).performScrollTo()
    compose.waitForIdle()

    assertErrorOnce()
    assertAboveStart()
  }

  // Acceptance criterion 3.
  @Test
  fun `the plan does not move when the error appears`() {
    open()
    val before = askToAdd(FIRST)

    answer()

    assertErrorOnce()
    assertEquals(before, headerTop(FIRST), 1f, "the header of the first block")
  }

  // Acceptance criterion 4.
  @Test
  fun `Start and the last exercise stay reachable with the error`() {
    open()
    fail(FIRST)
    assertErrorOnce()

    add(LAST).performScrollTo()
    compose.waitForIdle()
    val last = add(LAST).fetchSemanticsNode()
    assertWhole(last, "the action of the last exercise")
    val error = nodes(error()).single().boundsInRoot
    assertTrue(last.boundsInRoot.bottom <= error.top, "the error $error covers the last exercise")

    assertWhole(start().fetchSemanticsNode(), "Start")
    start().performClick()
    compose.waitForIdle()
    assertEquals(listOf(PreviewVmFixtures.record.id), opened)
  }

  // Acceptance criterion 5.
  @Test
  @Config(fontScale = 1f)
  fun `the error stays visible at the normal font`() = assertErrorVisible(FIRST)

  @Test
  @Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi")
  fun `the error stays visible in a low window`() {
    open()
    fail(FIRST)

    assertErrorOnce()
  }

  // Break scenario 1.
  @Test
  fun `the error is still visible after the technique of an exercise`() {
    open()
    fail(FIRST)

    compose.runOnIdle { viewModel.onSheetEvent(PreviewSheetEvent.OpenTechnique(1, 0)) }
    compose.waitForIdle()
    assertNotNull(viewModel.sheet.value, "setup: the technique is open")
    compose.runOnIdle { viewModel.onSheetEvent(PreviewSheetEvent.Dismiss) }
    compose.waitForIdle()
    assertNull(viewModel.sheet.value, "setup: the technique is closed")

    assertErrorOnce()
  }

  // Break scenario 2.
  @Test
  fun `a restored preview has no error until the next failure`() {
    open()
    fail(FIRST)

    compose.runOnIdle { viewModel = newViewModel() }
    compose.waitForIdle()
    assertNoError()

    fail(FIRST)
    assertErrorOnce()
  }

  // Break scenario 4.
  @Test
  fun `two quick taps make one attempt and show one error`() {
    open()
    add(FIRST).performScrollTo()
    val tap = checkNotNull(add(FIRST).fetchSemanticsNode().config[SemanticsActions.OnClick].action)
    confirmer.gate = CompletableDeferred()

    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()
    answer()

    assertEquals(1, confirmer.attempts)
    assertErrorOnce()
  }

  @Test
  fun `a failure after Dismiss shows the error again`() {
    open()
    fail(FIRST)
    assertErrorOnce()

    compose.onNode(dismiss()).performClick()
    compose.waitForIdle()
    assertNoError()

    fail(FIRST)
    assertErrorOnce()
    assertEquals(2, confirmer.attempts)
  }

  // Break scenario 5.
  @Test
  @Config(qualifiers = "en-w891dp-h891dp-xxhdpi", fontScale = 1f)
  fun `the error stays visible when the font or the window changes`() {
    var font by mutableFloatStateOf(1f)
    var window by mutableStateOf(DpSize(411.dp, 891.dp))
    compose.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.WindowSize(window) then
          DeviceConfigurationOverride.FontScale(font),
      ) {
        Screen()
      }
    }
    compose.waitForIdle()
    fail(FIRST)
    assertErrorOnce()

    compose.runOnIdle { font = 2f }
    compose.waitForIdle()
    assertErrorOnce()

    compose.runOnIdle { window = DpSize(891.dp, 411.dp) }
    compose.waitForIdle()
    assertErrorOnce()

    compose.runOnIdle { window = DpSize(411.dp, 891.dp) }
    compose.waitForIdle()
    assertErrorOnce()

    compose.runOnIdle { font = 1f }
    compose.waitForIdle()
    assertErrorOnce()
  }

  private fun assertErrorVisible(block: Int) {
    open()
    assertNoError()

    fail(block)

    assertErrorOnce()
    assertAboveStart()
    compose.assertScreenLayout()
  }

  private fun assertNoError() = assertEquals(0, nodes(error()).size, "errors on the screen")

  private fun assertErrorOnce() {
    val errors = nodes(error())
    assertEquals(1, errors.size, "errors on the screen")
    assertWhole(errors.single(), "the error")
    val dismissals = nodes(dismiss())
    assertEquals(1, dismissals.size, "Dismiss on the screen")
    assertWhole(dismissals.single(), "Dismiss")
  }

  private fun assertAboveStart() {
    val error = nodes(error()).single().boundsInRoot
    val start = start().fetchSemanticsNode().boundsInRoot
    assertTrue(error.bottom <= start.top, "the error $error is not above Start $start")
  }

  private fun assertWhole(node: SemanticsNode, what: String) {
    val bounds = node.boundsInRoot
    val window = window()
    assertTrue(
      bounds.height >= node.size.height - 1f && bounds.width >= node.size.width - 1f,
      "$what is cut: $bounds of ${node.size}",
    )
    assertTrue(
      bounds.top >= window.top - 1f && bounds.bottom <= window.bottom + 1f,
      "$what is outside $window: $bounds",
    )
  }

  /** The owner scrolls to the exercise and taps; the storage answers later with a failure. */
  private fun fail(block: Int) {
    val before = askToAdd(block)
    check(before.isFinite()) { "setup: no plan" }
    answer()
  }

  /** Taps "Add to catalog" and returns the place of the block before the answer. */
  private fun askToAdd(block: Int): Float {
    val attempts = confirmer.attempts
    confirmer.gate = CompletableDeferred()
    add(block).performScrollTo()
    compose.waitForIdle()
    add(block).performClick()
    compose.waitForIdle()
    assertEquals(attempts + 1, confirmer.attempts, "setup: attempts")
    return headerTop(block)
  }

  private fun answer() {
    compose.runOnIdle { check(confirmer.gate.complete(Unit)) { "setup: answered twice" } }
    compose.waitForIdle()
  }

  private fun headerTop(block: Int): Float =
    compose
      .onNode(isHeading() and hasAnyAncestor(hasTestTag(PreviewActionTags.block(block))))
      .fetchSemanticsNode()
      .positionInRoot
      .y

  private fun window(): Rect = compose.onNodeWithTag(WINDOW).fetchSemanticsNode().boundsInRoot

  private fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
    compose.onAllNodes(matcher).fetchSemanticsNodes()

  private fun error(): SemanticsMatcher = hasText(label(R.string.preview_confirm_error)) and placed

  private fun dismiss(): SemanticsMatcher =
    hasContentDescription(label(R.string.preview_dismiss_confirm_error)) and
      hasClickAction() and
      placed

  private fun add(block: Int): SemanticsNodeInteraction =
    compose.onNode(
      hasText(label(R.string.preview_add_to_catalog)) and
        hasClickAction() and
        hasAnyAncestor(hasTestTag(PreviewActionTags.block(block))),
    )

  private fun start(): SemanticsNodeInteraction =
    compose.onNode(
      hasText(label(R.string.preview_start_workout)) and hasClickAction() and placed,
    )

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun open() {
    compose.setContent { Screen() }
    compose.waitForIdle()
  }

  @Composable
  private fun Screen() {
    AppTheme {
      Surface {
        Box(Modifier.fillMaxSize().testTag(WINDOW)) {
          val current = viewModel
          key(current) { WorkoutPreviewRoute(current, onBack = {}, onOpenRun = { opened += it }) }
        }
      }
    }
  }

  private fun newViewModel() =
    WorkoutPreviewViewModel(
      workoutId = PreviewVmFixtures.record.id,
      workouts = SuggestedWorkouts,
      catalog = PreviewVmFixtures.catalog,
      reworker = PreviewVmFixtures.reworker,
      confirmer = confirmer,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      savedState = savedState,
    )
}

/** Every write fails, but only when the test lets it answer. */
private class FailingConfirmer : NewExerciseConfirmer {
  var gate = CompletableDeferred<Unit>()
  var attempts = 0
    private set

  override suspend fun confirm(workoutId: String, blockIndex: Int, itemIndex: Int): ExerciseId {
    attempts++
    gate.await()
    throw IOException("synthetic catalog failure")
  }
}

/** Four blocks; the coach suggests a new exercise in the first and in the last one. */
private object SuggestedWorkouts : WorkoutRepository by PreviewVmFixtures.workouts {
  private val record =
    PreviewVmFixtures.record.copy(
      plan =
        PreviewVmFixtures.record.plan.copy(
          blocks =
            listOf(
              block(item(suggested = "Bird dog")),
              block(item(suggested = null)),
              block(item(suggested = null)),
              block(item(suggested = "Dead bug")),
            ),
        ),
    )

  override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(record.takeIf { it.id == id })

  override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }

  private fun block(item: Item) =
    Block(
      BlockKind.Strength,
      BlockFormat.Sets,
      TimerSpec(null, null, null, null, null, null),
      listOf(item),
      null,
    )

  private fun item(suggested: String?) =
    Item(
      exerciseId = if (suggested == null) "back-squat" else null,
      newExercise =
        suggested?.let { NewExercise(it, MovementPattern.Core, emptyList(), "Synthetic movement") },
      sets = 3,
      reps = 8,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = null,
      restSec = null,
      note = null,
    )
}
