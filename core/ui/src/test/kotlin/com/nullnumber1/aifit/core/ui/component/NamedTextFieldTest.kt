package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val PLAIN = "plain"
private const val NAMED = "named"
private const val NAME = "Synthetic name"
private const val LONG_TEXT = "https://api.example.com/synthetic/path/that/is/wider/than/the/field"

/**
 * The name of [NamedTextField] is there for a screen reader and changes nothing on screen (#731).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class NamedTextFieldTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `an empty field looks the same`() = assertSameLook("")

  @Test fun `a text wider than the field is cut at the same place`() = assertSameLook(LONG_TEXT)

  @Test
  @Config(fontScale = 2f)
  fun `a wide text in a double font is cut at the same place`() = assertSameLook(LONG_TEXT)

  @Test fun `a field with a unit looks the same`() = assertSameLook("62.5", unit = "kg")

  @Test fun `an empty field with a unit looks the same`() = assertSameLook("", unit = "kg")

  @Test
  fun `a field with an error looks the same`() =
    assertSameLook("http://example.test", error = "Synthetic error")

  @Test
  fun `a field without a name and the same field with one`() {
    show("62.5", unit = "kg")

    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/named_text_field.png")
  }

  @Test
  fun `the name is on a node with a size inside the field and not on the field`() {
    show("62.5")

    compose
      .onNodeWithTag(NAMED, useUnmergedTree = true)
      .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    val name =
      compose
        .onNode(
          hasContentDescription(NAME) and hasAnyAncestor(hasTestTag(NAMED)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNode()
        .boundsInRoot
    val field = compose.onNodeWithTag(NAMED).fetchSemanticsNode().boundsInRoot
    assertTrue(name.width > 0f && name.height > 0f, "a screen reader skips an empty node: $name")
    assertTrue(
      name.left >= field.left &&
        name.right <= field.right &&
        name.top >= field.top &&
        name.bottom <= field.bottom,
      "the name $name is outside the field $field",
    )
  }

  private fun assertSameLook(text: String, unit: String? = null, error: String? = null) {
    show(text, unit, error)

    val plain = compose.onNodeWithTag(PLAIN).captureToImage().asAndroidBitmap()
    val named = compose.onNodeWithTag(NAMED).captureToImage().asAndroidBitmap()
    assertTrue(plain.sameAs(named), "the field with a name looks different")
  }

  private fun show(text: String, unit: String? = null, error: String? = null) {
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            Field(PLAIN, text, unit, error, trailingIcon = null)
            NamedTextField(NAME) { name -> Field(NAMED, text, unit, error, name) }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  @Composable
  private fun Field(
    tag: String,
    text: String,
    unit: String?,
    error: String?,
    trailingIcon: @Composable (() -> Unit)?,
  ) {
    OutlinedTextField(
      value = text,
      onValueChange = {},
      trailingIcon = trailingIcon,
      suffix = unit?.let { { Text(it) } },
      supportingText = error?.let { { Text(it) } },
      isError = error != null,
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag(tag),
    )
  }
}
