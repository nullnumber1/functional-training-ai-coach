package com.nullnumber1.aifit.widget

import android.content.Context
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class WidgetTextMetricsTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  @Config(fontScale = 2f)
  fun `16sp at font scale 2 resolves to 28dp on the non-linear curve`() {
    val metrics = measureTextMetrics(context, "Тяга", TITLE_FONT_SP, bold = true)

    assertEquals(28f, metrics.fontSizeDp)
  }

  @Test
  @Config(fontScale = 1f)
  fun `16sp at font scale 1 stays 16dp`() {
    assertEquals(16f, measureTextMetrics(context, "Тяга", TITLE_FONT_SP, bold = true).fontSizeDp)
  }

  @Test
  @Config(fontScale = 1f)
  fun `measured font padding is the room a text view adds around the line`() {
    val metrics = measureTextMetrics(context, "Тяга", TITLE_FONT_SP, bold = true)

    assertTrue(metrics.fontPaddingDp > 0f, "padding ${metrics.fontPaddingDp}")
  }

  @Test
  fun `a font whose top and bottom lie inside the line box gets zero padding`() {
    val fontMetrics =
      Paint.FontMetricsInt().apply {
        top = -10
        ascent = -12
        descent = 3
        bottom = 2
      }

    val metrics =
      textMetricsOf(fontMetrics, advancePx = 40f, chars = 4, textSizePx = 16f, density = 2f)

    assertEquals(0f, metrics.fontPaddingDp)
    assertEquals(7.5f, metrics.lineHeightDp)
    assertEquals(5f, metrics.charWidthDp)
    assertEquals(8f, metrics.fontSizeDp)
  }

  @Test
  fun `font padding adds the room above the ascent and below the descent`() {
    val fontMetrics =
      Paint.FontMetricsInt().apply {
        top = -16
        ascent = -12
        descent = 3
        bottom = 5
      }

    val metrics =
      textMetricsOf(fontMetrics, advancePx = 40f, chars = 4, textSizePx = 16f, density = 2f)

    assertEquals(3f, metrics.fontPaddingDp)
  }

  @Test
  @Config(fontScale = 1f)
  fun `title wraps only between words and charges an overlong word for every line`() {
    val lines = wrapTitleLines(context, "Тяга, жим лёжа и фермерская прогулка", 164f)

    assertEquals("Тяга, жим лёжа и фермерская прогулка", lines.joinToString(" ") { it.text })
    assertTrue(lines.all { it.visualLines == 1 })
    val overlongTitle = "Сверхдлинноеназваниеупражнения фермерская прогулка"
    val overlong = wrapTitleLines(context, overlongTitle, 100f)
    assertEquals(overlongTitle, overlong.joinToString(" ") { it.text })
    assertTrue(overlong.first().text.startsWith("Сверхдлинноеназваниеупражнения"))
    assertTrue(overlong.first().visualLines > 1, "overlong word: $overlong")
    val words = overlongTitle.split(' ')
    overlong.forEach { line -> assertTrue(line.text.split(' ').all { it in words }, "$line") }
  }
}
