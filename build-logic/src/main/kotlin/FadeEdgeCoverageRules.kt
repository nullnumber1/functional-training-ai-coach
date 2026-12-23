/**
 * Every production file that applies a scroll-edge fade needs a layout test that checks the faded
 * edge against its neighbour. This pure checker scans the sources for the modifier and compares the
 * call sites with [covered]: a new screen fails the gate with its file name instead of silently
 * skipping the check. It also fails when a covered test class is not declared in the test sources
 * of the module that owns the production file. Kept free of Gradle types so it is unit-tested
 * directly.
 */
object FadeEdgeCoverageRules {

  const val CALL = "fadeOverflowToBackground("

  /** The declaration itself contains [CALL]; only uses of the modifier are call sites. */
  private val declaration = Regex("""\bfun\s+Modifier\s*\.\s*fadeOverflowToBackground\s*\(""")

  /**
   * Production source to the layout test that asserts its faded edge. Entries are path suffixes;
   * the module prefix keeps them unique. A PR that adds a call site adds a line here.
   */
  val covered: Map<String, String> =
    mapOf(
      "features/catalog/src/main/kotlin/com/nullnumber1/aifit/features/catalog/list/CatalogContent.kt" to
        "CatalogScrollEdgeTest",
      "features/catalog/src/main/kotlin/com/nullnumber1/aifit/features/catalog/detail/ExerciseDetailScreen.kt" to
        "ExerciseDetailScrollEdgeTest",
      "features/checkin/src/main/kotlin/com/nullnumber1/aifit/features/checkin/CheckinScreen.kt" to
        "CheckinScrollEdgeTest",
      "features/checkin/src/main/kotlin/com/nullnumber1/aifit/features/checkin/today/TodayScreen.kt" to
        "TodayFadeEdgeTest",
      "features/history/src/main/kotlin/com/nullnumber1/aifit/features/history/HistorySwitcherScreen.kt" to
        "HistoryScrolledEdgeTest",
      "features/history/src/main/kotlin/com/nullnumber1/aifit/features/history/detail/HistoryDetailScreen.kt" to
        "HistoryDetailScrollEdgeTest",
      "features/settings/src/main/kotlin/com/nullnumber1/aifit/features/settings/SettingsContent.kt" to
        "SettingsScrollEdgeTest",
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

  private val classDeclaration = Regex("""\bclass\s+([A-Za-z_][A-Za-z0-9_]*)""")

  /** Simple names of the classes declared in [source], ignoring comments and strings. */
  private fun declaredClasses(source: String): Set<String> =
    classDeclaration
      .findAll(DesignTokenRules.stripCommentsAndStrings(source))
      .map { it.groupValues[1] }
      .toSet()

  /**
   * @param sources production Kotlin files as their path and text.
   * @param tests test Kotlin files as their path and text.
   * @return one problem per call site without a covered test, per stale covered entry and per
   *   covered test class that is not declared in the module's test sources.
   */
  fun check(
    sources: List<Pair<String, String>>,
    tests: List<Pair<String, String>>,
  ): List<String> {
    val callSites =
      sources.filter { (_, text) -> appliesFade(text) }.map { it.first.replace('\\', '/') }
    val testClasses = tests.map { (path, text) -> path.replace('\\', '/') to declaredClasses(text) }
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
        val module = suffix.substringBefore("/src/main/")
        if (
          testClasses.none { (path, classes) -> "$module/src/test/" in path && test in classes }
        ) {
          add(
            "$test is listed as the layout test for ${suffix.substringAfterLast('/')} " +
              "but is not declared in $module/src/test",
          )
        }
      }
    }
  }
}
