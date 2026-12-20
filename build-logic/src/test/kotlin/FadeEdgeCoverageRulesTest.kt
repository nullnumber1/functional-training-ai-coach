import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FadeEdgeCoverageRulesTest {

  private fun coveredSources(): List<Pair<String, String>> =
    FadeEdgeCoverageRules.covered.keys.map {
      "/repo/$it" to "Modifier.fadeOverflowToBackground(true, background, size, offset)"
    }

  private fun coveredTests(): List<Pair<String, String>> =
    FadeEdgeCoverageRules.covered.map { (file, test) ->
      val module = file.substringBefore("/src/main/")
      "/repo/$module/src/test/kotlin/com/nullnumber1/aifit/$test.kt" to "class $test {"
    }

  @Test
  fun `a call site in every covered file passes`() {
    assertEquals(emptyList(), FadeEdgeCoverageRules.check(coveredSources(), coveredTests()))
  }

  @Test
  fun `a new call site is reported with its file name`() {
    val problems =
      FadeEdgeCoverageRules.check(
        coveredSources() +
          ("/repo/features/new/src/main/kotlin/com/nullnumber1/aifit/NewScreen.kt" to
            "Modifier.fadeOverflowToBackground(true, background, size, offset)"),
        coveredTests(),
      )
    assertEquals(1, problems.size)
    assertTrue("NewScreen.kt" in problems.single(), problems.single())
  }

  @Test
  fun `a mention in a comment or string does not count`() {
    val source =
      """
      // fadeOverflowToBackground(
      val name = "fadeOverflowToBackground("
      """
    val problems =
      FadeEdgeCoverageRules.check(
        coveredSources() +
          ("/repo/features/new/src/main/kotlin/com/nullnumber1/aifit/NewScreen.kt" to source),
        coveredTests(),
      )
    assertEquals(emptyList(), problems)
  }

  @Test
  fun `a covered file without a call site is reported as stale`() {
    val first = FadeEdgeCoverageRules.covered.keys.first()
    val problems =
      FadeEdgeCoverageRules.check(
        coveredSources().filterNot { (path, _) -> path.endsWith(first) },
        coveredTests(),
      )
    assertEquals(1, problems.size)
    assertTrue("no longer applies" in problems.single(), problems.single())
  }

  @Test
  fun `the modifier declaration is not a call site`() {
    val declaration = "fun Modifier.fadeOverflowToBackground(overflowing: Boolean): Modifier = this"
    assertEquals(
      emptyList(),
      FadeEdgeCoverageRules.check(
        coveredSources() + ("/repo/core/ui/FadeOverflow.kt" to declaration),
        coveredTests(),
      ),
    )
  }

  @Test
  fun `a covered test class that exists in its module passes`() {
    assertEquals(emptyList(), FadeEdgeCoverageRules.check(coveredSources(), coveredTests()))
  }

  @Test
  fun `a missing covered test class is reported with the class and file`() {
    val (file, test) = FadeEdgeCoverageRules.covered.entries.first()
    val problems =
      FadeEdgeCoverageRules.check(
        coveredSources(),
        coveredTests().filterNot { (path, _) -> path.endsWith("/$test.kt") },
      )
    assertEquals(1, problems.size)
    assertTrue(test in problems.single(), problems.single())
    assertTrue(file.substringAfterLast('/') in problems.single(), problems.single())
  }

  @Test
  fun `a renamed covered test class is reported under its old name`() {
    val (file, test) = FadeEdgeCoverageRules.covered.entries.first()
    val problems =
      FadeEdgeCoverageRules.check(
        coveredSources(),
        coveredTests().map { (path, text) ->
          if (path.endsWith("/$test.kt")) path to "class Renamed$test {" else path to text
        },
      )
    assertEquals(1, problems.size)
    assertTrue(test in problems.single(), problems.single())
    assertTrue(file.substringAfterLast('/') in problems.single(), problems.single())
  }

  @Test
  fun `a covered test class in another module does not count`() {
    val (file, test) = FadeEdgeCoverageRules.covered.entries.first()
    val module = file.substringBefore("/src/main/")
    val otherModule = if (module == "app") "features/checkin" else "app"
    val problems =
      FadeEdgeCoverageRules.check(
        coveredSources(),
        coveredTests().filterNot { (path, _) -> path.endsWith("/$test.kt") } +
          ("/repo/$otherModule/src/test/kotlin/com/nullnumber1/aifit/$test.kt" to "class $test {"),
      )
    assertEquals(1, problems.size)
    assertTrue(test in problems.single(), problems.single())
    assertTrue(file.substringAfterLast('/') in problems.single(), problems.single())
  }
}
