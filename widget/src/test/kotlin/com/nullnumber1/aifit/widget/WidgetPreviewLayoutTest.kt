package com.nullnumber1.aifit.widget

import android.content.Context
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * The launcher inflates the preview through RemoteViews, which only allows a fixed set of classes.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class WidgetPreviewLayoutTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun `preview layout contains only classes RemoteViews is allowed to inflate`() {
    val preview = readPreviewLayout()
    val disallowed = preview.tags - REMOTE_VIEWS_ALLOWED_CLASSES
    assertTrue(
      disallowed.isEmpty(),
      "Preview layout has classes RemoteViews cannot inflate: $disallowed",
    )
    assertEquals("FrameLayout", preview.rootTag)
  }

  @Test
  fun `preview layout root carries the background the removed overlay provided`() {
    val preview = readPreviewLayout()
    assertEquals(
      android.R.color.system_accent1_100,
      preview.rootBackgroundResId,
      "The root must set its own background to the accent color",
    )
  }

  private fun readPreviewLayout(): PreviewLayout {
    val parser: XmlResourceParser = context.resources.getXml(R.layout.next_workout_widget_preview)
    val tags = mutableSetOf<String>()
    var rootTag: String? = null
    var rootBackgroundResId = 0
    try {
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) {
          tags += parser.name
          if (rootTag == null) {
            rootTag = parser.name
            rootBackgroundResId =
              parser.getAttributeResourceValue(ANDROID_NAMESPACE, "background", 0)
          }
        }
        event = parser.next()
      }
    } finally {
      parser.close()
    }
    return PreviewLayout(tags, rootTag, rootBackgroundResId)
  }

  private data class PreviewLayout(
    val tags: Set<String>,
    val rootTag: String?,
    val rootBackgroundResId: Int,
  )

  private companion object {
    const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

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
