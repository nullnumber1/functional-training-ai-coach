package com.nullnumber1.aifit.features.checkin.acceptance

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.vm.FakeGenerator
import com.nullnumber1.aifit.features.checkin.vm.workout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val NORMAL = "w411dp-h891dp-xxhdpi"

/** Lower than 480 dp: every action is at the end of the scroll. */
private const val LOW = "w891dp-h411dp-land-xxhdpi"

private const val ONGOING_ID = "ongoing"

/**
 * Acceptance tests of #699 on the connected Today: part 1, and criterion 1 of part 2. The storage
 * and the ways to a start outside Today are tested in the app module.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$NORMAL")
class TodayDuringWorkoutAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val ongoing =
    workout(
      ONGOING_ID,
      status = WorkoutStatus.InProgress,
      startedAt = Instant.parse("2026-12-06T11:40:00Z"),
    )
  private val generated = workout("generated")

  @Test fun `Start a run is disabled during a workout`() = assertRunDisabled()

  @Test
  @Config(qualifiers = "en-$LOW")
  fun `Start a run is disabled during a workout in a low window`() = assertRunDisabled()

  @Test
  @Config(fontScale = 1.5f)
  fun `Start a run is disabled during a workout with a large font`() = assertRunDisabled()

  @Test fun `Generate is disabled with a reason`() = assertGenerateDisabled("finish", "cancel")

  @Test
  @Config(qualifiers = "en-$LOW")
  fun `Generate is disabled with a reason in a low window`() =
    assertGenerateDisabled("finish", "cancel")

  @Test
  @Config(fontScale = 1.5f)
  fun `Generate is disabled with a reason with a large font`() =
    assertGenerateDisabled("finish", "cancel")

  @Test
  @Config(qualifiers = "ru-$NORMAL")
  fun `Generate is disabled with a Russian reason`() = assertGenerateDisabled("заверш", "отмен")

  @Test
  @Config(qualifiers = "ru-$LOW")
  fun `Generate is disabled with a Russian reason in a low window`() =
    assertGenerateDisabled("заверш", "отмен")

  @Test
  @Config(qualifiers = "ru-$NORMAL", fontScale = 1.5f)
  fun `Generate is disabled with a Russian reason with a large font`() =
    assertGenerateDisabled("заверш", "отмен")

  @Test
  fun `with a generated workout both actions work and no reason is shown`() {
    val today = TodayStage(compose)
    today.store.nextFlow.value = generated
    today.show()

    assertNoReason()
    today.action(R.string.today_generate_new).assertIsEnabled().performClick()
    compose.waitForIdle()
    assertEquals(1, today.checkins)
    today.action(R.string.today_start_run).assertIsEnabled()
    today.openRunSheet()
  }

  @Test
  fun `without a workout Start a run opens the place sheet`() {
    val today = TodayStage(compose)
    today.show()

    assertNoReason()
    today.action(R.string.today_start_run).assertIsEnabled()
    today.openRunSheet()
  }

  @Test fun `Continue still opens the workout in progress`() = assertContinues()

  @Test
  @Config(qualifiers = "en-$LOW")
  fun `Continue still opens the workout in progress in a low window`() = assertContinues()

  @Test
  @Config(fontScale = 1.5f)
  fun `Continue still opens the workout in progress with a large font`() = assertContinues()

  @Test
  fun `Today opened again after a start is blocked and after the finish it is not`() {
    val today = TodayStage(compose)
    today.store.nextFlow.value = generated
    today.show()
    today.action(R.string.today_start_run).assertIsEnabled()

    today.change { today.visible = false }
    today.change { today.store.nextFlow.value = ongoing }
    today.change { today.visible = true }
    assertBlocked(today)

    today.change { today.visible = false }
    today.change { today.store.nextFlow.value = null }
    today.change { today.visible = true }
    assertNoReason()
    today.openRunSheet()
  }

  @Test
  fun `after a cancelled workout the generated one is offered with all actions`() {
    val today = during()
    assertBlocked(today)

    today.change { today.visible = false }
    today.change { today.store.nextFlow.value = generated }
    today.change { today.visible = true }

    assertNoReason()
    today.action(R.string.today_generate_new).assertIsEnabled()
    today.openRunSheet()
  }

  @Test
  fun `a generation error over a workout in progress keeps both actions disabled`() {
    val failure = GenerationOutcome.Failed(AiFailureKind.Offline, emptyList())
    val generator = FakeGenerator(failure)
    val gate = CompletableDeferred<Unit>()
    generator.gate = gate
    val today = TodayStage(compose, generator)
    today.visible = false
    today.show()

    // The request starts before the workout and fails during it.
    today.change { today.viewModel.generateWithoutCheckin() }
    assertEquals(1, generator.calls.size, "setup: the request is sent")
    today.change { today.store.nextFlow.value = ongoing }
    today.change { gate.complete(Unit) }
    today.change { today.visible = true }

    compose.onNodeWithText(today.text(R.string.today_error_title)).assertIsDisplayed()
    assertBlocked(today)
  }

  @Test
  fun `two taps on the disabled actions open nothing`() {
    val today = during()

    listOf(R.string.today_start_run, R.string.today_generate_new).forEach { label ->
      today.action(label).assertIsNotEnabled().performTouchInput { doubleClick() }
      compose.waitForIdle()
    }

    today.confirm().assertDoesNotExist()
    assertEquals(0, today.checkins)
    assertEquals(emptyList(), today.runPlaces)
  }

  @Test
  fun `a deleted workout in progress unblocks the open Today`() {
    val today = during()
    assertBlocked(today)

    today.change { today.store.nextFlow.value = null }

    assertNoReason()
    today.action(R.string.today_start_run).assertIsEnabled()
    today.openRunSheet()
  }

  private fun during(): TodayStage {
    val today = TodayStage(compose)
    today.store.nextFlow.value = ongoing
    today.show()
    return today
  }

  private fun assertRunDisabled() {
    during().action(R.string.today_start_run).assertIsNotEnabled()
  }

  private fun assertGenerateDisabled(finish: String, cancel: String) {
    val today = during()
    today.action(R.string.today_generate_new).assertIsNotEnabled()
    today.reveal(reason(finish, cancel)).assertIsDisplayed()
  }

  private fun assertContinues() {
    val today = during()
    today.action(R.string.today_continue).assertIsEnabled().performClick()
    compose.waitForIdle()
    assertEquals(listOf(ONGOING_ID), today.openedRuns)
  }

  private fun assertBlocked(today: TodayStage) {
    today.action(R.string.today_start_run).assertIsNotEnabled()
    today.action(R.string.today_generate_new).assertIsNotEnabled()
    today.reveal(reason("finish", "cancel")).assertIsDisplayed()
  }

  private fun assertNoReason() {
    compose.onAllNodes(reason("finish", "cancel")).assertCountEquals(0)
  }

  /** One text that names both ways out of the workout. */
  private fun reason(finish: String, cancel: String): SemanticsMatcher =
    hasText(finish, substring = true, ignoreCase = true) and
      hasText(cancel, substring = true, ignoreCase = true)
}
