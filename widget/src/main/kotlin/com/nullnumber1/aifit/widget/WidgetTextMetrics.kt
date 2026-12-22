package com.nullnumber1.aifit.widget

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import kotlin.math.ceil

/** A text view styled like one of the widget's `Text` elements. */
private fun styledTextView(context: Context, fontSizeSp: Float, bold: Boolean): TextView =
  TextView(context).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
  }

/**
 * Measures one text style with a real [TextView]. The requested sp is resolved by
 * [TypedValue.applyDimension], so the Android 14+ non-linear font scaling curve is included instead
 * of a linear `sp * fontScale`; the line height and padding come from the integer font metrics the
 * text layout itself uses, so they match the height a text view draws.
 */
internal fun measureTextMetrics(
  context: Context,
  text: String,
  fontSizeSp: Float,
  bold: Boolean,
): TextMetrics {
  val view = styledTextView(context, fontSizeSp, bold).apply { this.text = text.ifEmpty { "n" } }
  val paint = view.paint
  val chars = view.text.length
  return textMetricsOf(
    fontMetrics = paint.fontMetricsInt,
    advancePx = paint.measureText(view.text, 0, chars),
    chars = chars,
    textSizePx = paint.textSize,
    density = context.resources.displayMetrics.density,
  )
}

/**
 * Converts measured paint values in px to [TextMetrics] in dp. One line is `descent - ascent`; the
 * font padding is the extra room a text view with the default `includeFontPadding` adds above the
 * first line (`ascent - top`) and below the last one (`bottom - descent`). A font whose top or
 * bottom lies inside the line box would give a negative difference; it is clamped to zero instead
 * of shrinking the line.
 */
internal fun textMetricsOf(
  fontMetrics: Paint.FontMetricsInt,
  advancePx: Float,
  chars: Int,
  textSizePx: Float,
  density: Float,
): TextMetrics =
  TextMetrics(
    charWidthDp = advancePx / chars.coerceAtLeast(1) / density,
    lineHeightDp = (fontMetrics.descent - fontMetrics.ascent) / density,
    fontPaddingDp =
      ((fontMetrics.ascent - fontMetrics.top) + (fontMetrics.bottom - fontMetrics.descent))
        .coerceAtLeast(0) / density,
    fontSizeDp = textSizePx / density,
  )

/** Measured metrics for every text style the next-workout widget draws. */
internal fun measureWidgetMetrics(
  context: Context,
  title: String,
  chipLabel: String,
  detailSample: String,
  progressLabel: String,
  chipFontSp: Float,
  actionSample: String = detailSample,
): WidgetMetrics =
  WidgetMetrics(
    title = measureTextMetrics(context, title, TITLE_FONT_SP, bold = true),
    chip = measureTextMetrics(context, chipLabel, chipFontSp, bold = false),
    detail = measureTextMetrics(context, detailSample, DETAIL_FONT_SP, bold = false),
    progress = measureTextMetrics(context, progressLabel, PROGRESS_FONT_SP, bold = false),
    action = measureTextMetrics(context, actionSample, ACTION_FONT_SP, bold = false),
    actionLabelWidthDp = widestActionLabelDp(context),
  )

/** Width in dp of [label] on one line of the button, which draws its text in bold. */
internal fun actionLabelWidthDp(context: Context, label: String): Float {
  val paint = styledTextView(context, ACTION_FONT_SP, bold = true).paint
  return ceil(paint.measureText(label)) / context.resources.displayMetrics.density
}

/** Width in dp of the longest label that the button has in any state of the widget. */
internal fun widestActionLabelDp(context: Context): Float =
  listOf(R.string.widget_action_start, R.string.widget_action_continue, R.string.widget_generate)
    .maxOf { actionLabelWidthDp(context, context.getString(it)) }

/**
 * Height in dp of [text] wrapped at [widthDp], as a text view with the default padding draws it.
 */
internal fun textHeightDp(
  context: Context,
  text: String,
  fontSizeSp: Float,
  widthDp: Float,
): Float {
  val density = context.resources.displayMetrics.density
  val view = styledTextView(context, fontSizeSp, bold = false).apply { this.text = text }
  view.measure(
    View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.AT_MOST),
    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
  )
  return view.measuredHeight / density
}

/** Width in dp that [text] takes on one line in the detail style. */
internal fun detailTextWidthDp(context: Context, text: String): Float {
  val paint = styledTextView(context, DETAIL_FONT_SP, bold = false).paint
  return ceil(paint.measureText(text)) / context.resources.displayMetrics.density
}

private val ellipsisGlyph = Char(0x2026).toString()
private val tripleDot = Char(0x2E).toString().repeat(3)

/**
 * Wraps [title] at [widthDp] with the platform line breaker of a bold title text view, so the lines
 * are the ones the widget draws. Lines that the breaker split inside a word (a word wider than the
 * cell, or a break after a hyphen) are merged back into one [TitleLine] whose
 * [TitleLine.visualLines] counts them, so a cut always falls between words. A pre-existing
 * substitute glyph is dropped first.
 */
internal fun wrapTitleLines(context: Context, title: String, widthDp: Float): List<TitleLine> {
  val clean = title.replace(ellipsisGlyph, "").replace(tripleDot, "").trim()
  if (clean.isEmpty()) return emptyList()
  val view = styledTextView(context, TITLE_FONT_SP, bold = true).apply { text = clean }
  val widthPx = (widthDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
  view.measure(
    View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
  )
  val layout = view.layout
  val lines = mutableListOf<TitleLine>()
  var start = 0
  var visual = 0
  for (line in 0 until layout.lineCount) {
    val end = layout.getLineEnd(line)
    visual++
    val atWordBoundary = end >= clean.length || clean[end - 1] == ' ' || clean[end] == ' '
    if (atWordBoundary) {
      val text = clean.substring(start, end).trim()
      if (text.isNotEmpty()) lines += TitleLine(text, visual)
      start = end
      visual = 0
    }
  }
  return lines
}
