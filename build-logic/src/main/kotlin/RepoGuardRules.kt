/**
 * Pure checks behind `repoGuardCheck`: what a change must never bring into the repository. Kept
 * free of Gradle and git so it is unit-tested directly; `RepoGuardRulesTest` holds a failing
 * fixture for every rule.
 */
object RepoGuardRules {

  /** Largest file a change may add or modify. Bigger assets need a decision, not a commit. */
  const val MAX_FILE_BYTES: Long = 1L shl 20

  private val secretPatterns =
    listOf(
      Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----""") to "private key",
      Regex("""\bAKIA[0-9A-Z]{16}\b""") to "AWS access key",
      Regex("""\bsk-ant-[A-Za-z0-9_-]{20,}""") to "Anthropic API key",
      Regex("""\bsk-(proj-)?[A-Za-z0-9_-]{32,}""") to "OpenAI-style API key",
      Regex("""\b(gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{40,})""") to "GitHub token",
      Regex("""\bAIza[0-9A-Za-z_-]{35}\b""") to "Google API key",
      Regex("""\bxox[abprs]-[A-Za-z0-9-]{10,}""") to "Slack token",
    )

  /**
   * Committed on purpose: the shared debug keystore keeps debug signatures identical on every
   * machine. It protects nothing and never signs a release (issue #559).
   */
  const val DEBUG_KEYSTORE = "config/signing/debug.keystore"

  private val secretFiles =
    Regex("""(^|/)(local\.properties|\.env(\..+)?|[^/]+\.(jks|keystore|p12|pem))$""")

  private val allowedSecretFiles = setOf(DEBUG_KEYSTORE)

  private val baselineFiles = Regex("""(^|/)[^/]*baseline[^/]*\.xml$""", RegexOption.IGNORE_CASE)

  private val baselineSetup = Regex("""\bbaseline\s*(?:=|\.set\s*\(|\()""")

  private val baselineSetupPaths =
    Regex("""^(?:build-logic/|config/).*|^(?:.*/)?build\.gradle\.kts$""")

  /** Secrets in lines a change adds; [addedLines] are pairs of path and line text. */
  fun secrets(addedLines: List<Pair<String, String>>): List<String> =
    addedLines.flatMap { (path, line) ->
      secretPatterns.filter { it.first.containsMatchIn(line) }.map { "$path — ${it.second}" }
    }

  /** Files a change adds or modifies: secret-bearing names and anything over [MAX_FILE_BYTES]. */
  fun changedFiles(sizes: Map<String, Long>): List<String> = sizes.flatMap { (path, size) ->
    val secretFile = secretFiles.containsMatchIn(path) && path !in allowedSecretFiles
    listOfNotNull(
      "$path — secret-bearing file".takeIf { secretFile },
      "$path — $size bytes, over the $MAX_FILE_BYTES-byte (1 MiB) limit"
        .takeIf { size > MAX_FILE_BYTES },
    )
  }

  /** Tracked files: detekt and Lint baselines are empty by design and may not appear. */
  fun baselines(trackedPaths: List<String>): List<String> =
    trackedPaths
      .filter { baselineFiles.containsMatchIn(it) }
      .map { "$it — baselines cannot grow from empty" }

  /** Baseline setup in build logic and Gradle scripts: baselines cannot grow from empty. */
  fun baselineConfiguration(addedLines: List<Pair<String, String>>): List<String> =
    addedLines.flatMap { (path, line) ->
      if (baselineSetupPaths.matches(path) && baselineSetup.containsMatchIn(line)) {
        listOf("$path — baseline configuration; baselines cannot grow from empty")
      } else {
        emptyList()
      }
    }

  private val escapedChar = Regex("""\\(.)""")

  /**
   * Parses `git diff --unified=0` output into (path, added line) pairs. The path comes from the
   * `+++` line of the header block, so quoted `diff --git` headers with spaces cannot poison it;
   * `+++ /dev/null` carries no path. A `+++` line is a header only before the first hunk.
   */
  fun addedLines(diff: String): List<Pair<String, String>> {
    var path = ""
    var awaitingHeader = false
    return diff.lines().mapNotNull { line ->
      when {
        line.startsWith("diff --git ") -> {
          path = ""
          awaitingHeader = true
          null
        }
        line.startsWith("--- ") && awaitingHeader -> null
        line.startsWith("+++ ") && awaitingHeader -> {
          awaitingHeader = false
          val target = unquotePath(line.removePrefix("+++ "))
          if (target != "/dev/null") path = target.removePrefix("b/")
          null
        }
        line.startsWith("@@") -> {
          awaitingHeader = false
          null
        }
        line.startsWith("+") -> {
          awaitingHeader = false
          path to line.substring(1)
        }
        else -> null
      }
    }
  }

  private fun unquotePath(raw: String): String {
    val trimmed = raw.trimEnd('\t', ' ')
    if (trimmed.length < 2 || !trimmed.startsWith('"') || !trimmed.endsWith('"')) return trimmed
    return escapedChar.replace(trimmed.substring(1, trimmed.length - 1)) { match ->
      when (val ch = match.groupValues[1]) {
        "t" -> "\t"
        "n" -> "\n"
        else -> ch
      }
    }
  }
}
