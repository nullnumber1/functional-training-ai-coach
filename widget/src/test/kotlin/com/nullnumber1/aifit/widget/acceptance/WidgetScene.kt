package com.nullnumber1.aifit.widget.acceptance

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.runComposition
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.widget.NextWorkoutWidget
import com.nullnumber1.aifit.widget.WidgetContent
import com.nullnumber1.aifit.widget.WidgetState
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/** The free space that a widget keeps on every side of its content. */
internal const val CONTENT_PADDING_DP = 8f

/** The smallest gap between the text and the button, and between two chips. */
internal const val MIN_GAP_DP = 8f
internal const val MIN_BUTTON_DP = 48f

/** Views have whole pixels, so an edge can be off by a part of a dp. */
internal const val ROUNDING_DP = 0.5f
private const val EDGE_TOLERANCE_DP = 1f

/** Edges in dp relative to the widget. */
internal data class SceneArea(
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
) {
  val width: Float
    get() = right - left

  val height: Float
    get() = bottom - top

  fun overlaps(other: SceneArea): Boolean =
    minOf(right, other.right) - maxOf(left, other.left) > EDGE_TOLERANCE_DP &&
      minOf(bottom, other.bottom) - maxOf(top, other.top) > EDGE_TOLERANCE_DP
}

/** A visible text; [area] is the text itself, without the padding of its view. */
internal data class SceneText(
  val text: String,
  val area: SceneArea,
  val lines: List<String>,
  /** False when the view cuts a line, a word or the height of the text. */
  val whole: Boolean,
)

/** A tappable part of the widget. The button of the widget has a [label] or only an [icon]. */
internal data class SceneButton(
  val area: SceneArea,
  val label: SceneText?,
  val description: String?,
  val icon: SceneArea?,
  val view: View,
)

/** What the user sees in one laid out widget. The tap layer over the whole widget is left out. */
internal class WidgetScene(
  val root: View,
  private val density: Float,
  private val taps: List<PendingIntent> = emptyList(),
) {
  /** Texts outside the button, from top to bottom. */
  val texts: List<SceneText>
  private val buttons: List<SceneButton>
  private val drawn = mutableListOf<Pair<String, SceneArea>>()

  init {
    val foundTexts = mutableListOf<SceneText>()
    val foundButtons = mutableListOf<SceneButton>()
    collect(root, 0, 0, foundTexts, foundButtons)
    texts = foundTexts.sortedBy { it.area.top }
    buttons = foundButtons
  }

  val button: SceneButton?
    get() {
      assertTrue(buttons.size <= 1, "more than one button: ${buttons.map { it.area }}")
      return buttons.firstOrNull()
    }

  val textBottom: Float
    get() = texts.maxOf { it.area.bottom }

  /** Presses the button and returns the intent that the launcher would start. */
  fun tapButton(): Intent {
    val before = taps.size
    checkNotNull(button) { "no button to press" }.view.performClick()
    assertEquals(before + 1, taps.size, "one press sends one intent")
    return checkNotNull(shadowOf(taps.last()).savedIntent)
  }

  /** Nothing leaves the content padding, no text is cut and nothing covers anything else. */
  fun assertSound(case: String) {
    val right = root.width / density - CONTENT_PADDING_DP + EDGE_TOLERANCE_DP
    val bottom = root.height / density - CONTENT_PADDING_DP + EDGE_TOLERANCE_DP
    val start = CONTENT_PADDING_DP - EDGE_TOLERANCE_DP
    val outside = drawn.filter { (_, area) ->
      area.left < start || area.top < start || area.right > right || area.bottom > bottom
    }
    assertEquals(emptyList(), outside, "$case: outside the content padding")
    val shown = texts + listOfNotNull(button?.label)
    assertEquals(emptyList(), shown.filterNot { it.whole }.map { it.text }, "$case: cut")
    val solid = texts.map { it.text to it.area } + buttons.map { "button" to it.area }
    solid.forEachIndexed { index, (name, area) ->
      val covered = solid.drop(index + 1).filter { area.overlaps(it.second) }
      assertEquals(emptyList(), covered, "$case: overlaps $name")
    }
  }

  /** The widget is sound, its button is large enough and does not touch the text. */
  fun assertButton(case: String): SceneButton {
    assertSound(case)
    val shown = checkNotNull(button) { "$case: no button next to ${texts.map { it.text }}" }
    assertTrue(
      shown.area.height >= MIN_BUTTON_DP - ROUNDING_DP,
      "$case: the button is ${shown.area.height}dp high",
    )
    assertGap(case)
    return shown
  }

  /** Free space between the text and the button; a widget without a button passes. */
  fun assertGap(case: String) {
    val top = button?.area?.top ?: return
    if (texts.isEmpty()) return
    val gap = top - textBottom
    assertTrue(gap >= MIN_GAP_DP - ROUNDING_DP, "$case: ${gap}dp between the text and the button")
  }

  private fun collect(
    view: View,
    offsetX: Int,
    offsetY: Int,
    texts: MutableList<SceneText>,
    buttons: MutableList<SceneButton>,
  ) {
    if (!isDrawn(view)) return
    val left = offsetX + view.left
    val top = offsetY + view.top
    val area = area(view, left, top)
    val text = (view as? TextView)?.takeIf { it.text.isNotEmpty() }?.let { read(it, left, top) }
    val part = !fillsWidget(view)
    if (part && (text != null || paints(view))) {
      drawn += (text?.text ?: view.javaClass.simpleName) to area
    }
    if (part && view.hasOnClickListeners()) {
      buttons += readButton(view, left, top, area)
    } else {
      if (text != null) texts += text
      val children = view as? ViewGroup
      for (index in 0 until (children?.childCount ?: 0)) {
        children?.getChildAt(index)?.let { collect(it, left, top, texts, buttons) }
      }
    }
  }

  private fun isDrawn(view: View): Boolean =
    view.visibility == View.VISIBLE && view.width > 0 && view.height > 0

  private fun fillsWidget(view: View): Boolean =
    view.width == root.width && view.height == root.height

  private fun paints(view: View): Boolean =
    view.background != null || (view is ImageView && view.drawable != null)

  private fun readButton(view: View, left: Int, top: Int, area: SceneArea): SceneButton {
    val parts = mutableListOf<Triple<View, Int, Int>>()
    fun visit(part: View, x: Int, y: Int) {
      if (part.visibility != View.VISIBLE) return
      parts += Triple(part, x, y)
      if (part is ViewGroup) {
        for (index in 0 until part.childCount) {
          val child = part.getChildAt(index)
          visit(child, x + child.left, y + child.top)
        }
      }
    }
    visit(view, left, top)
    val labels = parts.filter { (part) -> part is TextView && part.text.isNotEmpty() }
    val icons = parts.filter { (part) ->
      part is ImageView && part.drawable != null && part.width in 1 until view.width
    }
    return SceneButton(
      area = area,
      label = labels.firstOrNull()?.let { (part, x, y) -> read(part as TextView, x, y) },
      description = parts.firstNotNullOfOrNull { (part) -> part.contentDescription?.toString() },
      icon = icons.firstOrNull()?.let { (part, x, y) -> area(part, x, y) },
      view = view,
    )
  }

  private fun read(view: TextView, left: Int, top: Int): SceneText {
    val text = view.text.toString()
    val layout = checkNotNull(view.layout) { "no text layout: $text" }
    val count = minOf(layout.lineCount, view.maxLines)
    val padding = view.compoundPaddingTop + view.compoundPaddingBottom
    val shown = (0 until count).sumOf { layout.getEllipsisCount(it) } == 0
    return SceneText(
      text = text,
      area =
        SceneArea(
          left = (left + view.compoundPaddingLeft) / density,
          top = (top + view.compoundPaddingTop) / density,
          right = (left + view.width - view.compoundPaddingRight) / density,
          bottom = (top + view.height - view.compoundPaddingBottom) / density,
        ),
      lines =
        (0 until count).map { line ->
          text.substring(layout.getLineStart(line), layout.getLineEnd(line)).trim()
        },
      whole =
        shown &&
          layout.getLineEnd(count - 1) >= text.length &&
          layout.getLineBottom(count - 1) + padding <= view.height + 1,
    )
  }

  private fun area(view: View, left: Int, top: Int): SceneArea =
    SceneArea(
      left = left / density,
      top = top / density,
      right = (left + view.width) / density,
      bottom = (top + view.height) / density,
    )
}

/** Any state of the widget with the size mode of the production [NextWorkoutWidget]. */
private class SceneWidget(private val state: WidgetState) : GlanceAppWidget() {
  override val sizeMode: SizeMode = NextWorkoutWidget().sizeMode

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    provideContent { WidgetContent(state) }
  }
}

/** Draws [state] in a launcher cell of the exact size [cell], without rounding it to whole dp. */
@OptIn(ExperimentalGlanceApi::class)
internal fun renderScene(context: Context, state: WidgetState, cell: DpSize): WidgetScene {
  val size = SizeF(cell.width.value, cell.height.value)
  val options =
    Bundle().apply {
      putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.width.toInt())
      putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, size.width.toInt())
      putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, size.height.toInt())
      putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, size.height.toInt())
      putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(size))
    }
  val remoteViews = runBlocking {
    SceneWidget(state).runComposition(context, options = options).first()
  }
  val taps = mutableListOf<PendingIntent>()
  // The launcher gets every tap through this handler, so the test receives it the same way.
  val handlerClass = Class.forName("android.widget.RemoteViews\$InteractionHandler")
  val handler =
    Proxy.newProxyInstance(handlerClass.classLoader, arrayOf(handlerClass)) { _, _, arguments ->
      taps += arguments.filterIsInstance<PendingIntent>()
      true
    }
  val apply =
    RemoteViews::class
      .java
      .getMethod(
        "apply",
        Context::class.java,
        ViewGroup::class.java,
        handlerClass,
        SizeF::class.java,
      )
  val root = apply.invoke(remoteViews, context, FrameLayout(context), handler, size) as View
  val density = context.resources.displayMetrics.density
  root.measure(
    View.MeasureSpec.makeMeasureSpec((size.width * density).toInt(), View.MeasureSpec.EXACTLY),
    View.MeasureSpec.makeMeasureSpec((size.height * density).toInt(), View.MeasureSpec.EXACTLY),
  )
  root.layout(0, 0, root.measuredWidth, root.measuredHeight)
  return WidgetScene(root, density, taps)
}

/**
 * Draws [state] in cells of [width] that grow from a short to a tall one. A cell with a button must
 * show the same texts as the tallest cell: the button never takes the place of a chip or a detail.
 */
internal fun assertButtonCostsNothing(
  context: Context,
  state: WidgetState.Next,
  width: Float,
) {
  val scenes =
    (SHORTEST_CELL_DP..TALLEST_CELL_DP step CELL_STEP_DP).map { height ->
      val size = DpSize(width.dp, height.dp)
      "$width x $height" to renderScene(context, state, size)
    }
  val (tallest, full) = scenes.last()
  full.assertButton(tallest)
  scenes.forEach { (case, scene) ->
    scene.assertSound(case)
    if (scene.button != null) {
      scene.assertButton(case)
      assertEquals(full.texts.map { it.text }, scene.texts.map { it.text }, "$case: pushed out")
    }
  }
}

private const val SHORTEST_CELL_DP = 150
private const val TALLEST_CELL_DP = 339
private const val CELL_STEP_DP = 3

/** A workout as the widget shows it; the title takes one line in every cell unless given. */
internal fun sceneWorkout(
  title: String = "Row",
  inProgress: Boolean = false,
  blockKinds: List<BlockKind> =
    listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
): WidgetState.Next =
  WidgetState.Next(
    workoutId = SCENE_WORKOUT_ID,
    title = title,
    blockKinds = blockKinds,
    inProgress = inProgress,
    estimatedMinutes = 45,
    exerciseCount = 8,
  )

internal const val SCENE_WORKOUT_ID = "synthetic-widget"
internal const val ENGLISH_TITLE = "Deadlift, Press and Farmer Walk"
internal const val RUSSIAN_TITLE = "Тяга, жим лёжа и фермерская прогулка"

internal val twoByTwo = DpSize(180.dp, 217.dp)
internal val threeByTwo = DpSize(270.dp, 217.dp)
internal val fourByTwo = DpSize(360.dp, 217.dp)

/** Tall enough for the button next to the whole summary at every font scale. */
internal val fourByThree = DpSize(360.dp, 330.dp)
