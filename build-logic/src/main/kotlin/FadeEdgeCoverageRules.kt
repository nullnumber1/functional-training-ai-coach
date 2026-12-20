/**
 * Every production file that applies a scroll-edge fade needs a layout test that checks the faded
 * edge against its neighbour. This pure checker scans the sources for the modifier and compares the
 * call sites with [covered]: a new screen fails the gate with its file name instead of silently
 * skipping the check. Every covered entry must also name a test class declared in the same module,
 * so a renamed or deleted test cannot leave a stale entry behind. Kept free of Gradle types so it
 * is unit-tested directly.
 */
object FadeEdgeCoverageRules {

  const val CALL = "fadeOverflowToBackground("

  /** The declaration itself contains [CALL]; only uses of the modifier are call sites. */
  private val declaration = Regex("""\bfun\s+Modifier\s*\.\s*fadeOverflowToBackground\s*\(""")

  /** A class declaration in a test source; modifiers before `class` do not matter. */
  private val classDeclaration = Regex("""\bclass\s+([A-Za-z_][A-Za-z0-9_]*)""")

  private const val MAIN = "/src/main/"

  private const val TEST = "/src/test/"

  /**
   * Production source to the layout test that asserts its faded edge. Entries are path suffixes;
   * the module prefix keeps them unique. A PR that adds a call site adds a line here.
   */
  val covered: Map<String, String> =
    mapOf(
      "features/checkin/src/main/kotlin/com/nullnumber1/aifit/features/checkin/CheckinScreen.kt" to
        "CheckinScrollEdgeTest",
      "features/checkin/src/main/kotlin/com/nullnumber1/aifit/features/checkin/today/TodayScreen.kt" to
        "TodayFadeEdgeTest",
      "features/history/src/main/kotlin/com/nullnumber1/aifit/features/history/HistorySwitcherScreen.kt" to
        "HistoryScrolledEdgeTest",
      "features/summary/src/main/kotlin/com/nullnumber1/aifit/features/summary/SummaryScreen.kt" to
        "SummaryScrollEdgeTest",
      "features/workout/src/main/kotlin/com/nullnumber1/aifit/features/workout/preview/WorkoutPreviewScreen.kt" to
        "WorkoutPreviewPinnedActionsTest",
    )

  /** True when [source] applies the scroll-edge fade somewhere outside its declaration. */
  fun appliesFade(source: String): Boolean {
    val code = DesignTokenRules.stripCommentsAndStrings(source)
    return CALL in declaration.replace(code, "")
  }

  /**
   * @param sources production Kotlin files as their path and text.
   * @param tests test Kotlin files as their path and text.
   * @return one problem per call site without a covered test, per stale covered entry and per
   *   covered entry whose test class is not declared in the module's test source set.
   */
  fun check(sources: List<Pair<String, String>>, tests: List<Pair<String, String>>): List<String> {
    val sourcePaths = sources.map { (path, _) -> path.replace('\\', '/') }
    val callSites =
      sources.filter { (_, text) -> appliesFade(text) }.map { it.first.replace('\\', '/') }
    val declaredTests = tests.mapNotNull { (path, text) ->
      moduleOfTest(path)?.let { module -> module to declaredClasses(text) }
    }
    return buildList {
      callSites
        .filter { path -> covered.keys.none { path.endsWith(it) } }
        .sorted()
        .forEach {
          add("${it.substringAfterLast('/')} applies $CALL but has no covered layout test")
        }
      covered.forEach { (suffix, test) ->
        if (callSites.none { it.endsWith(suffix) }) {
          add("${suffix.substringAfterLast('/')} is covered by $test but no longer applies $CALL")
        }
      }
      covered.forEach { (suffix, test) ->
        val productionModule =
          sourcePaths.firstOrNull { it.endsWith(suffix) }?.substringBefore(MAIN) ?: return@forEach
        val declared = declaredTests.any { (testModule, classes) ->
          test in classes && testModule == productionModule
        }
        if (!declared) {
          val module = suffix.substringBefore(MAIN)
          add(
            "${suffix.substringAfterLast('/')} is covered by $test but no class $test is declared " +
              "in $module/src/test",
          )
        }
      }
    }
  }

  /** The module of a test file, or null when the path is not under a `src/test` source set. */
  private fun moduleOfTest(path: String): String? {
    val normal = path.replace('\\', '/')
    val index = normal.indexOf(TEST)
    return if (index < 0) null else normal.substring(0, index)
  }

  private fun declaredClasses(source: String): Set<String> =
    classDeclaration
      .findAll(DesignTokenRules.stripCommentsAndStrings(source))
      .map { it.groupValues[1] }
      .toSet()
}
