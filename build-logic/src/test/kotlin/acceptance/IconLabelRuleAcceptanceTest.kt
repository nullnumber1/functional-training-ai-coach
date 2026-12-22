import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Acceptance tests of #714: a button in main code takes its icon and text from the shared
 * composable and does not place its own ones.
 */
class IconLabelRuleAcceptanceTest {
  private val buttons =
    listOf("Button", "OutlinedButton", "FilledTonalButton", "ElevatedButton", "TextButton")

  @Test
  fun `every kind of button with its own icon and text is reported`() {
    buttons.forEach { button ->
      val source =
        """
        @Composable
        private fun Save(onClick: () -> Unit) {
          $button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().testTag(name(1)),
          ) {
            Icon(Icons.Default.Check, contentDescription = null)
            Spacer(Modifier.width(AppTheme.spacing.s))
            Text(stringResource(R.string.save))
          }
        }
        """
      assertReported(1, source, button)
    }
  }

  @Test
  fun `an icon and a text inside other content of the button are reported`() {
    assertReported(
      1,
      """
      Button(onClick) {
        if (icon != null) {
          Icon(icon, contentDescription = null)
        }
        Row { Column { Text(label) } }
      }
      """,
      "nested content",
    )
  }

  @Test
  fun `a loading indicator in place of the icon does not hide the pair`() {
    assertReported(
      1,
      """
      TextButton(onClick = onRetry, enabled = !busy) {
        if (busy) LoadingIndicator() else Icon(Icons.Filled.Refresh, contentDescription = null)
        Text(label)
      }
      """,
      "loading indicator",
    )
  }

  @Test
  fun `the content passed by name is reported`() {
    assertReported(
      1,
      """
      Button(
        onClick = onSave,
        content = {
          Icon(Icons.Default.Check, contentDescription = null)
          Text(label)
        },
      )
      """,
      "named content",
    )
  }

  @Test
  fun `two buttons are two reports`() {
    val button =
      """
      Button(onClick = onSave) {
        Icon(icon, null)
        Text(label)
      }
      """
        .trimIndent()
    assertReported(2, "$button\n$button", "two buttons")
  }

  @Test
  fun `buttons with one of the two or with the shared composable pass`() {
    listOf(
        "Button(onClick = onSave) { Text(label) }",
        "Button(onClick = onSave) { Icon(icon, contentDescription = label) }",
        "Button(onClick = onSave) { ButtonIconLabel(Icons.Default.Check, label) }",
        "IconButton(onClick = onBack) { Icon(icon, contentDescription = label) }",
        "Row { Icon(icon, null)\n Text(title)\n Button(onClick = onSave) { Text(label) } }",
        "Button(onClick = onSave) { Text(label) }\nIcon(icon, null)",
        "Row { Icon(icon, null)\n Text(title) }",
        "RadioButton(selected, onClick)\nIcon(icon, null)\nText(title)",
        """Button(onClick = onSave) { /* Icon(icon, null) */ Text("Icon(x)") }""",
      )
      .forEach { assertReported(0, it, it) }
  }

  @Test
  fun `test code may build such a button`() {
    val source = "Button(onClick = {}) { Icon(icon, null)\n Text(label) }"

    assertEquals(emptyList(), CodeRules.scanSource(source, production = false))
  }

  /** At least [count] reports, or none at all for zero. */
  private fun assertReported(count: Int, source: String, case: String) {
    val found = CodeRules.scanSource(source.trimIndent(), production = true)
    assertTrue(if (count == 0) found.isEmpty() else found.size >= count, "$case: $found")
  }
}
