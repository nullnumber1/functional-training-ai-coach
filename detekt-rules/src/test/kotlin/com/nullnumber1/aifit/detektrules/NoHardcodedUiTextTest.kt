package com.nullnumber1.aifit.detektrules

import dev.detekt.api.Config
import dev.detekt.test.lint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoHardcodedUiTextTest {

  private val rule = NoHardcodedUiText(Config.empty)

  @Test
  fun `reports positional and named Text literals`() {
    val code =
      """
      import androidx.compose.material3.Text

      @Composable
      fun Screen() {
        Text("Start")
        Text(text = "Retry")
      }
      """
        .trimIndent()
    assertEquals(2, rule.lint(code).size)
  }

  @Test
  fun `reports core UI label title and contentDescription literals`() {
    val code =
      """
      import com.nullnumber1.aifit.core.ui.component.AssetImage
      import com.nullnumber1.aifit.core.ui.component.EmptyState
      import com.nullnumber1.aifit.core.ui.component.StatusBadge

      @Composable
      fun Screen() {
        EmptyState(title = "No workouts", body = "")
        StatusBadge(label = "Done")
        AssetImage(path = "assets/a.png", contentDescription = "Back")
      }
      """
        .trimIndent()
    assertEquals(3, rule.lint(code).size)
  }

  @Test
  fun `ignores resources previews and non translatable literals`() {
    val code =
      """
      import androidx.compose.material3.Text
      import androidx.compose.ui.tooling.preview.Preview

      @Composable
      fun Screen() {
        Text(stringResource(R.string.start))
        Text("%d")
        Text("5")
        val text = "internal"
      }

      @Preview
      @Composable
      private fun ScreenPreview() {
        Text("Start")
      }
      """
        .trimIndent()
    assertEquals(emptyList<String>(), rule.lint(code).map { it.entity.ktElement.text })
  }

  @Test
  fun `ignores test functions`() {
    val code =
      """
      import androidx.compose.material3.Text

      @Test
      fun screenRendersTitle() {
        Text("Start")
      }
      """
        .trimIndent()
    assertEquals(emptyList<String>(), rule.lint(code).map { it.entity.ktElement.text })
  }

  @Test
  fun `provider registers the rule in the ui text rule set`() {
    val provider = UiTextRuleSetProvider()
    assertEquals("ui-text", provider.ruleSetId.value)
    assertTrue(provider.instance().rules.keys.any { it.value == "NoHardcodedUiText" })
  }
}
