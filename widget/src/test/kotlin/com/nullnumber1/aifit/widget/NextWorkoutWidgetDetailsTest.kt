package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.assertHasTextEqualTo
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Covers the plan details below the chips in the 180 x 217 dp tall widget cell. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class NextWorkoutWidgetDetailsTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val cell = DpSize(180.dp, 217.dp)
  private val auditTitle = "Тяга, жим лёжа и фермерская прогулка"

  private fun state(title: String = "Morning strength", inProgress: Boolean = false) =
    WidgetState.Next(
      workoutId = "workout-details",
      title = title,
      blockKinds =
        listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      inProgress = inProgress,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  private val longTitle = "Full-Body Restart: Deadlift, Pull-Up and Cable Row with Slow Tempo Day"
  private val ellipsis = Char(0x2026).toString()
  private val tripleDot = Char(0x2E).toString().repeat(3)

  @Test
  fun `tall widget shows the planned duration and exercise count as whole texts`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(cell)
      provideComposable { WidgetContent(state(title = longTitle)) }

      onAllNodes(hasTestTag(DETAIL_TAG)).assertCountEquals(2)
      onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo("Planned 45 min")).assertExists()
      onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo("8 exercises")).assertExists()
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onNode(hasText(tripleDot)).assertDoesNotExist()
    }

  @Test
  fun `short widget with a four-line title does not show workout details`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 110.dp))
      provideComposable { WidgetContent(state(title = longTitle)) }

      onNode(hasTestTag(DETAIL_TAG)).assertDoesNotExist()
      onNode(hasTextEqualTo("Planned 45 min")).assertDoesNotExist()
      onNode(hasTextEqualTo("8 exercises")).assertDoesNotExist()
    }

  @Test
  fun `a title that fills a small cell leaves no detail behind`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(110.dp, 110.dp))
    provideComposable { WidgetContent(state(title = auditTitle)) }

    onNode(hasTestTag(DETAIL_TAG)).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `tall Russian widget shows both details as whole texts`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(cell)
    provideComposable { WidgetContent(state(title = auditTitle)) }

    onAllNodes(hasTestTag(DETAIL_TAG)).assertCountEquals(2)
    onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo("Запланировано 45 мин")).assertExists()
    onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo("8 упражнений")).assertExists()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `wide Russian widget at scale two shows both details once the title is whole`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(360.dp, 217.dp))
      provideComposable { WidgetContent(state(title = auditTitle)) }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(auditTitle)
      onAllNodes(hasTestTag(DETAIL_TAG)).assertCountEquals(2)
      onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo("Запланировано 45 мин")).assertExists()
      onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo("8 упражнений")).assertExists()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `narrow tall Russian widget skips the duration that needs two lines`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(110.dp, 180.dp))
      provideComposable { WidgetContent(state(title = "Morning strength")) }

      onAllNodes(hasTestTag(DETAIL_TAG)).assertCountEquals(1)
      onNode(hasTestTag(DETAIL_TAG) and hasTextEqualTo("8 упражнений")).assertExists()
      onNode(hasTextEqualTo("Запланировано 45 мин")).assertDoesNotExist()
    }

  @Test
  fun `detail budget grows when the title uses fewer lines`() {
    val metrics =
      measureWidgetMetrics(
        context = context,
        title = "Morning strength",
        chipLabel = context.getString(R.string.widget_block_warmup),
        detailSample = "Planned 45 min 8 exercises",
        progressLabel = context.getString(R.string.widget_in_progress),
        chipFontSp = NARROW_CHIP_FONT_SP,
      )

    assertTrue(
      detailLineBudget(cell, metrics, 2, 20f, false, DETAIL_TOP_PADDING_DP) >
        detailLineBudget(cell, metrics, 4, 20f, false, DETAIL_TOP_PADDING_DP),
    )
  }
}
