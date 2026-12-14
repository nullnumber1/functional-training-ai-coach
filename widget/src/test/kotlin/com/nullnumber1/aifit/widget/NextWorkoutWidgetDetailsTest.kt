package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.assertHasTextEqualTo
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Renders the tall widget at 179 x 217 dp and checks the plan details below the chips. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class NextWorkoutWidgetDetailsTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val ellipsis = Char(0x2026).toString()
  private val tripleDot = Char(0x2E).toString().repeat(3)

  private fun detailsState(
    id: String = "workout-details",
    minutes: Int? = 45,
    exercises: Int = 8,
  ) =
    WidgetState.Next(
      workoutId = id,
      title = "Full-Body Restart: Deadlift, Pull-Up and Cable Row with Slow Tempo Day",
      blockKinds =
        listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      inProgress = false,
      estimatedMinutes = minutes,
      exerciseCount = exercises,
    )

  @Test
  fun `two by two tall widget shows the planned duration and exercise count`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(179.dp, 217.dp))
      provideComposable { WidgetContent(detailsState()) }

      onNode(hasTestTag("widget-planned-minutes"))
        .assertHasTextEqualTo(context.getString(R.string.widget_planned_minutes, 45))
      onNode(hasTestTag("widget-exercise-count"))
        .assertHasTextEqualTo(
          context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8),
        )
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onNode(hasText(tripleDot)).assertDoesNotExist()
    }

  @Test
  fun `short widget does not show workout details`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(150.dp, 110.dp))
    provideComposable { WidgetContent(detailsState(id = "workout-details-short")) }

    onNode(hasTestTag("widget-planned-minutes")).assertDoesNotExist()
    onNode(hasTestTag("widget-exercise-count")).assertDoesNotExist()
  }

  @Test
  @Config(fontScale = 2f)
  fun `two by two tall widget at font scale two keeps workout details whole`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(179.dp, 217.dp))
      provideComposable { WidgetContent(detailsState(id = "workout-details-scale-2")) }

      onNode(hasTestTag("widget-planned-minutes"))
        .assertHasTextEqualTo(context.getString(R.string.widget_planned_minutes, 45))
      onNode(hasTestTag("widget-exercise-count"))
        .assertHasTextEqualTo(
          context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8),
        )
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onNode(hasText(tripleDot)).assertDoesNotExist()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `two by two tall Russian widget shows workout details`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(179.dp, 217.dp))
    provideComposable { WidgetContent(detailsState(id = "workout-details-ru")) }

    onNode(hasTestTag("widget-planned-minutes"))
      .assertHasTextEqualTo(context.getString(R.string.widget_planned_minutes, 45))
    onNode(hasTestTag("widget-exercise-count"))
      .assertHasTextEqualTo(
        context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8),
      )
    onNode(hasText(ellipsis)).assertDoesNotExist()
    onNode(hasText(tripleDot)).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `two by two tall Russian widget at font scale two keeps workout details whole`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(179.dp, 217.dp))
      provideComposable { WidgetContent(detailsState(id = "workout-details-ru-scale-2")) }

      onNode(hasTestTag("widget-planned-minutes"))
        .assertHasTextEqualTo(context.getString(R.string.widget_planned_minutes, 45))
      onNode(hasTestTag("widget-exercise-count"))
        .assertHasTextEqualTo(
          context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8),
        )
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onNode(hasText(tripleDot)).assertDoesNotExist()
    }
}
