package com.nullnumber1.aifit.widget

import android.content.Context
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import android.widget.TextView
import kotlin.math.ceil

/**
 * Measures one text style with a real [TextView]. The requested sp is resolved by
 * [TypedValue.applyDimension], so the Android 14+ non-linear font scaling curve is included instead
 * of a linear `sp * fontScale`; the line height is the measured font line box.
 */
internal fun measureTextMetrics(
  context: Context,
  text: String,
  fontSizeSp: Float,
  bold: Boolean,
): TextMetrics {
  val view =
    TextView(context).apply {
      setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
      typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
      this.text = text.ifEmpty { "n" }
      maxLines = 1
    }
  val paint = view.paint
  val density = context.resources.displayMetrics.density
  val chars = view.text.length
  val fontMetrics = paint.fontMetrics
  return TextMetrics(
    charWidthDp = paint.measureText(view.text, 0, chars) / chars / density,
    lineHeightDp = (fontMetrics.descent - fontMetrics.ascent + fontMetrics.leading) / density,
    fontPaddingDp =
      ((fontMetrics.top - fontMetrics.ascent) + (fontMetrics.bottom - fontMetrics.descent))
        .coerceAtLeast(0f) / density,
    fontSizeDp = paint.textSize / density,
  )
}

/** Measured metrics for every text style the next-workout widget draws. */
internal fun measureWidgetMetrics(
  context: Context,
  title: String,
  chipLabel: String,
  detailSample: String,
  progressLabel: String,
  chipFontSp: Float,
): WidgetMetrics =
  WidgetMetrics(
    title = measureTextMetrics(context, title, TITLE_FONT_SP, bold = true),
    chip = measureTextMetrics(context, chipLabel, chipFontSp, bold = false),
    detail = measureTextMetrics(context, detailSample, DETAIL_FONT_SP, bold = false),
    progress = measureTextMetrics(context, progressLabel, PROGRESS_FONT_SP, bold = false),
  )

/** Paint of the bold title, at the same resolved sp the widget's `Text` renders with. */
internal fun titleTextPaint(context: Context): TextPaint {
  val view =
    TextView(context).apply {
      setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_FONT_SP)
      typeface = Typeface.DEFAULT_BOLD
    }
  return view.paint
}

private val ellipsisGlyph = Char(0x2026).toString()
private val tripleDot = Char(0x2E).toString().repeat(3)

/**
 * Greedily wraps [title] at [widthDp] using the title paint's measured word widths. Breaks only
 * between words and never splits a word: a word wider than the line stays whole on its own line.
 * The result is always a whole-word prefix. A pre-existing substitute glyph is dropped first.
 */
internal fun wrapTitleLines(context: Context, title: String, widthDp: Float): List<TitleLine> {
  val paint = titleTextPaint(context)
  val widthPx = widthDp * context.resources.displayMetrics.density
  val spacePx = paint.measureText(" ")
  val clean = title.replace(ellipsisGlyph, "").replace(tripleDot, "")
  val lines = mutableListOf<TitleLine>()
  var line = ""
  var lineWidth = 0f
  for (word in clean.split(' ').filter { it.isNotEmpty() }) {
    val wordWidth = paint.measureText(word)
    when {
      line.isEmpty() -> {
        line = word
        lineWidth = wordWidth
      }
      lineWidth + spacePx + wordWidth <= widthPx -> {
        line = "$line $word"
        lineWidth += spacePx + wordWidth
      }
      else -> {
        lines += TitleLine(line, visualLines(lineWidth, widthPx))
        line = word
        lineWidth = wordWidth
      }
    }
  }
  if (line.isNotEmpty()) lines += TitleLine(line, visualLines(lineWidth, widthPx))
  return lines
}

/** Lines the platform draws [lineWidth] in: one normally, more for a word wider than the cell. */
private fun visualLines(lineWidth: Float, widthPx: Float): Int =
  if (widthPx <= 0f) 1 else ceil(lineWidth / widthPx).toInt().coerceAtLeast(1)
