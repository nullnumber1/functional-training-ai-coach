import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FadeEdgeCoverageRulesTest {

  private fun coveredSources(): List<Pair<String, String>> =
    FadeEdgeCoverageRules.covered.keys.map {
      "/repo/$it" to "Modifier.fadeOverflowToBackground(true, background, size, offset)"
    }

  @Test
  fun `a call site in every covered file passes`() {
    assertEquals(emptyList(), FadeEdgeCoverageRules.check(coveredSources()))
  }

  @Test
  fun `a new call site is reported with its file name`() {
    val problems =
      FadeEdgeCoverageRules.check(
        coveredSources() +
          ("/repo/features/new/src/main/kotlin/com/nullnumber1/aifit/NewScreen.kt" to
            "Modifier.fadeOverflowToBackground(true, background, size, offset)"),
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
      )
    assertEquals(emptyList(), problems)
  }

  @Test
  fun `a covered file without a call site is reported as stale`() {
    val first = FadeEdgeCoverageRules.covered.keys.first()
    val problems =
      FadeEdgeCoverageRules.check(coveredSources().filterNot { (path, _) -> path.endsWith(first) })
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
      ),
    )
  }
}
