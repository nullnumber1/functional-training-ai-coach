package com.nullnumber1.aifit.widget

/** Built from code points so no markup glyph is written into production sources. */
private val ellipsisGlyph = Char(0x2026).toString()
private val tripleDot = Char(0x2E).toString().repeat(3)

private data class WrappedTitle(val text: String, val truncated: Boolean)

private fun wrapTitleImpl(title: String, charsPerLine: Int, maxLines: Int): WrappedTitle {
  if (charsPerLine <= 0 || maxLines <= 0) return WrappedTitle("", false)
  val clean = title.replace(ellipsisGlyph, "").replace(tripleDot, "")
  val lines = mutableListOf<String>()
  var truncated = false
  for (word in clean.split(' ').filter { it.isNotEmpty() }) {
    var rest = word
    var placed = true
    while (rest.length > charsPerLine) {
      if (lines.size >= maxLines) {
        truncated = true
        placed = false
        break
      }
      lines.add(rest.take(charsPerLine))
      rest = rest.substring(charsPerLine)
    }
    if (rest.isNotEmpty()) {
      val last = lines.lastOrNull()
      if (last != null && last.length + 1 + rest.length <= charsPerLine) {
        lines[lines.lastIndex] = "$last $rest"
      } else if (lines.size < maxLines) {
        lines.add(rest)
      } else {
        truncated = true
        placed = false
      }
    }
    if (!placed) break
  }
  return WrappedTitle(lines.joinToString(" "), truncated)
}

/**
 * Wraps a title greedily into at most [maxLines] lines of [charsPerLine] characters, the way a text
 * view breaks words: a word joins the current line only if it fits together with the separator. A
 * word wider than a line gets its own line cut at [charsPerLine]. Wrapping stops at the first word
 * that cannot be placed, so the result stays a contiguous prefix of the title. The kept lines are
 * joined with spaces, so no substitute glyph or line break is introduced.
 */
internal fun wrapTitle(title: String, charsPerLine: Int, maxLines: Int): String =
  wrapTitleImpl(title, charsPerLine, maxLines).text

/**
 * Same wrapping as [wrapTitle], but marks a dropped tail with an ellipsis on the last line. The
 * ellipsis is charged to the last line, so a truncated title never ends mid-text without a marker
 * and never pushes the last line past [charsPerLine].
 */
internal fun wrapTitleWithEllipsis(title: String, charsPerLine: Int, maxLines: Int): String {
  val (text, truncated) = wrapTitleImpl(title, charsPerLine, maxLines)
  if (charsPerLine <= 0 || maxLines <= 0 || !truncated) return text
  val lastSpace = text.lastIndexOf(' ')
  val prefix = if (lastSpace >= 0) text.substring(0, lastSpace + 1) else ""
  val lastLine = if (lastSpace >= 0) text.substring(lastSpace + 1) else text
  return prefix + lastLine.take((charsPerLine - 1).coerceAtLeast(0)) + ellipsisGlyph
}
