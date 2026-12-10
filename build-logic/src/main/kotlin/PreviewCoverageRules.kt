/**
 * DESIGN.md: every public composable has a `@Preview` and a Roborazzi screenshot test. This pure
 * checker finds public `@Composable` functions in production sources and reports those that no
 * `@Preview` function and no screenshot test (a test file calling `captureRoboImage`) mention.
 */
object PreviewCoverageRules {

  // Matches only public declarations: `private`/`internal` sit between the annotations and `fun`,
  // which this pattern does not allow.
  private val composable =
    Regex(
      """@Composable\s+(?:@\w+(?:\([^)]*\))?\s+)*(?:public\s+)?fun\s+(?:<[^>]*>\s*)?""" +
        """(?:[\w.<>]+\.)?([A-Z]\w*)\s*\(""",
    )
  private val annotationsBefore = Regex("""(?:@\w+(?:\([^)]*\))?\s*)*$""")
  private val previewFunction = Regex("""@Preview[\s\S]*?fun\s+\w+\s*\([^)]*\)\s*\{""")

  /** Public composable names declared in [source]; `@Preview` functions are not counted. */
  fun publicComposables(source: String): List<String> {
    val code = DesignTokenRules.stripCommentsAndStrings(source)
    return composable
      .findAll(code)
      .filterNot { match ->
        val header = code.substring(match.range.first, match.range.last)
        val before = annotationsBefore.find(code.substring(0, match.range.first))?.value.orEmpty()
        "@Preview" in header || "@Preview" in before
      }
      .map { it.groupValues[1] }
      .toList()
  }

  /** Text of all `@Preview` function bodies in [source], delimited by brace matching. */
  fun previewBodies(source: String): String {
    val code = DesignTokenRules.stripCommentsAndStrings(source)
    return previewFunction.findAll(code).joinToString("\n") { m -> body(code, m.range.last) }
  }

  /** Text from the opening brace at [open] to its matching closing brace. */
  private fun body(code: String, open: Int): String {
    var depth = 0
    for (i in open until code.length) {
      when (code[i]) {
        '{' -> depth++
        '}' -> if (--depth == 0) return code.substring(open, i + 1)
      }
    }
    return code.substring(open)
  }

  /**
   * @param main production sources (including `debug` previews), @param tests unit test sources.
   * @return problems as "name — what is missing".
   */
  fun check(main: List<String>, tests: List<String>): List<String> {
    val names = main.flatMap(::publicComposables).distinct().sorted()
    val previews = main.joinToString("\n") { previewBodies(it) }
    val screenshots =
      tests
        .filter { "captureRoboImage" in it }
        .joinToString("\n") { DesignTokenRules.stripCommentsAndStrings(it) }
    val word = { n: String -> Regex("""\b$n\s*[({]""") }
    return names.flatMap { n ->
      listOfNotNull(
        "$n — no @Preview calls it".takeUnless { word(n).containsMatchIn(previews) },
        "$n — no screenshot test calls it".takeUnless { word(n).containsMatchIn(screenshots) },
      )
    }
  }
}
