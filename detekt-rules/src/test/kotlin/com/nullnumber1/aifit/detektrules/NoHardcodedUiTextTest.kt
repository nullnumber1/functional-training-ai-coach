package com.nullnumber1.aifit.detektrules

import dev.detekt.api.Config
import dev.detekt.test.lint
import dev.detekt.test.utils.compileForTest
import java.nio.file.Files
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
  fun `reports BasicText positional and named literals`() {
    val code =
      """
      import androidx.compose.foundation.text.BasicText

      @Composable
      fun Screen() {
        BasicText("Hello")
        BasicText(text = "Hello")
      }
      """
        .trimIndent()
    assertEquals(2, rule.lint(code).size)
  }

  @Test
  fun `ignores BasicText literals in test fixture files`() {
    val code =
      """
      import androidx.compose.foundation.text.BasicText

      @Composable
      fun FixtureScreen() {
        BasicText("Hello")
        BasicText(text = "Hello")
      }
      """
        .trimIndent()
    val directory = Files.createTempDirectory("no-hardcoded-ui-text")
    val fixtures = Files.createDirectories(directory.resolve("src/testFixtures/kotlin"))
    val source = Files.writeString(fixtures.resolve("FixtureScreen.kt"), code)
    source.toFile().deleteOnExit()
    directory.toFile().deleteOnExit()

    assertEquals(
      emptyList<String>(),
      rule.lint(compileForTest(source)).map { it.entity.ktElement.text },
    )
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
        Text("%1${'$'}s")
        Text("%.2f")
        Text("5")
        Text("...")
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
