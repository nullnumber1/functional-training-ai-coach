package com.nullnumber1.aifit.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Renders the real widget into Android views and measures them. Unlike the Glance unit test, this
 * exercises the RemoteViews translation and the real text layout, so a TextView that overflows the
 * cell or cuts a line is caught at the rendered level.
 */
@RunWith(AndroidJUnit4::class)
class NextWorkoutWidgetBoundsTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val cell = DpSize(180.dp, 217.dp)
  private val longEnglishTitle =
    "Full-Body Restart: Deadlift, Pull-Up and Cable Row with Slow Tempo Day"
  private val longRussianTitle =
    "Силовая тренировка всего тела: становая тяга, подтягивания и жим гантелей с медленным темпом"

  /**
   * Checks that [shown] is [source] cut between words: a prefix that ends where the source has a
   * space or a separator, and that does not itself end on a separator or a lone conjunction.
   */
  private fun assertCutOnWord(source: String, shown: String) {
    assertTrue(source.startsWith(shown), "title is not a prefix of the source: $shown")
    val rest = source.removePrefix(shown)
    assertTrue(
      rest.isEmpty() || rest.first() == ' ' || rest.first() in ",:;",
      "title is cut inside a word: $shown",
    )
    assertTrue(shown.last() !in ",:;-", "title ends with a separator: $shown")
    assertTrue(
      shown.substringAfterLast(' ').lowercase() !in setOf("и", "and"),
      "title ends with a conjunction: $shown",
    )
  }

  private fun widgetState(title: String, inProgress: Boolean) =
    WidgetState.Next(
      workoutId = "bounds-widget",
      title = title,
      blockKinds =
        listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
      inProgress = inProgress,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  /** A tiny GlanceAppWidget whose only content is the state under test. */
  private class ContentWidget(private val state: WidgetState.Next) : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
      provideContent { WidgetContent(state) }
    }
  }

  private fun render(state: WidgetState.Next): View {
    val remoteViews = runBlocking { ContentWidget(state).compose(context, size = cell) }
    val parent = FrameLayout(context)
    return remoteViews.apply(context, parent)
  }

  /** Measures the root at the cell size and checks every visible TextView inside it. */
  private fun checkBounds(root: View): List<String> {
    val density = context.resources.displayMetrics.density
    val widthPx = (cell.width.value * density).toInt()
    val heightPx = (cell.height.value * density).toInt()
    root.measure(
      View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
    )
    root.layout(0, 0, root.measuredWidth, root.measuredHeight)

    val texts = mutableListOf<String>()
    fun walk(view: View, offsetY: Int) {
      if (view.visibility != View.VISIBLE) return
      val top = offsetY + view.top
      if (view is TextView) {
        val layout = checkNotNull(view.layout) { "TextView has no layout: ${view.text}" }
        val bottom = top + view.height
        assertTrue(
          bottom <= root.height + 1,
          "TextView bottom $bottom exceeds root height ${root.height}: ${view.text}",
        )
        assertTrue(
          layout.lineCount <= view.maxLines,
          "TextView has ${layout.lineCount} lines but maxLines is ${view.maxLines}: ${view.text}",
        )
        for (line in 0 until layout.lineCount) {
          assertEquals(
            0,
            layout.getEllipsisCount(line),
            "TextView line $line is ellipsized: ${view.text}",
          )
        }
        texts += view.text.toString()
      }
      if (view is ViewGroup) {
        for (index in 0 until view.childCount) walk(view.getChildAt(index), top)
      }
    }
    walk(root, 0)
    return texts
  }

  @Test
  @Config(sdk = [35], qualifiers = "en", fontScale = 1f)
  fun `English cell at scale one keeps every line inside the cell and both details`() {
    val texts = checkBounds(render(widgetState(longEnglishTitle, inProgress = false)))

    assertTrue("Planned 45 min" in texts, "Planned duration detail is missing: $texts")
    assertTrue("8 exercises" in texts, "Exercise count detail is missing: $texts")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 1f)
  fun `Russian cell at scale one keeps every line inside the cell and both details`() {
    val texts = checkBounds(render(widgetState(longRussianTitle, inProgress = false)))

    assertTrue(
      context.getString(R.string.widget_planned_minutes, 45) in texts,
      "Planned duration detail is missing: $texts",
    )
    assertTrue(
      context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8) in texts,
      "Exercise count detail is missing: $texts",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "en", fontScale = 2f)
  fun `English cell at scale two keeps every line inside the cell and cuts on a word`() {
    val texts = checkBounds(render(widgetState(longEnglishTitle, inProgress = false)))

    val title = texts.first()
    assertTrue(title != longEnglishTitle, "the long title is expected to be cut: $title")
    assertCutOnWord(longEnglishTitle, title)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `Russian cell at scale two keeps every line inside the cell and cuts on a word`() {
    val texts = checkBounds(render(widgetState(longRussianTitle, inProgress = false)))

    val title = texts.first()
    assertTrue(title != longRussianTitle, "the long title is expected to be cut: $title")
    assertCutOnWord(longRussianTitle, title)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en", fontScale = 1f)
  fun `English in-progress cell at scale one keeps every line inside the cell`() {
    checkBounds(render(widgetState(longEnglishTitle, inProgress = true)))
  }
}
