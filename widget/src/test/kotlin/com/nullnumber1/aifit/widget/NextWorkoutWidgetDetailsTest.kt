package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Covers the plan details below the chips in the 179 x 217 dp tall widget cell. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class NextWorkoutWidgetDetailsTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val cell = DpSize(179.dp, 217.dp)
  private val ellipsis = Char(0x2026).toString()
  private val tripleDot = Char(0x2E).toString().repeat(3)

  private fun detailsState(id: String = "workout-details") =
    WidgetState.Next(
      workoutId = id,
      title = "Full-Body Restart: Deadlift, Pull-Up and Cable Row with Slow Tempo Day",
      blockKinds =
        listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      inProgress = false,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  @Test
  fun `tall widget shows the planned duration and exercise count as whole texts`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(cell)
      provideComposable { WidgetContent(detailsState()) }

      onAllNodes(hasTestTag("widget-workout-detail")).assertCountEquals(2)
      onNode(hasTextEqualTo("Planned 45 min")).assertExists()
      onNode(hasTextEqualTo("8 exercises")).assertExists()
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onNode(hasText(tripleDot)).assertDoesNotExist()
    }

  @Test
  fun `short widget does not show workout details`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(150.dp, 110.dp))
    provideComposable { WidgetContent(detailsState(id = "workout-details-short")) }

    onNode(hasTestTag("widget-workout-detail")).assertDoesNotExist()
    onNode(hasTextEqualTo("Planned 45 min")).assertDoesNotExist()
    onNode(hasTextEqualTo("8 exercises")).assertDoesNotExist()
  }

  @Test
  fun `height budget leaves room at scale one and none at scale two`() {
    assertEquals(7, detailLineBudget(cell, 1f, false))
    assertEquals(0, detailLineBudget(cell, 2f, false))
    assertEquals(0, detailLineBudget(DpSize(150.dp, 110.dp), 1f, false))
  }

  @Test
  fun `narrow tall budget drops a detail that needs two lines at full width`() {
    val narrowTall = DpSize(110.dp, 180.dp)
    val budget = detailLineBudget(narrowTall, 1f, false)
    val chars = detailCharsPerLine(110.dp, 1f)

    assertEquals(4, budget)
    assertEquals(13, chars)
    assertEquals(2, detailLineCount("Planned 45 min", chars))
    assertEquals(
      listOf("8 exercises"),
      fitDetails(listOf("Planned 45 min", "8 exercises"), budget, chars),
    )
  }

  @Test
  fun `English details fit the budget at scale one and a long detail is skipped at scale two`() {
    val details = listOf("Planned 45 min", "8 exercises")
    val budget = detailLineBudget(cell, 1f, false)
    val chars = detailCharsPerLine(179.dp, 1f)
    val kept = fitDetails(details, budget, chars)

    assertEquals(details, kept)
    assertTrue(kept.sumOf { detailLineCount(it, chars) } <= budget)

    val smallBudget = detailLineBudget(cell, 2f, false)
    val smallChars = detailCharsPerLine(179.dp, 2f)
    val smallKept = fitDetails(details, smallBudget, smallChars)

    assertTrue(smallKept.sumOf { detailLineCount(it, smallChars) } <= smallBudget)
    assertEquals(emptyList(), fitDetails(details.take(1), 1, smallChars))
    assertEquals(details.drop(1), fitDetails(details, 1, smallChars))
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `Russian details fit the budget at scale one and are dropped at scale two`() {
    val details =
      listOf(
        context.getString(R.string.widget_planned_minutes, 45),
        context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8),
      )
    val budget = detailLineBudget(cell, 1f, false)
    val chars = detailCharsPerLine(179.dp, 1f)
    val kept = fitDetails(details, budget, chars)

    assertEquals(details, kept)
    assertTrue(kept.sumOf { detailLineCount(it, chars) } <= budget)

    val smallBudget = detailLineBudget(cell, 2f, false)
    val smallChars = detailCharsPerLine(179.dp, 2f)
    val smallKept = fitDetails(details, smallBudget, smallChars)

    assertTrue(smallKept.sumOf { detailLineCount(it, smallChars) } <= smallBudget)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `tall cell keeps a positive scale-two budget but drops the duration line by width`() {
    val tall = DpSize(179.dp, 400.dp)
    val planned = context.getString(R.string.widget_planned_minutes, 45)
    val exercises = context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8)

    val budgetAtTwo = detailLineBudget(tall, 2f, false)
    val charsAtTwo = detailCharsPerLine(179.dp, 2f)
    assertTrue(budgetAtTwo > 0)
    assertTrue(planned.length > charsAtTwo, "$planned is not wider than $charsAtTwo characters")
    assertEquals(emptyList(), fitDetails(listOf(planned, exercises), budgetAtTwo, charsAtTwo))

    val budgetAtOne = detailLineBudget(cell, 1f, false)
    val charsAtOne = detailCharsPerLine(179.dp, 1f)
    assertEquals(listOf(planned), fitDetails(listOf(planned), budgetAtOne, charsAtOne))
  }
}
