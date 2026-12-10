/**
 * Pure scanner behind `designTokenCheck` (DESIGN.md: features take colors, spacing, sizes and
 * typography from the theme only). Kept free of Gradle types so it is unit-tested directly.
 */
object DesignTokenRules {

  data class Violation(val line: Int, val message: String)

  /**
   * A string literal with the line and offset of its opening quote and its raw, unescaped contents.
   */
  data class StringLiteral(val line: Int, val value: String, val offset: Int)

  private val rules =
    listOf(
      Regex("""\bColor\s*\(""") to "color constructor; use MaterialTheme.colorScheme",
      Regex("""\bColor\s*\.\s*(?!Unspecified\b|Transparent\b)\w+""") to
        "named or computed color; use MaterialTheme.colorScheme",
      Regex("""\bandroid\.graphics\.Color\b""") to "platform color; use MaterialTheme.colorScheme",
      Regex("""\bcolorResource\s*\(""") to "color resource; use MaterialTheme.colorScheme",
      Regex("""(?<![\w.])(?!0+(\.0+)?[fF]?\s*\.\s*dp\b)\d[\d_]*(\.\d+)?[fF]?\s*\.\s*dp\b""") to
        "raw dp; use AppTheme.spacing / AppTheme.sizes",
      Regex("""\bDp\s*\(""") to "raw Dp; use AppTheme.spacing / AppTheme.sizes",
      Regex("""(?<![\w.])\d[\d_]*(\.\d+)?[fF]?\s*\.\s*sp\b""") to
        "raw sp; use MaterialTheme.typography / AppTheme.numerals",
    )

  fun scan(source: String): List<Violation> {
    val code = stripCommentsAndStrings(source)
    return code.lines().flatMapIndexed { index, line ->
      rules.filter { it.first.containsMatchIn(line) }.map { Violation(index + 1, it.second) }
    }
  }

  private val colorElement = Regex("""<color\b""")

  private val hexColorInAttribute =
    Regex(
      """(?:\w+:)?[\w.-]+\s*=\s*"[^"]*#[0-9A-Fa-f]{3,8}[^"]*${'"'}""",
    )

  private val xmlComment = Regex("""<!--[\s\S]*?-->""")

  /**
   * Scans a feature resource XML for locally declared colors: `<color>` elements and hex literals
   * in attribute values (e.g. `android:fillColor`). The task supplies `values*` and `drawable*`
   * XMLs; theme references (`?attr/...`) and `@color/...` from core are allowed. [fileName] limits
   * the scan to XML.
   */
  fun scanResource(fileName: String, text: String): List<Violation> {
    if (!fileName.endsWith(".xml")) return emptyList()
    // Blank comments without changing offsets, so reported line numbers stay correct.
    val xml =
      xmlComment.replace(text) { match ->
        match.value.map { if (it == '\n') '\n' else ' ' }.joinToString("")
      }
    val elements =
      colorElement.findAll(xml).map {
        Violation(lineOf(xml, it.range.first), "<color> element; use theme color tokens")
      }
    val attributes =
      hexColorInAttribute.findAll(xml).map {
        Violation(
          lineOf(xml, it.range.first),
          "hex color in attribute; use ?attr/... or @color/... from core",
        )
      }
    return (elements + attributes).toList()
  }

  private fun lineOf(text: String, offset: Int): Int =
    text.substring(0, offset).count { it == '\n' } + 1

  /**
   * Replaces comments and string/char literal contents with spaces, keeping line breaks so line
   * numbers stay correct. Handles `//`, nested `/* */`, `"…"`, `"""…"""` and `'…'`; template
   * expressions inside strings are blanked too (they rarely carry design values).
   */
  fun stripCommentsAndStrings(source: String): String = Stripper(source).run()

  /**
   * Extracts Kotlin string literals (regular and raw) from production code, using the same scanner
   * as [stripCommentsAndStrings]: comments and char literals never produce an entry. Other rules
   * can inspect the literal text that the stripper normally blanks.
   */
  fun stringLiterals(source: String): List<StringLiteral> {
    val literals = mutableListOf<StringLiteral>()
    Stripper(source, literals).run()
    return literals
  }

  private class Stripper(
    private val src: String,
    private val literals: MutableList<StringLiteral>? = null,
  ) {
    private val out = StringBuilder(src.length)
    private var i = 0

    fun run(): String {
      while (i < src.length) step()
      return out.toString()
    }

    private fun step() {
      when {
        src.startsWith("/*", i) -> blockComment()
        src.startsWith("//", i) -> lineComment()
        src.startsWith(TRIPLE, i) -> rawString()
        src[i] == '"' || src[i] == '\'' -> quoted(src[i])
        else -> keep()
      }
    }

    private fun keep() {
      out.append(src[i++])
    }

    private fun blank() {
      out.append(if (src[i] == '\n') '\n' else ' ')
      i++
    }

    private fun blankWhile(condition: () -> Boolean) {
      while (i < src.length && condition()) blank()
    }

    private fun blockComment() {
      var depth = 0
      do {
        when {
          src.startsWith("/*", i) -> {
            depth++
            blank()
            blank()
          }
          src.startsWith("*/", i) -> {
            depth--
            blank()
            blank()
          }
          else -> blank()
        }
      } while (depth > 0 && i < src.length)
    }

    private fun lineComment() = blankWhile { src[i] != '\n' }

    private fun rawString() {
      val line = currentLine()
      repeat(TRIPLE.length) { blank() }
      val start = i
      blankWhile { !src.startsWith(TRIPLE, i) }
      literals?.add(StringLiteral(line, src.substring(start, i), start))
      repeat(TRIPLE.length) { if (i < src.length) blank() }
    }

    private fun quoted(quote: Char) {
      val line = currentLine()
      blank()
      val start = i
      while (i < src.length && src[i] != quote && src[i] != '\n') {
        if (src[i] == '\\' && i + 1 < src.length) blank()
        blank()
      }
      if (quote == '"') literals?.add(StringLiteral(line, src.substring(start, i), start))
      if (i < src.length && src[i] == quote) blank()
    }

    private fun currentLine(): Int = src.substring(0, i).count { it == '\n' } + 1
  }

  private const val TRIPLE = "\"\"\""
}
