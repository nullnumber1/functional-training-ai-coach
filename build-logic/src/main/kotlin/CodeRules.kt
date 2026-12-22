/**
 * Pure scanner behind `codeRulesCheck`: prohibitions that plain `detekt` cannot see without type
 * resolution (calls written without an import) plus the suppression policy. Kept free of Gradle
 * types so it is unit-tested directly; every rule has a failing fixture in `CodeRulesTest`.
 */
object CodeRules {

  data class Violation(val line: Int, val message: String)

  /** Calls forbidden in every source set, tests included. */
  private val everywhere =
    listOf(
      Regex("""\bThread\s*\.\s*sleep\s*\(""") to
        "Thread.sleep; tests advance virtual time, production code suspends",
      Regex("""\bGlobalScope\b""") to "GlobalScope; use a scope owned by a lifecycle",
      Regex("""\bUNLIMITED\b""") to "unbounded channel or buffer; pick a capacity",
    )

  /** Calls allowed in tests only. */
  private val productionOnly =
    listOf(
      Regex("""\brunBlocking\b""") to "runBlocking outside tests; suspend instead",
      Regex("""(?<![\w.])(?:kotlin\s*\.\s*io\s*\.\s*)?print(ln)?\s*\(""") to
        "print/println in production; use a logger",
      Regex("""\bSystem\s*\.\s*(out|err)\b""") to "System.out/err in production; use a logger",
    )

  private val buttonCall =
    Regex("""\b(?:Button|OutlinedButton|FilledTonalButton|ElevatedButton|TextButton)\s*[({]""")
  private val declaredFunction = Regex("""\bfun\s+(?:[\w.<>]+\.)?$""")
  private val iconCall = Regex("""\bIcon\s*\(""")
  private val textCall = Regex("""\bText\s*\(""")

  private val documentationAddress =
    Regex("""\bexample\.(com|org|net)\b|\b(192\.0\.2|198\.51\.100|203\.0\.113)\.\d""")

  // Built from parts: the hint must not be flagged by the rule that reports it.
  private val documentationHint = listOf("example", ".com, RFC 5737").joinToString("")

  private val suppression =
    Regex(
      """@(?<file>file\s*:\s*)?(?:(?:get|set|param|field|property)\s*:\s*)?""" +
        """(?:kotlin\s*\.\s*)?(Suppress|SuppressLint|SuppressWarnings)\b""",
    )

  private val declarationKeywords =
    setOf(
      "abstract",
      "annotation",
      "class",
      "companion",
      "const",
      "constructor",
      "data",
      "enum",
      "external",
      "fun",
      "init",
      "inline",
      "inner",
      "interface",
      "internal",
      "lateinit",
      "object",
      "open",
      "operator",
      "override",
      "private",
      "protected",
      "public",
      "sealed",
      "suspend",
      "tailrec",
      "typealias",
      "val",
      "value",
      "var",
    )

  private val assignment = Regex("""^\w+(?:\.\w+)*\s*=""")

  private val declarationStart =
    Regex(
      """^(?:(?:private|protected|public|internal|override|const|lateinit)\s+)*(?:val|var|fun|class|import)\b""",
    )

  private val annotationLine = Regex("""^@\w+(?:\.\w+)*$""")

  private val closingTokens = listOf(")", "}", ";", "{")

  /**
   * A single line of a reason looks like code when it reads as an assignment, a declaration, a bare
   * annotation or a statement closed like a statement — not merely because it contains parentheses
   * mid-sentence.
   */
  private fun String.looksLikeCode(): Boolean =
    closingTokens.any { endsWith(it) } ||
      assignment.containsMatchIn(this) ||
      declarationStart.containsMatchIn(this) ||
      annotationLine.matches(this)

  /** Kotlin or Java source; [production] is false for test source sets. */
  fun scanSource(source: String, production: Boolean): List<Violation> {
    val code = DesignTokenRules.stripCommentsAndStrings(source)
    val rules = if (production) everywhere + productionOnly else everywhere
    val calls =
      code.lines().flatMapIndexed { index, line ->
        rules.filter { it.first.containsMatchIn(line) }.map { Violation(index + 1, it.second) }
      }
    val buttons = if (production) buttonsWithOwnIcon(code) else emptyList()
    val addresses = if (production) scanAddresses(source, skipComments = true) else emptyList()
    return calls + buttons + suppressions(source, code) + addresses
  }

  /**
   * A button with its own `Icon` and `Text` leaves the icon at the edge once the label wraps; the
   * shared `ButtonIconLabel` keeps them together.
   */
  private fun buttonsWithOwnIcon(code: String): List<Violation> =
    buttonCall
      .findAll(code)
      .filterNot { declaredFunction.containsMatchIn(code.substring(0, it.range.first)) }
      .filter { match ->
        val call = code.substring(match.range.first, endOfCall(code, match.range.last))
        iconCall.containsMatchIn(call) && textCall.containsMatchIn(call)
      }
      .map { match ->
        Violation(
          code.lineNumberAt(match.range.first),
          "a button with its own Icon and Text; use ButtonIconLabel",
        )
      }
      .toList()

  /** End of a call whose first bracket is at [open]: its arguments and its trailing lambda. */
  private fun endOfCall(code: String, open: Int): Int {
    val end = endOfBrackets(code, open)
    val next = (end until code.length).firstOrNull { !code[it].isWhitespace() }
    val hasLambda = code[open] == '(' && next != null && code[next] == '{'
    return if (hasLambda) endOfBrackets(code, next) else end
  }

  private fun endOfBrackets(code: String, open: Int): Int {
    var depth = 0
    for (i in open until code.length) {
      if (code[i] in "({") depth++ else if (code[i] in ")}") depth--
      if (depth == 0) return i + 1
    }
    return code.length
  }

  /** Production resources (XML, JSON): only documentation addresses are checked. */
  fun scanResource(text: String): List<Violation> = scanAddresses(text, skipComments = false)

  private fun scanAddresses(text: String, skipComments: Boolean): List<Violation> =
    text.lines().mapIndexedNotNull { index, line ->
      val trimmed = line.trimStart()
      val comment = trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")
      if ((skipComments && comment) || !documentationAddress.containsMatchIn(line)) null
      else Violation(index + 1, "documentation address outside tests ($documentationHint)")
    }

  /**
   * A suppression must sit on one expression, never on a file or declaration, and carry a reason: a
   * non-empty `//` comment directly above the annotation, not commented-out code.
   */
  private fun suppressions(source: String, code: String): List<Violation> {
    val lines = source.lines()
    return suppression
      .findAll(code)
      .flatMap { match ->
        val line = code.lineNumberAt(match.range.first)
        buildList {
          if (match.groups["file"]?.value.orEmpty().isNotEmpty()) {
            add(Violation(line, "file-level suppression; suppress the exact expression"))
          } else if (nextWordAfterAnnotations(code, match.range.last + 1) in declarationKeywords) {
            add(Violation(line, "suppression on a declaration; suppress the exact expression"))
          }
          if (!hasReason(lines, line)) {
            add(Violation(line, "suppression without a reason comment"))
          }
        }
      }
      .toList()
  }

  private fun hasReason(lines: List<String>, annotationLine: Int): Boolean {
    val block = mutableListOf<String>()
    var index = annotationLine - 2
    while (index >= 0) {
      val above = lines[index].trimStart()
      if (!above.startsWith("//")) break
      block.add(0, above.removePrefix("//").trim())
      index--
    }
    val text = block.filter { it.isNotEmpty() }
    return text.isNotEmpty() && !text.all { it.looksLikeCode() }
  }

  /** Skips the annotation's arguments and any following annotations, returns the next word. */
  private fun nextWordAfterAnnotations(code: String, start: Int): String {
    var i = skipArguments(code, start)
    while (true) {
      while (i < code.length && code[i].isWhitespace()) i++
      if (i >= code.length || code[i] != '@') break
      i++
      while (i < code.length && (code[i].isLetterOrDigit() || code[i] in "_.:")) i++
      i = skipArguments(code, i)
    }
    val end = (i until code.length).firstOrNull { !code[it].isLetterOrDigit() } ?: code.length
    return code.substring(i, end)
  }

  private fun skipArguments(code: String, start: Int): Int {
    var i = start
    while (i < code.length && code[i].isWhitespace() && code[i] != '\n') i++
    if (i >= code.length || code[i] != '(') return start
    var depth = 0
    do {
      if (code[i] == '(') depth++ else if (code[i] == ')') depth--
      i++
    } while (depth > 0 && i < code.length)
    return i
  }

  private fun String.lineNumberAt(index: Int): Int = 1 + (0 until index).count { this[it] == '\n' }
}
