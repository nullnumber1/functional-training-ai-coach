import kotlin.test.Test
import kotlin.test.assertEquals

class PreviewCoverageRulesTest {

  private val screen =
    """
    @Composable
    fun HomeScreen(modifier: Modifier = Modifier) { Text("x") }

    @Composable
    private fun Row() {}

    @Composable
    internal fun Helper() {}

    @Preview
    @Composable
    private fun HomeScreenPreview() { AppTheme { HomeScreen() } }
    """
      .trimIndent()

  private val test =
    "class T { fun t() { setContent { HomeScreen() }; onRoot().captureRoboImage() } }"

  @Test
  fun `only public composables are collected, previews excluded`() {
    assertEquals(listOf("HomeScreen"), PreviewCoverageRules.publicComposables(screen))
  }

  @Test
  fun `generic composables and screens named like previews are collected`() {
    val code =
      """
      @Composable
      fun <T> Picker(items: List<T>) {}

      @Composable
      fun WorkoutPreview(id: Long) {}

      @Preview
      @Composable
      fun PickerPreview() { Picker(listOf(1)) }
      """
        .trimIndent()
    assertEquals(listOf("Picker", "WorkoutPreview"), PreviewCoverageRules.publicComposables(code))
  }

  @Test
  fun `a preview body ends at its closing brace`() {
    val code =
      """
      @Preview
      @Composable
      private fun APreview() { Other() }
      @Composable fun Target() {}
      """
        .trimIndent()
    val shot = "fun t() { setContent { Target() }; captureRoboImage() }"
    assertEquals(
      listOf("Target — no @Preview calls it"),
      PreviewCoverageRules.check(listOf(code), listOf(shot)),
    )
  }

  @Test
  fun `covered composable passes`() {
    assertEquals(emptyList(), PreviewCoverageRules.check(listOf(screen), listOf(test)))
  }

  @Test
  fun `missing preview and screenshot are both reported`() {
    val bare = "@Composable\nfun Bare() {}"
    assertEquals(
      listOf("Bare — no @Preview calls it", "Bare — no screenshot test calls it"),
      PreviewCoverageRules.check(listOf(bare), listOf(test)),
    )
  }

  @Test
  fun `a test without captureRoboImage does not count`() {
    val plainTest = "class T { fun t() { setContent { HomeScreen() } } }"
    assertEquals(
      listOf("HomeScreen — no screenshot test calls it"),
      PreviewCoverageRules.check(listOf(screen), listOf(plainTest)),
    )
  }

  @Test
  fun `mentions in comments or strings do not count`() {
    val fakeTest =
      listOf("// HomeScreen()", "val s = ${'"'}HomeScreen()${'"'}; captureRoboImage()")
        .joinToString("\n")
    assertEquals(
      listOf("HomeScreen — no screenshot test calls it"),
      PreviewCoverageRules.check(listOf(screen), listOf(fakeTest)),
    )
  }

  @Test
  fun `trailing lambda calls count`() {
    val theme =
      """
      @Composable
      fun Themed(content: @Composable () -> Unit) {}
      @Preview
      @Composable
      private fun P() { Themed { } }
      """
        .trimIndent()
    val shot = "fun t() { setContent { Themed { } }; captureRoboImage() }"
    assertEquals(emptyList(), PreviewCoverageRules.check(listOf(theme), listOf(shot)))
  }
}
