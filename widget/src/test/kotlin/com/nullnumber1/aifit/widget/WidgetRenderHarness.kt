package com.nullnumber1.aifit.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.runComposition
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** One visible text view of the rendered widget, in px relative to the widget root. */
internal data class RenderedText(
  val text: String,
  val contentDescription: String?,
  val top: Int,
  val bottom: Int,
  val lineCount: Int,
  val maxLines: Int,
  val ellipsized: Boolean,
)

/** The widget rendered into real Android views and laid out in a launcher cell. */
internal class RenderedWidget(
  val texts: List<RenderedText>,
  private val rootHeight: Int,
  private val contentBottom: Int,
  private val density: Float,
  /** ARGB of every painted background; the widget surface is one of them. */
  val backgroundColors: Set<Int>,
) {
  /** The title view: the first text the widget draws, above the chips and details. */
  val title: RenderedText
    get() = texts.first()

  /**
   * Empty height between the lowest visible leaf (text, chip or action view) and the cell's bottom
   * content padding. The touch layer over the whole widget is not content, see [isTouchLayer].
   */
  val emptyBelowLastDp: Float
    get() = rootHeight / density - WIDGET_PADDING_DP - contentBottom / density

  /** Every text whose bottom lies below the cell. */
  val overflowing: List<RenderedText>
    get() = texts.filter { it.bottom > rootHeight }
}

/** Hosts [state] with the size mode of the production [NextWorkoutWidget]. */
private class HostedWidget(
  private val state: WidgetState.Next,
  private val theme: WidgetTheme,
  override val sizeMode: SizeMode,
) : GlanceAppWidget() {
  override suspend fun provideGlance(context: Context, id: GlanceId) {
    provideContent { WidgetContent(state, theme) }
  }
}

/**
 * Renders [state] the way a launcher shows it in a [cell]: the launcher reports the cell in the app
 * widget options, Glance composes with the production widget's `sizeMode` (so a responsive size
 * mode would hand `LocalSize` a bucket, not the cell), the platform picks the RemoteViews for the
 * cell size, and the views are laid out at the cell size.
 */
@OptIn(ExperimentalGlanceApi::class)
internal fun renderInCell(
  context: Context,
  state: WidgetState.Next,
  cell: DpSize,
  theme: WidgetTheme = WidgetTheme(),
  sizeMode: SizeMode = NextWorkoutWidget().sizeMode,
): RenderedWidget {
  val width = cell.width.value
  val height = cell.height.value
  val options =
    Bundle().apply {
      putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width.toInt())
      putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width.toInt())
      putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height.toInt())
      putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height.toInt())
      putParcelableArrayList(
        AppWidgetManager.OPTION_APPWIDGET_SIZES,
        arrayListOf(SizeF(width, height)),
      )
    }
  val remoteViews = runBlocking {
    HostedWidget(state, theme, sizeMode).runComposition(context, options = options).first()
  }
  // The host applies the RemoteViews that the platform picks for the current cell size; this is
  // the same selection `AppWidgetHostView` makes, reached through the size-aware apply overload.
  val handlerClass = Class.forName("android.widget.RemoteViews\$InteractionHandler")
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
  val root = apply.invoke(remoteViews, context, FrameLayout(context), null, SizeF(width, height))
  root as View
  val density = context.resources.displayMetrics.density
  root.measure(
    View.MeasureSpec.makeMeasureSpec((width * density).toInt(), View.MeasureSpec.EXACTLY),
    View.MeasureSpec.makeMeasureSpec((height * density).toInt(), View.MeasureSpec.EXACTLY),
  )
  root.layout(0, 0, root.measuredWidth, root.measuredHeight)

  val texts = mutableListOf<RenderedText>()
  var contentBottom = 0
  val backgroundColors = mutableSetOf<Int>()
  fun walk(view: View, offsetY: Int) {
    if (view.visibility != View.VISIBLE) return
    val top = offsetY + view.top
    val leaf = view !is ViewGroup || view.childCount == 0
    if (leaf && !isTouchLayer(root, view)) {
      contentBottom = maxOf(contentBottom, top + view.height)
    }
    (view.background as? ColorDrawable)?.let { backgroundColors += it.color }
    if (view is TextView) {
      val layout = checkNotNull(view.layout) { "TextView has no layout: ${view.text}" }
      texts +=
        RenderedText(
          text = view.text.toString(),
          contentDescription = view.contentDescription?.toString(),
          top = top,
          bottom = top + view.height,
          lineCount = layout.lineCount,
          maxLines = view.maxLines,
          ellipsized = (0 until layout.lineCount).any { layout.getEllipsisCount(it) > 0 },
        )
    }
    if (view is ViewGroup) {
      for (index in 0 until view.childCount) walk(view.getChildAt(index), top)
    }
  }
  walk(root, 0)
  return RenderedWidget(
    texts = texts,
    rootHeight = root.height,
    contentBottom = contentBottom,
    density = density,
    backgroundColors = backgroundColors,
  )
}

/**
 * True for the image that Glance lays over a clickable widget to show touches: it has no
 * description, is exactly as large as the widget [root] and sits next to the container with the
 * real content. Any other image, such as the icon of the action button, is content.
 */
internal fun isTouchLayer(root: View, view: View): Boolean {
  val parent = view.parent as? ViewGroup
  return parent != null &&
    view is ImageView &&
    view.contentDescription.isNullOrEmpty() &&
    view.width == root.width &&
    view.height == root.height &&
    (0 until parent.childCount).any { index ->
      (parent.getChildAt(index) as? ViewGroup)?.let { it.childCount > 0 } == true
    }
}

/**
 * Height in dp of one detail line as a text view draws it: measured from a real [TextView] at the
 * detail font size, independently of the widget's own metrics.
 */
internal fun measuredDetailLineDp(context: Context): Float {
  val view =
    TextView(context).apply {
      setTextSize(TypedValue.COMPLEX_UNIT_SP, DETAIL_FONT_SP)
      text = "8"
      maxLines = 1
    }
  view.measure(
    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
  )
  return view.measuredHeight / context.resources.displayMetrics.density
}
