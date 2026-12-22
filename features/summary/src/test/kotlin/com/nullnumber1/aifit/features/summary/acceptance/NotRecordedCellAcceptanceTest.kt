package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.summary.ReviewEditors
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #697, part 2: a result without any value is marked "Not recorded". Every case
 * goes from the provider answer through the extraction to the shown row.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class NotRecordedCellAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val screen by lazy { ReviewOnScreen(compose) }

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `a run without distance and time is not recorded and its plan stays blank`() {
    openFreeRun(RUN_WITHOUT_VALUES)

    assertEquals(ReviewCells(emptyList(), listOf(MARKER)), screen.cells(RUN_ROW))
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the Russian review marks the run once as well`() {
    openFreeRun(RUN_WITHOUT_VALUES)

    assertEquals(ReviewCells(emptyList(), listOf("Не записано")), screen.cells(RUN_ROW))
  }

  @Test
  fun `a run is marked after Enough on the question about its distance and time`() {
    openFreeRun(RUN_WITHOUT_VALUES_ASKED)

    assertEquals(ReviewCells(emptyList(), listOf(MARKER)), screen.cells(RUN_ROW))
  }

  @Test
  fun `a run with a planned distance keeps its plan and is marked`() {
    openPlan(EVERY_FACT_WITHOUT_VALUES)

    val cells = screen.cells(PLANNED_RUN_ROW)

    assertEquals(listOf(MARKER), cells.actual)
    assertEquals(listOf("2000"), cells.plan.map(::digits))
  }

  @Test
  fun `an AMRAP without rounds and extra reps is not recorded`() {
    openPlan(EVERY_FACT_WITHOUT_VALUES)

    assertEquals(listOf(MARKER), screen.cells(AMRAP_ROW).actual)
  }

  @Test
  fun `a block for time without a time and a cap is not recorded`() {
    openPlan(EVERY_FACT_WITHOUT_VALUES)

    assertEquals(listOf(MARKER), screen.cells(FOR_TIME_ROW).actual)
  }

  @Test
  fun `a distance entered in the marked row replaces the marker`() {
    val debrief = openFreeRun(RUN_WITHOUT_VALUES)
    assertEquals(listOf(MARKER), screen.cells(RUN_ROW).actual)

    screen.openEditor(RUN_ROW)
    screen.type(ReviewEditors.DISTANCE, "5000")
    screen.saveEditor()

    assertEquals(listOf("5000"), screen.cells(RUN_ROW).actual.map(::digits))
    assertEquals(5_000.0, screen.save(debrief).setLogs.single().distanceM)
  }

  @Test
  fun `a time entered in the marked row replaces the marker`() {
    val debrief = openFreeRun(RUN_WITHOUT_VALUES)
    assertEquals(listOf(MARKER), screen.cells(RUN_ROW).actual)

    screen.openEditor(RUN_ROW)
    screen.type(ReviewEditors.TIME, "25:00")
    screen.saveEditor()

    assertEquals(listOf("25"), screen.cells(RUN_ROW).actual.map(::digits))
    assertEquals(1_500, screen.save(debrief).setLogs.single().timeSec)
  }

  @Test
  fun `Back from the editor keeps the marker and stores nothing`() {
    val debrief = openFreeRun(RUN_WITHOUT_VALUES)
    screen.openEditor(RUN_ROW)
    screen.type(ReviewEditors.DISTANCE, "5000")

    screen.leaveEditor()

    assertEquals(listOf(MARKER), screen.cells(RUN_ROW).actual)
    assertTrue(debrief.stored.isEmpty(), "stored before Save: ${debrief.stored}")
    val run = screen.save(debrief).setLogs.single()
    assertNull(run.distanceM)
    assertNull(run.timeSec)
  }

  @Test
  fun `two taps on the marked row open one editor`() {
    openFreeRun(RUN_WITHOUT_VALUES)
    assertEquals(listOf(MARKER), screen.cells(RUN_ROW).actual)

    screen.tapRowTwice(RUN_ROW)
    screen.assertEditors(1)
    screen.leaveEditor()

    assertEquals(listOf(MARKER), screen.cells(RUN_ROW).actual)
  }

  @Test
  fun `the only value of a run cannot be cleared and saved`() {
    val debrief = openFreeRun(RUN_WITH_DISTANCE_ONLY)
    screen.openEditor(RUN_ROW)

    screen.type(ReviewEditors.DISTANCE, "")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    screen.leaveEditor()

    assertEquals(listOf("5000"), screen.cells(RUN_ROW).actual.map(::digits))
    assertEquals(5_000.0, screen.save(debrief).setLogs.single().distanceM)
  }

  @Test
  fun `a run and a block without a fact are marked once as before`() {
    openPlan(SKIPPED_SET_AND_CAPPED_BLOCK)

    assertEquals(listOf(MARKER), screen.cells(PLANNED_RUN_ROW).actual)
    assertEquals(listOf(MARKER), screen.cells(AMRAP_ROW).actual)
  }

  @Test
  fun `a skipped set shows only that it was skipped`() {
    openPlan(SKIPPED_SET_AND_CAPPED_BLOCK)

    assertEquals(listOf("Skipped"), screen.cells(SET_ROW).actual)
  }

  @Test
  fun `a skipped run shows only that it was skipped`() {
    openFreeRun(SKIPPED_RUN)

    assertEquals(ReviewCells(emptyList(), listOf("Skipped")), screen.cells(RUN_ROW))
  }

  @Test
  fun `a done set with an empty weight keeps its weight field without the marker`() {
    openPlan(EVERY_FACT_WITHOUT_VALUES)

    val actual = screen.cells(SET_ROW).actual

    assertTrue(actual.none { it == MARKER }, "texts of the cell: $actual")
    compose.onNodeWithTag("summary-review-kg-$SET_ROW").assertExists()
  }

  @Test
  fun `a run with one of its values shows only this value`() {
    openFreeRun(RUN_WITH_DISTANCE_ONLY)

    val cells = screen.cells(RUN_ROW)

    assertEquals(emptyList(), cells.plan)
    assertEquals(listOf("5000"), cells.actual.map(::digits))
  }

  @Test
  fun `a capped block without other values shows only the cap`() {
    openPlan(SKIPPED_SET_AND_CAPPED_BLOCK)

    assertEquals(listOf("Time cap"), screen.cells(FOR_TIME_ROW).actual)
  }

  /** The plan of a run started from Today has no distance and no time. */
  private fun openFreeRun(answer: String): EditorDebrief =
    EditorDebrief(appScope, singleItemPlan(), answer).also(screen::open)

  private fun openPlan(answer: String): EditorDebrief =
    EditorDebrief(appScope, editorPlan, answer).also(screen::open)

  /** A value without its unit and group separators. */
  private fun digits(text: String): String = text.filter { it.isDigit() }

  private companion object {
    const val MARKER = "Not recorded"
  }
}
