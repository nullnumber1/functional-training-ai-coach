import kotlin.test.Test
import kotlin.test.assertEquals

class DesignTokenRulesTest {

  private fun lines(code: String) = DesignTokenRules.scan(code).map { it.line }.distinct()

  @Test
  fun `color literals in every spelling are caught`() {
    val code =
      """
      val a = Color(0xFF112233)
      val b = Color(0XFF112233)
      val c = Color (0x11)
      val d = Color(red = 1f, green = 0f, blue = 0f)
      val e = Color.hsv(10f, 1f, 1f)
      val f = Color.DarkGray
      val g = android.graphics.Color.RED
      val h = colorResource(R.color.brand)
      """
        .trimIndent()
    assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8), lines(code))
  }

  @Test
  fun `raw dp and sp in every spelling are caught`() {
    val code =
      """
      Modifier.padding(4.dp)
      Modifier.padding(4f.dp)
      Modifier.padding(4.0f.dp)
      Modifier.padding(1_000.dp)
      Modifier.padding(Dp(4f))
      Modifier.size(16 .dp)
      Text(fontSize = 14.sp)
      Modifier.border(0.5.dp, color)
      Modifier.border(0.25f.dp, color)
      Modifier.border(0.05.dp, color)
      """
        .trimIndent()
    assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), lines(code))
  }

  @Test
  fun `allowed values pass`() {
    val code =
      """
      Modifier.padding(0.dp)
      Modifier.padding(0f.dp)
      Modifier.padding(0.0.dp)
      Modifier.padding(00.dp)
      Modifier.padding(AppTheme.spacing.l)
      val c = Color.Unspecified
      val t = Color.Transparent
      val scheme = MaterialTheme.colorScheme.primary
      val half = size.dp / 2
      """
        .trimIndent()
    assertEquals(emptyList(), lines(code))
  }

  @Test
  fun `strings and comments are ignored but code after them is checked`() {
    val code =
      """
      val url = "http://example.test" ; Modifier.padding(4.dp)
      // Modifier.padding(4.dp)
      /* Color(0xFF000000) /* nested 8.dp */ still comment 2.dp */
      /** KDoc mentions 12.dp */
      val s = "Color(0xFF000000) and 4.dp"
      val raw = ${"\"\"\""}Color.Red 4.dp${"\"\"\""}
      val ch = '"'; Modifier.padding(6.dp)
      """
        .trimIndent()
    assertEquals(listOf(1, 7), lines(code))
  }

  @Test
  fun `line numbers survive multi line comments and strings`() {
    val q = "\"".repeat(3)
    val code =
      listOf("/*", "", "*/", "val x = $q", "", q, "Modifier.padding(3.dp)").joinToString("\n")
    assertEquals(listOf(7), lines(code))
  }

  private fun resourceLines(fileName: String, xml: String) =
    DesignTokenRules.scanResource(fileName, xml).map { it.line }

  @Test
  fun `color element in values xml is caught even outside colors xml`() {
    val xml =
      """
      <resources>
          <style name="Theme.Feature" parent="Theme.Material3" />
          <color name="brand">#FF0000</color>
      </resources>
      """
        .trimIndent()
    assertEquals(listOf(3), resourceLines("values/styles.xml", xml))
  }

  @Test
  fun `hex color in a drawable attribute is caught`() {
    val xml =
      """
      <vector>
          <path android:fillColor="#FF000000" />
      </vector>
      """
        .trimIndent()
    assertEquals(listOf(2), resourceLines("drawable/ic_feature.xml", xml))
  }

  @Test
  fun `theme references in drawables are allowed`() {
    val xml =
      """
      <vector>
          <path android:fillColor="?attr/colorPrimary" />
          <path android:fillColor="@color/brand" />
      </vector>
      """
        .trimIndent()
    assertEquals(emptyList(), resourceLines("drawable/ic_feature.xml", xml))
  }

  @Test
  fun `strings without a color element pass and commented colors are ignored`() {
    val xml =
      """
      <resources>
          <string name="workout">Workout</string>
          <!-- <color name="old">#FF0000</color> -->
      </resources>
      """
        .trimIndent()
    assertEquals(emptyList(), resourceLines("values/strings.xml", xml))
  }
}
