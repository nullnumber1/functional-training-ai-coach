package com.nullnumber1.aifit.core.model

/**
 * Strips check-in values that the model sometimes copies into a workout title. A title is shown on
 * Today, in the preview, in the run, in History and in the widget, so a value from one check-in
 * would otherwise stay in the name for good.
 *
 * The removal keeps the rest of the title as the model wrote it: only whitespace and a separator
 * left behind by the removed part are cleaned up. A title with no such values is returned byte for
 * byte. If a title consists only of those values, the result is blank and the usual
 * [WorkoutValidator] title check rejects the plan, so no new fallback string is needed.
 */
fun sanitizeWorkoutTitle(title: String): String {
  var cleaned = title
  var removed = false
  TITLE_VALUE_PATTERNS.forEach { pattern ->
    val next = pattern.replace(cleaned, "")
    if (next != cleaned) removed = true
    cleaned = next
  }
  if (!removed) return title
  return cleaned.replace(MULTIPLE_SPACES, " ").trim().trimEnd(*TRAILING_SEPARATORS).trim()
}

private const val NUMBER = """\d+(?:[.,]\d+)?"""

private val TITLE_VALUE_PATTERNS =
  listOf(
    // The check-in energy fraction, for example "3/5" or "3 / 5".
    Regex("""$NUMBER\s*/\s*$NUMBER"""),
    // An RPE copied from a set, for example "RPE 7" or "rpe: 7".
    Regex("""(?i)\bRPE\s*:?\s*$NUMBER"""),
    // The check-in time or a duration from the request, in English or Russian.
    Regex(
      """(?i)$NUMBER\s*(?:minutes?|mins?|min|seconds?|secs?|sec|hours?|hrs?|hr|""" +
        """минуты|минута|минут|мин|секунды|секунда|секунд|сек|часы|часа|час|ч)""" +
        """(?![A-Za-zА-Яа-яЁё])""",
    ),
  )

private val MULTIPLE_SPACES = Regex("""\s{2,}""")
private val TRAILING_SEPARATORS = charArrayOf('-', '–', ',', ':', ';')
