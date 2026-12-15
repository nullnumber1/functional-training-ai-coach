package com.nullnumber1.aifit.core.model

/**
 * Strips check-in values that the model sometimes copies into a workout title. A title is shown on
 * Today, in the preview, in the run, in History and in the widget, so a value from one check-in
 * would otherwise stay in the name for good.
 *
 * The removal keeps the rest of the title as the model wrote it: only whitespace, empty brackets
 * and doubled or dangling separators left behind by the removed part are cleaned up. A title with
 * no such values is returned byte for byte. If a title consists only of those values, the result is
 * blank and the usual [WorkoutValidator] title check rejects the plan, so no new fallback string is
 * needed.
 *
 * A slash-separated pair is treated as a fraction whatever it denotes, so a load such as "95/65" is
 * removed as well. A slash chain of three or more numbers is a load scheme and is left alone.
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
  return cleaned
    .replace(PUNCTUATION_ONLY_BRACKETS, "")
    .replace(ADJACENT_SEPARATORS, "$1")
    .replace(SEPARATOR_AFTER_OPEN_BRACKET, "$1")
    .replace(SEPARATOR_BEFORE_CLOSE_BRACKET, "$1")
    .replace(MULTIPLE_SPACES, " ")
    .trim()
    .trimStart(*SEPARATORS)
    .trimEnd(*SEPARATORS)
    .trim()
}

private const val NUMBER = """\d+(?:[.,]\d+)?"""

private val TITLE_VALUE_PATTERNS =
  listOf(
    // The check-in energy fraction, for example "3/5" or "3 / 5". The boundaries keep a slash
    // chain of a load scheme such as "5/3/1" unchanged.
    Regex("""(?<![\d/])$NUMBER\s*/\s*$NUMBER(?![/\d])"""),
    // An RPE copied from a set, for example "RPE 7" or "rpe: 7".
    Regex("""(?iu)\bRPE\s*:?\s*$NUMBER"""),
    // The check-in time or a duration from the request, in English or Russian. Unicode case
    // folding makes the Russian units match in any letter case.
    Regex(
      """(?iu)$NUMBER\s*(?:minutes?|mins?|min|seconds?|secs?|sec|hours?|hrs?|hr|""" +
        """минуты|минута|минут|мин|секунды|секунда|секунд|сек|часы|часа|час|ч)""" +
        """(?![A-Za-zА-Яа-яЁё])""",
    ),
  )

// A bracket whose content was entirely removed, leaving only separators and spaces, for
// example "(, )". The whole pair is dropped so the leftover punctuation does not survive.
private val PUNCTUATION_ONLY_BRACKETS = Regex("""\([\s,;:.–—-]*\)|\[[\s,;:.–—-]*\]""")

// Two or more separators in a row with only spaces between them, for example ", ," or ": ,".
// The first separator is kept; the rest were only there to join the removed values.
private val ADJACENT_SEPARATORS = Regex("""([,;:.–—-])(?:\s*[,;:.–—-])+""")

// A separator that was the only thing left right after an opening bracket, for example "(, ".
private val SEPARATOR_AFTER_OPEN_BRACKET = Regex("""([\(\[])\s*[,;:.–—-]\s*""")

// A separator that was the only thing left right before a closing bracket, for example ", )".
// It runs after adjacent separators are collapsed, so "(Press, , )" becomes "(Press)".
private val SEPARATOR_BEFORE_CLOSE_BRACKET = Regex("""[,;:.–—-]\s*([\)\]])""")

private val MULTIPLE_SPACES = Regex("""\s{2,}""")
private val SEPARATORS = charArrayOf('-', '–', '—', ',', ':', ';', '.')
