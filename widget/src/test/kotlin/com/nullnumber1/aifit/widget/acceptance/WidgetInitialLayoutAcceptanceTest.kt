package com.nullnumber1.aifit.widget.acceptance

import android.content.Context
import android.content.res.Configuration
import android.content.res.XmlResourceParser
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.ColorStateListDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.widget.R
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * The launcher paints the widget from the provider metadata before the app renders anything. When
 * `android:initialLayout` is missing it shows its own inflate error instead of the widget, so these
 * tests read the real provider XML and the real initial layout, never a copy.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class WidgetInitialLayoutAcceptanceTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  /** A two by two launcher cell, the size the widget targets. */
  private val twoByTwo = DpSize(180.dp, 217.dp)

  @Test
  fun `provider declares an initial layout`() {
    assertNotEquals(
      0,
      initialLayoutId(),
      "next_workout_widget_info must declare android:initialLayout or the launcher shows " +
        "its inflate error until the first render",
    )
  }

  @Test
  fun `initial layout exists and inflates as remote views`() {
    val initialLayout = initialLayoutId()
    assertNotEquals(0, initialLayout, "initialLayout is missing")

    assertEquals("layout", context.resources.getResourceTypeName(initialLayout))

    val root = RemoteViews(context.packageName, initialLayout).apply(context, FrameLayout(context))
    assertEquals(
      rootTag(initialLayout),
      root.javaClass.simpleName,
      "RemoteViews must inflate the declared initial layout",
    )
  }

  @Test
  fun `initial layout follows the light and the dark system theme`() {
    val initialLayout = initialLayoutId()
    assertNotEquals(0, initialLayout, "initialLayout is missing")

    RuntimeEnvironment.setQualifiers("+notnight")
    val light = paintedColors(initialLayout)
    RuntimeEnvironment.setQualifiers("+night")
    val dark = paintedColors(initialLayout)

    assertTrue(light.isNotEmpty(), "The initial layout paints no colour in light mode")
    assertTrue(dark.isNotEmpty(), "The initial layout paints no colour in dark mode")
    assertNotEquals(
      light,
      dark,
      "The initial layout must resolve different colours for the light and the dark theme",
    )
  }

  @Test
  @Config(qualifiers = "en", fontScale = 2f)
  fun `English initial layout text comes from resources and is not cut at font scale two`() {
    assertLayoutIsWholeAtFontScaleTwo()
  }

  @Test
  @Config(qualifiers = "ru", fontScale = 2f)
  fun `Russian initial layout text comes from resources and is not cut at font scale two`() {
    assertLayoutIsWholeAtFontScaleTwo()
  }

  /**
   * Process death: the launcher inflates the initial layout while the app process is not running,
   * so it may only use classes RemoteViews can inflate with framework code.
   */
  @Test
  fun `initial layout uses only classes the launcher can inflate without the app`() {
    val initialLayout = initialLayoutId()
    assertNotEquals(0, initialLayout, "initialLayout is missing")

    val disallowed = layoutTags(initialLayout) - REMOTE_VIEWS_ALLOWED_CLASSES
    assertTrue(disallowed.isEmpty(), "RemoteViews cannot inflate these classes: $disallowed")

    // Applying it proves the launcher-side inflation itself needs no code from the app process.
    val root = RemoteViews(context.packageName, initialLayout).apply(context, FrameLayout(context))
    assertNotNull(root)
  }

  @Test
  fun `two widgets added one after another both show the loading layout`() {
    val initialLayout = initialLayoutId()
    assertNotEquals(0, initialLayout, "initialLayout is missing")

    val first = RemoteViews(context.packageName, initialLayout).apply(context, FrameLayout(context))
    val second =
      RemoteViews(context.packageName, initialLayout).apply(context, FrameLayout(context))

    assertTrue(described(first).isNotEmpty(), "The loading layout renders nothing")
    assertEquals(described(first), described(second))
  }

  private fun assertLayoutIsWholeAtFontScaleTwo() {
    val initialLayout = initialLayoutId()
    assertNotEquals(0, initialLayout, "initialLayout is missing")
    assertTextResourcesResolveInBothLocales(textAttributeResources(initialLayout))

    val density = context.resources.displayMetrics.density
    val width = (twoByTwo.width.value * density).roundToInt()
    val height = (twoByTwo.height.value * density).roundToInt()
    val root = LayoutInflater.from(context).inflate(initialLayout, null, false)
    root.measure(
      View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
    )
    root.layout(0, 0, root.measuredWidth, root.measuredHeight)
    assertWhole(root, cellHeight = root.height)
  }

  private fun assertTextResourcesResolveInBothLocales(ids: List<Int>) {
    ids.forEach { id ->
      assertNotEquals(0, id, "Initial layout text must come from a string resource")
      listOf("en", "ru").forEach { locale ->
        assertTrue(
          context.withLocale(locale).resources.getText(id).isNotEmpty(),
          "String resource $id has no value in $locale",
        )
      }
    }
  }

  /** Fails when [view] or a child is clipped by the cell or its text is shortened. */
  private fun assertWhole(view: View, cellHeight: Int, offsetY: Int = 0) {
    if (view.visibility != View.VISIBLE) return
    val top = offsetY + view.top
    val bottom = top + view.height
    assertTrue(
      bottom <= cellHeight,
      "${view.javaClass.simpleName} is cut: bottom $bottom exceeds the ${cellHeight}px cell",
    )
    if (view is TextView) {
      val layout = assertNotNull(view.layout, "TextView was not laid out: ${view.text}")
      for (line in 0 until layout.lineCount) {
        assertEquals(0, layout.getEllipsisCount(line), "Text is ellipsized: ${view.text}")
      }
      if (view.maxLines > 0) {
        assertTrue(
          layout.lineCount <= view.maxLines,
          "Text needs ${layout.lineCount} lines but maxLines is ${view.maxLines}",
        )
      }
    }
    if (view is ViewGroup) {
      for (index in 0 until view.childCount) assertWhole(view.getChildAt(index), cellHeight, top)
    }
  }

  private fun Context.withLocale(locale: String): Context {
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(Locale.forLanguageTag(locale))
    return createConfigurationContext(configuration)
  }

  /** Resource ids of every `android:text` attribute; a literal text is reported as 0. */
  private fun textAttributeResources(layoutId: Int): List<Int> {
    val parser: XmlResourceParser = context.resources.getXml(layoutId)
    val ids = mutableListOf<Int>()
    try {
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          if (parser.getAttributeValue(ANDROID_NAMESPACE, "text") != null) {
            ids += parser.getAttributeResourceValue(ANDROID_NAMESPACE, "text", 0)
          }
        }
        event = parser.next()
      }
    } finally {
      parser.close()
    }
    return ids
  }

  private fun paintedColors(layoutId: Int): Set<Int> {
    val root = LayoutInflater.from(context).inflate(layoutId, null, false)
    val colors = mutableSetOf<Int>()
    walk(root) { view -> colors += view.paintedColors() }
    return colors
  }

  private fun View.paintedColors(): Set<Int> {
    val colors = mutableSetOf<Int>()
    colors += background.paintedColors()
    backgroundTintList?.let { colors += it.defaultColor }
    (this as? TextView)?.let { text ->
      colors += text.currentTextColor
      text.compoundDrawableTintList?.let { colors += it.defaultColor }
    }
    (this as? ImageView)?.imageTintList?.let { colors += it.defaultColor }
    (this as? ProgressBar)?.let { progress ->
      progress.indeterminateTintList?.let { colors += it.defaultColor }
      progress.progressTintList?.let { colors += it.defaultColor }
    }
    return colors
  }

  private fun Drawable?.paintedColors(): List<Int> =
    when (this) {
      is ColorDrawable -> listOf(color)
      is ColorStateListDrawable -> listOf(colorStateList.defaultColor)
      is GradientDrawable -> listOfNotNull(color?.defaultColor)
      is LayerDrawable -> (0 until numberOfLayers).flatMap { getDrawable(it).paintedColors() }
      is StateListDrawable -> (0 until stateCount).flatMap { getStateDrawable(it).paintedColors() }
      is InsetDrawable -> drawable.paintedColors()
      else -> emptyList()
    }

  private fun walk(view: View, visit: (View) -> Unit) {
    visit(view)
    if (view is ViewGroup) {
      for (index in 0 until view.childCount) walk(view.getChildAt(index), visit)
    }
  }

  private fun described(view: View): List<String> {
    val parts = mutableListOf<String>()
    walk(view) { current ->
      parts += current.javaClass.name
      if (current is TextView) parts += current.text.toString()
    }
    return parts
  }

  private fun initialLayoutId(): Int = providerAttribute("initialLayout")

  private fun providerAttribute(name: String): Int {
    val parser: XmlResourceParser = context.resources.getXml(R.xml.next_workout_widget_info)
    return try {
      var value = 0
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name == "appwidget-provider") {
          value = parser.getAttributeResourceValue(ANDROID_NAMESPACE, name, 0)
        }
        event = parser.next()
      }
      value
    } finally {
      parser.close()
    }
  }

  private fun rootTag(layoutId: Int): String {
    val parser: XmlResourceParser = context.resources.getXml(layoutId)
    return try {
      var event = parser.eventType
      while (event != XmlPullParser.START_TAG && event != XmlPullParser.END_DOCUMENT) {
        event = parser.next()
      }
      check(event == XmlPullParser.START_TAG) { "Layout $layoutId has no root tag" }
      parser.name
    } finally {
      parser.close()
    }
  }

  private fun layoutTags(layoutId: Int): Set<String> {
    val parser: XmlResourceParser = context.resources.getXml(layoutId)
    val tags = mutableSetOf<String>()
    try {
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) tags += parser.name
        event = parser.next()
      }
    } finally {
      parser.close()
    }
    return tags
  }

  private companion object {
    const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

    /** Classes `RemoteViews` is allowed to inflate; keep in sync with the widget preview test. */
    val REMOTE_VIEWS_ALLOWED_CLASSES =
      setOf(
        "FrameLayout",
        "LinearLayout",
        "RelativeLayout",
        "GridLayout",
        "TextView",
        "ImageView",
        "ImageButton",
        "Button",
        "ProgressBar",
        "AnalogClock",
        "Chronometer",
        "ViewFlipper",
        "AdapterViewFlipper",
        "ListView",
        "GridView",
        "StackView",
      )
  }
}
