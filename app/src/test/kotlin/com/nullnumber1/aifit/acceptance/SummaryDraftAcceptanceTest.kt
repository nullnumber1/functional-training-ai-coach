package com.nullnumber1.aifit.acceptance

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

private const val DRAFT_START_MS = 1_796_000_000_000L

/**
 * Acceptance tests of #689: the unfinished summary form is kept with its workout. The storage is
 * the real one of the app graph, and what is left of a draft is read from the database file.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class SummaryDraftAcceptanceTest {
  private val graph = draftGraph()

  @Test
  fun `the form is back after leaving before Continue`() {
    val id = startWorkout()
    val summary = DraftSummary(graph, id)
    summary.fill()
    summary.leave()

    assertReopened(id, draftForm)
  }

  @Test
  fun `the form is back after leaving a failed request`() =
    assertKeptAfter(draftOffline) { it is DebriefUiState.Failed }

  @Test
  fun `the form is back after leaving an open question`() =
    assertKeptAfter(draftQuestion) { it is DebriefUiState.Question }

  @Test
  fun `the form is back after leaving the review`() =
    assertKeptAfter(draftReview) { it is DebriefUiState.Review }

  @Test
  fun `a later change replaces the kept values and an emptied note stays empty`() {
    val id = startWorkout()
    val first = DraftSummary(graph, id)
    first.fill()
    first.leave()
    assertStored(DRAFT_NOTE)

    val second = DraftSummary(graph, id)
    second.send(Event.EffortChanged(4))
    second.send(Event.BlockRatingChanged(0, null))
    second.send(Event.BlockRatingChanged(1, BlockRating.Easy))
    second.send(Event.HowItWentChanged(""))
    second.leave()

    assertTrue(draftEventually { draftTablesWith(DRAFT_NOTE).isEmpty() }, "the old note stays")
    draftSettle()
    val third = DraftSummary(graph, id)
    assertEquals(DraftForm(4, "", listOf(null, BlockRating.Easy)), third.form)
  }

  @Test
  fun `each workout shows only its own draft`() {
    runBlocking {
      graph.workouts.replaceAll(
        listOf(draftRecord("first", DRAFT_START_MS), draftRecord("second", DRAFT_START_MS + 1)),
      )
    }
    val first = DraftSummary(graph, "first")
    first.fill()
    first.leave()
    assertStored(DRAFT_NOTE)

    val second = DraftSummary(graph, "second")
    assertEquals(emptyForm, second.form, "the form of the other workout")
    second.send(Event.EffortChanged(3))
    second.send(Event.HowItWentChanged("Another synthetic note"))
    second.leave()
    assertStored("Another synthetic note")

    assertReopened("first", draftForm)
    assertEquals(
      DraftForm(3, "Another synthetic note", listOf(null, null)),
      DraftSummary(graph, "second").form,
    )
  }

  @Test
  fun `Save leaves nothing of the draft`() {
    val id = startWorkout()
    val summary = DraftSummary(graph, id, draftReview)
    summary.fill()
    assertStored(DRAFT_NOTE)
    summary.send(Event.Continue)
    assertTrue(draftEventually { summary.phase is DebriefUiState.Review }, "setup: no review")

    summary.send(Event.Save)

    assertCompletedWithoutDraft(id, summary)
  }

  @Test
  fun `Save without details leaves nothing of the draft`() {
    val id = startWorkout()
    val summary = DraftSummary(graph, id, draftOffline)
    summary.fill()
    assertStored(DRAFT_NOTE)
    summary.send(Event.Continue)
    assertTrue(draftEventually { summary.phase is DebriefUiState.Failed }, "setup: no failure")

    summary.send(Event.SaveWithoutDetails)

    assertCompletedWithoutDraft(id, summary)
  }

  @Test
  fun `after a restart and a new finish the form is empty`() {
    val id = leftDraft()

    runBlocking {
      graph.workouts.restart(id)
      graph.workouts.start(id)
    }

    assertNothingLeft(emptySet())
    assertEquals(emptyForm, DraftSummary(graph, id).form)
  }

  @Test
  fun `cancelling the workout removes the draft`() {
    val id = leftDraft()

    runBlocking { graph.workouts.cancel(id) }

    assertNothingLeft(emptySet())
  }

  @Test
  fun `deleting the workout removes the draft`() {
    val id = leftDraft()

    runBlocking { graph.workouts.delete(id) }

    assertNothingLeft(emptySet())
  }

  @Test
  fun `replacing the history removes the draft even when the workout has the same id`() {
    val id = leftDraft()
    val records = runBlocking { graph.workouts.all() }

    runBlocking { graph.workouts.replaceAll(records) }

    assertNothingLeft(emptySet())
    assertEquals(emptyForm, DraftSummary(graph, id).form)
  }

  @Test
  fun `a backup does not contain the draft`() {
    val id = leftDraft()

    val backup = runBlocking { graph.backup.export() }

    assertTrue(backup.contains(id), "setup: the workout is not in the backup")
    assertFalse(backup.contains(DRAFT_NOTE), "the note is in the backup")
  }

  @Test
  fun `an oversized note is kept at the same limit as today`() {
    val id = startWorkout()
    val long = "$DRAFT_NOTE ".repeat(200)
    val summary = DraftSummary(graph, id)
    summary.fill(long)
    summary.leave()

    assertReopened(id, draftForm.copy(note = long.limitFreeText()))
  }

  @Test
  fun `the form survives the death of the process after Back`() {
    val id = leftDraft()

    val restarted = DraftSummary(draftGraph(), id)

    assertEquals(draftForm, restarted.form)
  }

  @Test
  fun `the form survives the death of the process on the open summary`() {
    val id = startWorkout()
    val saved = SavedStateHandle()
    val killed = DraftSummary(graph, id, savedState = saved)
    killed.fill()
    draftSettle()

    val restored = DraftSummary(draftGraph(), id, savedState = saved)

    assertEquals(draftForm, restored.form)
  }

  @Test
  fun `Back cancels a running request and a late answer changes nothing`() {
    val id = startWorkout()
    val summary = DraftSummary(graph, id, draftReview)
    val answer = CompletableDeferred<Unit>()
    summary.gate = answer
    summary.fill()
    summary.send(Event.Continue)
    assertTrue(draftEventually { summary.phase == DebriefUiState.Working }, "setup: no request")
    val before = runBlocking { graph.workouts.get(id) }

    summary.leave()
    assertTrue(draftEventually { summary.cancelledRequests == 1 }, "the request is still running")
    answer.complete(Unit)
    draftSettle()

    assertReopened(id, draftForm)
    assertEquals(before, runBlocking { graph.workouts.get(id) })
  }

  @Test
  fun `marks of blocks that left the plan are dropped and the rest is shown`() {
    val id = startWorkout()
    val summary = DraftSummary(graph, id)
    summary.fill()
    summary.send(Event.BlockRatingChanged(1, BlockRating.Easy))
    summary.leave()
    assertStored(DRAFT_NOTE)
    draftSettle()

    val shorter = draftPlan.copy(blocks = draftPlan.blocks.take(1))
    runBlocking {
      graph.workouts.applyEdit(
        id,
        Edit(Clock.System.now(), EditSource.Manual, null, draftPlan, shorter),
      )
    }

    val reopened = DraftSummary(graph, id, draftReview)
    assertEquals(DraftForm(7, DRAFT_NOTE, listOf(BlockRating.Hard)), reopened.form)
    reopened.send(Event.Continue)
    assertTrue(draftEventually { reopened.phase is DebriefUiState.Review }, "setup: no review")
    reopened.send(Event.Save)
    assertTrue(draftEventually { status(id) == WorkoutStatus.Completed }, "the workout is open")
    val feedback = runBlocking { graph.workouts.get(id) }?.feedback
    assertEquals(mapOf(0 to BlockRating.Hard), feedback?.blockRatings)
  }

  @Test
  fun `the note is not written to the log`() {
    ShadowLog.clear()
    val id = startWorkout()
    val summary = DraftSummary(graph, id, draftOffline)
    summary.fill()
    summary.send(Event.Continue)
    assertTrue(draftEventually { summary.phase is DebriefUiState.Failed }, "setup: no failure")
    summary.leave()
    assertReopened(id, draftForm)

    val lines = ShadowLog.getLogs().filter { it.msg.orEmpty().contains(DRAFT_NOTE) }
    assertEquals(0, lines.size, "log lines with the note")
  }

  private fun assertKeptAfter(
    answer: DebriefExtraction,
    reached: (DebriefUiState?) -> Boolean,
  ) {
    val id = startWorkout()
    val summary = DraftSummary(graph, id, answer)
    summary.fill()
    summary.send(Event.Continue)
    assertTrue(draftEventually { reached(summary.phase) }, "setup: phase ${summary.phase}")
    summary.leave()

    assertReopened(id, draftForm)
  }

  /** The summary opened again shows [form] and starts before the exchange. */
  private fun assertReopened(id: String, form: DraftForm) {
    assertStored(DRAFT_NOTE)
    draftSettle()
    val reopened = DraftSummary(graph, id)
    assertEquals(form, reopened.form)
    assertIs<DebriefUiState.Idle>(reopened.phase)
  }

  private fun assertStored(note: String) {
    assertTrue(
      draftEventually { draftTablesWith(note).isNotEmpty() },
      "the note of the unfinished summary is not in the database",
    )
  }

  private fun assertCompletedWithoutDraft(id: String, summary: DraftSummary) {
    assertTrue(draftEventually { status(id) == WorkoutStatus.Completed }, "the workout is open")
    summary.leave()
    assertNothingLeft(setOf("feedback"))
    assertEquals(DRAFT_NOTE, runBlocking { graph.workouts.get(id) }?.feedback?.howItWent)
  }

  /** The note is only in [allowed] tables, and no late write brings it back. */
  private fun assertNothingLeft(allowed: Set<String>) {
    val gone = draftEventually { draftTablesWith(DRAFT_NOTE) == allowed }
    assertTrue(gone, "tables with the note: ${draftTablesWith(DRAFT_NOTE)}, expected $allowed")
    draftSettle()
    assertEquals(allowed, draftTablesWith(DRAFT_NOTE), "a late write brought the note back")
  }

  private fun status(id: String): WorkoutStatus? = runBlocking { graph.workouts.get(id) }?.status

  private fun startWorkout(): String = runBlocking {
    val at = Instant.fromEpochMilliseconds(DRAFT_START_MS)
    val id = graph.workouts.createGenerated(draftPlan, null, 1, at)
    graph.workouts.start(id)
    id
  }

  /** A workout in progress whose filled summary was left with Back. */
  private fun leftDraft(): String {
    val id = startWorkout()
    val summary = DraftSummary(graph, id)
    summary.fill()
    summary.leave()
    assertStored(DRAFT_NOTE)
    draftSettle()
    return id
  }
}
