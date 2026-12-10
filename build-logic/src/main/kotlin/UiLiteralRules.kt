/**
 * Pure scanner behind `uiLiteralCheck`: visible text in UI arguments comes from string resources,
 * so it can be translated without touching code. Kept free of Gradle types so it is unit-tested
 * directly.
 */
object UiLiteralRules {

  data class Violation(val line: Int, val message: String)

  private const val NAMED_ARGUMENTS =
    "text|label|title|contentDescription|placeholder|" + "supportingText|headline|message"

  private val argumentPattern = Regex("""(?:\bText\s*\(|\b(?:$NAMED_ARGUMENTS)\s*=)\s*$""")
  private val declarationPattern = Regex("""\b(?:val|var)\s+$""")
  private val previewAnnotation = Regex("""@(?:androidx\.ui\.tooling\.)?Preview\b""")
  private val functionKeyword = Regex("""\bfun\s+""")

  /** String literals with a letter in the arguments of the listed UI calls. */
  fun scan(source: String, production: Boolean = true): List<Violation> {
    if (!production) return emptyList()
    val code = DesignTokenRules.stripCommentsAndStrings(source)
    val previews = previewBodies(code)
    return DesignTokenRules.stringLiterals(source)
      .filter { it.value.any { char -> char.isLetter() } }
      .filterNot { literal -> previews.any { literal.offset in it } }
      .filter { isUiArgument(code, it.offset) }
      .map {
        Violation(
          it.line,
          "UI text literal in Kotlin; use stringResource (found: ${it.value})",
        )
      }
  }

  private fun isUiArgument(code: String, offset: Int): Boolean {
    val prefix = code.substring(0, offset)
    val match = argumentPattern.find(prefix)
    return when {
      match == null -> false
      !match.value.trimEnd().endsWith('=') -> true
      else -> !declarationPattern.containsMatchIn(prefix.substring(0, match.range.first))
    }
  }

  /** Bodies of `@Preview` functions are design-time samples, not shipped UI text. */
  private fun previewBodies(code: String): List<IntRange> = previewBodiesFrom(code, 0)

  private fun previewBodiesFrom(code: String, from: Int): List<IntRange> {
    val annotation = previewAnnotation.find(code, from)
    val function = annotation?.let { functionKeyword.find(code, it.range.last + 1) }
    val open = function?.let { code.indexOf('{', it.range.last + 1) }?.takeIf { it >= 0 }
    val close = open?.let { closingBrace(code, it) }
    return open?.let { start ->
      close?.let { end -> listOf(start..end) + previewBodiesFrom(code, end + 1) }
    } ?: emptyList()
  }

  private fun closingBrace(code: String, open: Int): Int? {
    var depth = 0
    for (index in open until code.length) {
      when (code[index]) {
        '{' -> depth++
        '}' -> {
          depth--
          if (depth == 0) return index
        }
      }
    }
    return null
  }
}
