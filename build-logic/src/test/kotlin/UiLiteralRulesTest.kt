import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UiLiteralRulesTest {

  private fun lines(source: String, production: Boolean = true) =
    UiLiteralRules.scan(source, production).map { it.line }

  @Test
  fun `Text literal and contentDescription literal are violations`() {
    val source =
      """
      Text("Start")
      Icon(
        contentDescription = "Back",
        modifier = Modifier.testTag("back"),
      )
      Text(
        modifier = Modifier.padding(8.dp),
        text = "Retry",
      )
      """
        .trimIndent()
    assertEquals(listOf(1, 3, 8), lines(source))
    assertTrue(
      UiLiteralRules.scan(source).all { "stringResource" in it.message },
    )
  }

  @Test
  fun `named UI arguments are violations and local declarations are not`() {
    val source =
      """
      Text(
        text = "Start",
        label = "Go",
        title = "Workout",
        placeholder = "Search",
        supportingText = "Required",
        headline = "Summary",
        message = "Saved",
      )
      val text = "internal"
      """
        .trimIndent()
    assertEquals(listOf(2, 3, 4, 5, 6, 7, 8), lines(source))
  }

  @Test
  fun `preview bodies and test sources are exempt`() {
    val source =
      """
      @Preview
      @Composable
      private fun StartPreview() {
        Text("Start")
        Icon(contentDescription = "Back")
      }

      @Composable
      fun Start() {
        Text("Start")
      }
      """
        .trimIndent()
    assertEquals(listOf(10), lines(source))
    assertEquals(emptyList(), lines(source, production = false))
  }

  @Test
  fun `animation labels are violations unless they come from a resource`() {
    val source =
      """
      val color by animateColorAsState(targetValue = Color.Red, label = "run phase container")
      val transition = rememberInfiniteTransition(label = "loading-dots")
      AnimatedContent(targetState = 1, label = "rolling character") {}
      val other by animateColorAsState(targetValue = Color.Red, label = stringResource(R.string.x))
      """
        .trimIndent()
    assertEquals(listOf(1, 2, 3), lines(source))
  }

  @Test
  fun `resource call, symbols and testTag are not violations`() {
    val source =
      """
      Text(stringResource(R.string.x))
      Text(text = stringResource(R.string.x))
      Text("+")
      Text("5")
      Icon(Modifier.testTag("back"))
      // Text("Back")
      val message = "internal"
      """
        .trimIndent()
    assertEquals(emptyList(), lines(source))
  }
}
