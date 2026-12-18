package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Renders the production widget the way the launcher hosts it in a real cell (see [renderInCell]):
 * the cell goes through the widget's own size mode, and the resulting views are measured at the
 * cell size. A size mode that lays the widget out in a smaller bucket fails these checks, because
 * the bucket's title cut and empty lower area show up in the rendered views.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class NextWorkoutWidgetScaleTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val auditTitle = "Тяга, жим лёжа и фермерская прогулка"

  /** Longer than the audit title: the old 150x180 bucket cuts it at 1.3 and 1.5. */
  private val strengthTitle = "Силовая тренировка всего тела: становая тяга и жим"
  private val planned = "Запланировано 45 мин"
  private val exercises = "8 упражнений"
  private val twoByTwo = DpSize(180.dp, 217.dp)
  private val fourByTwo = DpSize(360.dp, 217.dp)
  private val narrowTall = DpSize(110.dp, 180.dp)

  private fun state(fullTitle: String, inProgress: Boolean) =
    WidgetState.Next(
      workoutId = "scale-widget",
      title = fullTitle,
      blockKinds =
        listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      inProgress = inProgress,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  /**
   * Renders the audit widget in [cell] and checks it against the exact [title] and [details]
   * expected for that cell and font scale, plus the rules every cell keeps: nothing leaves the
   * cell, no text is ellipsized or has more lines than its view allows, a cut title ends between
   * words, and when anything was dropped the empty height below the last element is less than one
   * detail line.
   */
  private fun assertRendered(
    cell: DpSize,
    title: String,
    details: List<String>,
    inProgress: Boolean = false,
    fullTitle: String = auditTitle,
  ): RenderedWidget {
    val rendered = renderInCell(context, state(fullTitle, inProgress), cell)
    val titleView = rendered.title

    assertEquals(title, titleView.text)
    assertEquals(
      details,
      rendered.texts.map { it.text }.filter { it == planned || it == exercises },
    )
    assertEquals(emptyList(), rendered.overflowing, "text below the cell")
    rendered.texts.forEach { text ->
      assertTrue(!text.ellipsized, "ellipsized: ${text.text}")
      assertTrue(text.lineCount <= text.maxLines, "cut to maxLines: ${text.text}")
    }
    rendered.texts
      .filter { it.text == planned || it.text == exercises }
      .forEach { assertEquals(1, it.lineCount, "detail wraps: ${it.text}") }
    val rest = fullTitle.removePrefix(titleView.text)
    assertTrue(fullTitle.startsWith(titleView.text), "not a prefix: ${titleView.text}")
    assertTrue(
      rest.isEmpty() || rest.first() == ' ' || rest.first() in ",:;",
      "cut inside a word: ${titleView.text}",
    )
    assertTrue(titleView.text.last() !in ",:;-", "separator at the end: ${titleView.text}")
    assertTrue(
      titleView.text.substringAfterLast(' ') != "и",
      "conjunction at the end: ${titleView.text}",
    )
    // A detail can also be skipped for its width, so only a cut title proves the height is full.
    if (titleView.text != fullTitle) {
      assertTrue(
        rendered.emptyBelowLastDp < measuredDetailLineDp(context),
        "a free line is wasted below the content: ${rendered.emptyBelowLastDp}dp",
      )
    }
    return rendered
  }

  @Test
  @Config(fontScale = 2f)
  fun `2x2 at scale 2 shows the whole title with no free line below it`() {
    val rendered = assertRendered(twoByTwo, title = auditTitle, details = emptyList())
    val title = rendered.title

    assertTrue("прогулка" in title.text)
    assertEquals(auditTitle, title.contentDescription)
    assertEquals(4, title.lineCount)
    assertTrue(
      rendered.emptyBelowLastDp < measuredDetailLineDp(context),
      "free height ${rendered.emptyBelowLastDp}dp holds a detail line",
    )
  }

  @Test
  @Config(fontScale = 1f)
  fun `2x2 at scale 1 shows the whole title and both details`() {
    val rendered =
      assertRendered(twoByTwo, title = auditTitle, details = listOf(planned, exercises))

    assertEquals(3, rendered.title.lineCount)
  }

  @Test
  @Config(fontScale = 1.3f)
  fun `2x2 at scale 1 point 3 keeps a longer whole title and the detail that fits the width`() {
    assertRendered(
      twoByTwo,
      title = strengthTitle,
      details = listOf(exercises),
      fullTitle = strengthTitle,
    )
  }

  @Test
  @Config(fontScale = 1.5f)
  fun `2x2 at scale 1 point 5 keeps a longer whole title and the detail that fits`() {
    assertRendered(
      twoByTwo,
      title = strengthTitle,
      details = listOf(exercises),
      fullTitle = strengthTitle,
    )
  }

  @Test
  @Config(fontScale = 1.8f)
  fun `2x2 at scale 1 point 8 keeps the whole title and the detail that fits`() {
    assertRendered(twoByTwo, title = auditTitle, details = listOf(exercises))
  }

  @Test
  @Config(fontScale = 1.3f)
  fun `4x2 at scale 1 point 3 keeps the whole title and both details`() {
    assertRendered(fourByTwo, title = auditTitle, details = listOf(planned, exercises))
  }

  @Test
  @Config(fontScale = 1.5f)
  fun `4x2 at scale 1 point 5 keeps the whole title and both details`() {
    assertRendered(fourByTwo, title = auditTitle, details = listOf(planned, exercises))
  }

  @Test
  @Config(fontScale = 1.8f)
  fun `4x2 at scale 1 point 8 keeps the whole title and both details`() {
    assertRendered(fourByTwo, title = auditTitle, details = listOf(planned, exercises))
  }

  @Test
  @Config(fontScale = 2f)
  fun `110x180 at scale 2 in progress keeps a whole-word prefix and no cut detail`() {
    val rendered =
      assertRendered(narrowTall, title = "Тяга, жим лёжа", details = emptyList(), inProgress = true)

    assertTrue(rendered.texts.any { it.text == context.getString(R.string.widget_in_progress) })
  }
}
