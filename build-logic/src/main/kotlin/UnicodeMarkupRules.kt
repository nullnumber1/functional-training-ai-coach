/**
 * Pure scanner behind `unicodeMarkupCheck`: visible UI text carries information only, never unicode
 * formatting (DESIGN.md, owner decision 07.12). Kept free of Gradle types so it is unit-tested
 * directly.
 */
object UnicodeMarkupRules {

  data class Violation(val line: Int, val message: String)

  private const val MIDDLE_DOT = 0x00B7
  private const val MULTIPLICATION_SIGN = 0x00D7
  private const val BULLET = 0x2022
  private const val ELLIPSIS = 0x2026
  private const val MINUS_SIGN = 0x2212
  private const val ARROW_FIRST = 0x2190
  private const val ARROW_LAST = 0x21FF
  private const val GEOMETRIC_FIRST = 0x25A0
  private const val GEOMETRIC_LAST = 0x25FF
  private const val MISC_FIRST = 0x2600
  private const val MISC_LAST = 0x27BF
  private const val CHECK_FIRST = 0x2713
  private const val CHECK_LAST = 0x2717
  private const val EMOJI_FIRST = 0x1F300
  private const val EMOJI_LAST = 0x1FAFF
  private const val UNICODE_ESCAPE_LENGTH = 6
  private const val HEX_DIGITS = 4
  private const val ESCAPE_LENGTH = 2
  private const val MAX_REFERENCE_LENGTH = 12
  private const val HEX_RADIX = 16
  private const val DECIMAL_RADIX = 10

  /** Values made of one separator character are buttons or layout, not information. */
  private val singleSymbolValues = setOf("+", "-", "—", "/", "|")

  private val fractionPattern = Regex("""%\d+\${'$'}d / %\d+\${'$'}d""")
  private val separatorPattern = Regex("""%\d+\${'$'}s · | · """)
  private val stringElement = Regex("""<string\b[^>]*>([\s\S]*?)</string>""")
  private val pluralsElement = Regex("""<plurals\b[^>]*>([\s\S]*?)</plurals>""")
  private val itemElement = Regex("""<item\b[^>]*>([\s\S]*?)</item>""")
  private val nestedTag = Regex("""<[^>]*>""")
  private val xmlComment = Regex("""<!--[\s\S]*?-->""")

  /** An ellipsis drawn by the text layout is markup even though no UI string contains it. */
  private val ellipsisOverflow =
    Regex("""\bTextOverflow\s*\.\s*(?:Ellipsis|StartEllipsis|MiddleEllipsis)\b""")

  /**
   * String literals and truncation modes in production Kotlin: comments and KDoc are skipped by the
   * shared scanner. The check task only supplies `src/main/kotlin`, so tests and their snapshots
   * are not scanned; [production] also lets callers mark a source as a test explicitly.
   */
  fun scanKotlin(source: String, production: Boolean = true): List<Violation> {
    if (!production) return emptyList()
    val literals =
      DesignTokenRules.stringLiterals(source).flatMap { literal ->
        violations(literal.value, resource = false).map { Violation(literal.line, message(it)) }
      }
    val overflows =
      DesignTokenRules.stripCommentsAndStrings(source).lines().flatMapIndexed { index, line ->
        ellipsisOverflow.findAll(line).map {
          Violation(
            index + 1,
            "TextOverflow ellipsis draws markup; use fadeOverflow (DESIGN.md)",
          )
        }
      }
    return literals + overflows
  }

  /**
   * Only `<string>` values and `<item>` values inside `<plurals>` are visible UI text. Other
   * resource elements and XML comments are ignored; line numbers stay those of the source file.
   */
  fun scanResource(text: String): List<Violation> {
    val xml = blankComments(text)
    val pluralsRanges = pluralsElement.findAll(xml).map { it.range }
    val values =
      stringElement
        .findAll(xml)
        .map { lineOf(xml, it.range.first) to textOf(it.groupValues[1]) }
        .toList() +
        itemElement
          .findAll(xml)
          .filter { match -> pluralsRanges.any { match.range.first in it } }
          .map { lineOf(xml, it.range.first) to textOf(it.groupValues[1]) }
          .toList()
    return values.flatMap { (line, value) ->
      violations(value, resource = true).map { Violation(line, message(it)) }
    }
  }

  private fun message(char: String) =
    "unicode markup '$char' in UI text: use native layout (DESIGN.md)"

  private fun violations(value: String, resource: Boolean): List<String> {
    val text = decode(value)
    val found = linkedSetOf<String>()
    var i = 0
    while (i < text.length) {
      val codePoint =
        if (
          i + 1 < text.length &&
            Character.isHighSurrogate(text[i]) &&
            Character.isLowSurrogate(text[i + 1])
        ) {
          Character.toCodePoint(text[i], text[i + 1])
        } else {
          text[i].code
        }
      val width = if (codePoint > 0xFFFF) 2 else 1
      if (forbidden(codePoint)) found.add(text.substring(i, i + width))
      i += width
    }
    val trimmed = text.trim()
    if (resource && trimmed.length == 1 && trimmed in singleSymbolValues) found.add(trimmed)
    if (resource && trimmed.endsWith("...")) found.add("...")
    if (fractionPattern.containsMatchIn(text)) found.add("/")
    if (separatorPattern.containsMatchIn(text)) found.add("·")
    return found.toList()
  }

  private fun forbidden(codePoint: Int): Boolean =
    codePoint == MIDDLE_DOT ||
      codePoint == MULTIPLICATION_SIGN ||
      codePoint == BULLET ||
      codePoint == ELLIPSIS ||
      codePoint == MINUS_SIGN ||
      codePoint in ARROW_FIRST..ARROW_LAST ||
      codePoint in GEOMETRIC_FIRST..GEOMETRIC_LAST ||
      codePoint in MISC_FIRST..MISC_LAST ||
      codePoint in CHECK_FIRST..CHECK_LAST ||
      codePoint in EMOJI_FIRST..EMOJI_LAST

  /**
   * Turns `\uXXXX` escapes in Kotlin literals and numeric XML references into their characters, so
   * a forbidden symbol cannot hide behind an escape. Other escapes are consumed as units.
   */
  private fun decode(text: String): String {
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
      val escaped = unicodeEscape(text, i)
      when {
        escaped != null -> {
          out.append(escaped)
          i += UNICODE_ESCAPE_LENGTH
        }
        text[i] == '\\' && i + 1 < text.length -> i += ESCAPE_LENGTH
        text[i] == '&' -> {
          val reference = numericReference(text, i)
          if (reference != null) {
            out.append(reference.first)
            i = reference.second
          } else {
            out.append(text[i])
            i++
          }
        }
        else -> {
          out.append(text[i])
          i++
        }
      }
    }
    return out.toString()
  }

  private fun unicodeEscape(text: String, start: Int): Char? {
    val hasRoom = start + UNICODE_ESCAPE_LENGTH <= text.length
    val hasPrefix = hasRoom && text[start] == '\\' && text[start + 1] == 'u'
    return if (hasPrefix && isHex(text, start + ESCAPE_LENGTH, HEX_DIGITS)) {
      text.substring(start + ESCAPE_LENGTH, start + UNICODE_ESCAPE_LENGTH).toInt(HEX_RADIX).toChar()
    } else {
      null
    }
  }

  private fun numericReference(text: String, start: Int): Pair<Char, Int>? {
    val end = text.indexOf(';', start + 1)
    if (end == -1 || end - start > MAX_REFERENCE_LENGTH) return null
    val reference = text.substring(start + 1, end)
    val character =
      when {
        reference.startsWith("#x", ignoreCase = true) ->
          reference.substring(ESCAPE_LENGTH).toIntOrNull(HEX_RADIX)?.toChar()
        reference.startsWith("#") -> reference.substring(1).toIntOrNull(DECIMAL_RADIX)?.toChar()
        else -> null
      }
    return character?.to(end + 1)
  }

  private fun isHex(text: String, start: Int, length: Int): Boolean =
    (start until start + length).all {
      text[it] in '0'..'9' || text[it] in 'a'..'f' || text[it] in 'A'..'F'
    }

  private fun textOf(body: String): String = nestedTag.replace(body, "").trim()

  private fun blankComments(text: String): String =
    xmlComment.replace(text) { match ->
      match.value.map { if (it == '\n') '\n' else ' ' }.joinToString("")
    }

  private fun lineOf(text: String, offset: Int): Int =
    text.substring(0, offset).count { it == '\n' } + 1
}
