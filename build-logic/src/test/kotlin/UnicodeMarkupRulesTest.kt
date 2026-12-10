import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnicodeMarkupRulesTest {

  private fun kotlinLines(source: String) = UnicodeMarkupRules.scanKotlin(source).map { it.line }

  private fun testKotlinLines(source: String) =
    UnicodeMarkupRules.scanKotlin(source, production = false).map { it.line }

  private fun resourceLines(xml: String) = UnicodeMarkupRules.scanResource(xml).map { it.line }

  @Test
  fun `resource separator and ellipsis are violations`() {
    val xml =
      """
      <resources>
          <string name="a">%1${'$'}s · %2${'$'}s</string>
          <string name="b">Building your workout…</string>
      </resources>
      """
        .trimIndent()
    assertEquals(listOf(2, 3), resourceLines(xml))
  }

  @Test
  fun `resource value made of one separator is a violation`() {
    val xml =
      """
      <resources>
          <string name="plus">+</string>
          <string name="minus">-</string>
          <string name="dash">—</string>
          <string name="slash">/</string>
          <string name="pipe">|</string>
          <string name="u_minus">−</string>
      </resources>
      """
        .trimIndent()
    assertEquals(listOf(2, 3, 4, 5, 6, 7), resourceLines(xml))
  }

  @Test
  fun `fraction pattern and trailing dots in a resource are violations`() {
    val xml =
      """
      <resources>
          <string name="fraction">%1${'$'}d / %2${'$'}d</string>
          <string name="loading">Loading...</string>
          <string name="sentence">Save / restart later</string>
      </resources>
      """
        .trimIndent()
    assertEquals(listOf(2, 3), resourceLines(xml))
  }

  @Test
  fun `arrow in a Kotlin literal is a violation but the same text in comments is not`() {
    val source =
      """
      Text("Overhead press → Push-up")
      // Text("Overhead press → Push-up")
      /* Text("Overhead press → Push-up") */
      /** KDoc: "→" is only an example. */
      Text("Overhead press and Push-up")
      """
        .trimIndent()
    assertEquals(listOf(1), kotlinLines(source))
  }

  @Test
  fun `escaped unicode in a Kotlin literal is a violation`() {
    val source = """Text("Overhead press \u2192 Push-up")"""
    assertEquals(listOf(1), kotlinLines(source))
  }

  @Test
  fun `quotes, em dash inside a sentence and a bare separator outside values pass`() {
    val xml =
      """
      <resources>
          <string name="em">Take a break — then continue</string>
          <string name="spoken">He said "go" and stopped</string>
      </resources>
      """
        .trimIndent()
    assertEquals(emptyList(), resourceLines(xml))
    val source =
      """
      Text("Take a break — then continue")
      val label = "He said \"go\""
      val ratio = count / total
      """
        .trimIndent()
    assertEquals(emptyList(), kotlinLines(source))
  }

  @Test
  fun `Russian resource values are scanned for forbidden markup too`() {
    val xml =
      """
      <resources>
          <string name="ru_start">Начать →</string>
          <plurals name="ru_minutes">
              <item quantity="few">%1${'$'}s минуты…</item>
          </plurals>
      </resources>
      """
        .trimIndent()
    assertEquals(listOf(2, 4), resourceLines(xml))
  }

  @Test
  fun `only string and plurals item values are scanned and XML comments are ignored`() {
    val xml =
      """
      <resources>
          <!-- <string name="old">→</string> -->
          <string-array><item>→</item></string-array>
          <plurals name="workouts">
              <item quantity="one">%1${'$'}d · workout</item>
              <item quantity="other">%1${'$'}d workouts</item>
          </plurals>
      </resources>
      """
        .trimIndent()
    assertEquals(listOf(5), resourceLines(xml))
  }

  @Test
  fun `single separator literals in Kotlin are internal data not UI text`() {
    val source =
      """
      val pipe = "|"
      val plus = "+"
      """
        .trimIndent()
    assertEquals(emptyList(), kotlinLines(source))
  }

  @Test
  fun `numeric character references cannot hide a forbidden symbol`() {
    val xml =
      """
      <resources>
          <string name="next">&#8594; Next</string>
          <string name="minus">&#x2212;</string>
      </resources>
      """
        .trimIndent()
    assertEquals(listOf(2, 3), resourceLines(xml))
  }

  @Test
  fun `geometric figures and emoji are violations`() {
    val source =
      """
      Text("★ Favorite")
      Text("🔥 Great")
      """
        .trimIndent()
    assertEquals(listOf(1, 2), kotlinLines(source))
  }

  @Test
  fun `violation message names the forbidden character`() {
    val violation = UnicodeMarkupRules.scanKotlin("""Text("→")""").single()
    assertEquals("unicode markup '→' in UI text: use native layout (DESIGN.md)", violation.message)
  }

  @Test
  fun `ellipsis overflow modes are violations only in production`() {
    val source =
      """
      Text(text, overflow = TextOverflow.Ellipsis)
      Text(text, overflow = TextOverflow.StartEllipsis)
      Text(text, overflow = TextOverflow.MiddleEllipsis)
      Text(text, overflow = TextOverflow.Clip)
      // Text(text, overflow = TextOverflow.Ellipsis)
      val sample = "TextOverflow.Ellipsis is documented here"
      """
        .trimIndent()
    assertEquals(listOf(1, 2, 3), kotlinLines(source))
    assertEquals(emptyList(), testKotlinLines(source))
    assertTrue(
      UnicodeMarkupRules.scanKotlin(source).all { "fadeOverflow" in it.message },
    )
  }
}
