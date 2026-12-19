/**
 * Every production file that applies a scroll-edge fade needs a layout test that checks the faded
 * edge against its neighbour. This pure checker scans the sources for the modifier and compares the
 * call sites with [covered]: a new screen fails the gate with its file name instead of silently
 * skipping the check. Kept free of Gradle types so it is unit-tested directly.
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
   * @return one problem per call site without a covered test and per stale covered entry.
   */
  fun check(sources: List<Pair<String, String>>): List<String> {
    val callSites =
      sources.filter { (_, text) -> appliesFade(text) }.map { it.first.replace('\\', '/') }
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
    }
  }
}
