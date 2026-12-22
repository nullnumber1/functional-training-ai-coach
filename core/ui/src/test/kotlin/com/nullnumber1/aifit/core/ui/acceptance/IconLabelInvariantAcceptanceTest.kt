package com.nullnumber1.aifit.core.ui.acceptance

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabelPart
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabelPartKey
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val WRAPPED = "Synthetic responsibilities acknowledgement"
private const val SINGLE = "Save"

/** Wide enough for each word of [WRAPPED], too narrow for all of them on one line. */
private val NARROW_BUTTON = 300.dp

/** Acceptance tests of #714: every screen that checks its layout also checks icons of buttons. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class IconLabelInvariantAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `a wrapped label with a distant icon is reported with its gap`() {
    show { MarkedButton(WRAPPED, gap = 8.dp) }
    val gap = gapDp()
    assertTrue(gap > 13f, "setup: the icon is $gap dp from the text")

    val message = assertNotNull(violation(), "an icon $gap dp from its label was accepted")

    assertTrue(WRAPPED in message, "the label is not named: $message")
    val numbers = Regex("""\d+(?:[.,]\d+)?""").findAll(message.replace(WRAPPED, ""))
    val named = numbers.map { it.value.replace(',', '.').toFloat() }.toList()
    assertTrue(named.any { abs(it - gap) <= 1f }, "the gap of $gap dp is not named: $message")
  }

  @Test
  fun `a gap over 12 dp is reported for one line`() {
    show { MarkedButton(SINGLE, gap = 14.dp) }

    assertNotNull(violation(), "a gap of 14 dp was accepted")
  }

  @Test
  fun `a gap under 4 dp is reported`() {
    show { MarkedButton(SINGLE, gap = 2.dp) }

    assertNotNull(violation(), "a gap of 2 dp was accepted")
  }

  @Test fun `a gap of 4 dp passes`() = assertAccepted { MarkedButton(SINGLE, gap = 4.dp) }

  @Test fun `a gap of 12 dp passes`() = assertAccepted { MarkedButton(SINGLE, gap = 12.dp) }

  @Test
  fun `the shared group passes with a wrapped label`() {
    assertAccepted { SharedButton(WRAPPED) }

    assertTrue(lineCount() > 1, "setup: the label wraps")
    assertTrue(gapDp() in 7.9f..12.1f, "the icon is ${gapDp()} dp from the text")
  }

  @Test
  fun `the shared group passes with a label of one line`() {
    assertAccepted { SharedButton(SINGLE) }

    assertEquals(1, lineCount(), "setup: the label has one line")
    assertTrue(gapDp() in 7.9f..12.1f, "the icon is ${gapDp()} dp from the text")
  }

  @Test
  fun `a button without an icon passes`() = assertAccepted {
    Button(onClick = {}, modifier = Modifier.width(NARROW_BUTTON)) {
      Text(WRAPPED, textAlign = TextAlign.Center)
    }
  }

  @Test
  fun `the marks of the group are not announced`() {
    show { SharedButton(WRAPPED) }

    val config = compose.onNode(hasClickAction()).fetchSemanticsNode().config
    assertEquals(Role.Button, config[SemanticsProperties.Role])
    assertEquals(listOf(WRAPPED), config[SemanticsProperties.Text].map { it.text })
    assertNull(config.getOrNull(SemanticsProperties.ContentDescription))
    assertNull(config.getOrNull(SemanticsProperties.StateDescription))
  }

  // Break scenario 3.
  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `Retry of an error keeps its icon next to the label`() {
    assertAccepted { ErrorState(title = "Ошибка", body = "Нет сети", onRetry = {}) }

    assertTrue(gapDp() in 7.9f..12.1f, "the icon is ${gapDp()} dp from the text")
  }

  private fun assertAccepted(content: @Composable () -> Unit) {
    show(content)
    assertNull(violation())
  }

  private fun violation(): String? = runCatching {
    compose.assertLayoutInvariants(compose.onRoot())
  }
    .exceptionOrNull()
    ?.let { it.message ?: it.toString() }

  private fun show(content: @Composable () -> Unit) {
    compose.setContent { AppTheme { Surface(content = content) } }
    compose.waitForIdle()
  }

  @Composable
  private fun SharedButton(label: String) {
    Button(onClick = {}, modifier = Modifier.width(NARROW_BUTTON)) {
      ButtonIconLabel(icon = Icons.Default.Check, label = label)
    }
  }

  /** Marked like the shared group, but the text takes all the width it can get. */
  @Composable
  private fun MarkedButton(label: String, gap: Dp) {
    Button(onClick = {}, modifier = Modifier.width(NARROW_BUTTON)) {
      Icon(
        Icons.Default.Check,
        contentDescription = null,
        modifier = Modifier.semantics { this[ButtonIconLabelPartKey] = ButtonIconLabelPart.Icon },
      )
      Spacer(Modifier.width(gap))
      Text(
        label,
        textAlign = if (label == WRAPPED) TextAlign.Center else TextAlign.Start,
        modifier =
          Modifier.fillMaxWidth().semantics {
            this[ButtonIconLabelPartKey] = ButtonIconLabelPart.Label
          },
      )
    }
  }

  private fun lineCount(): Int = layout().lineCount

  /** From the icon to the start of the widest line of the text. */
  private fun gapDp(): Float {
    val icon = part(ButtonIconLabelPart.Icon).fetchSemanticsNode()
    val text = textNode().fetchSemanticsNode()
    val layout = layout()
    val centered = layout.layoutInput.style.textAlign == TextAlign.Center
    val start =
      (0 until layout.lineCount).minOf { line ->
        val left = layout.getLineLeft(line)
        // The reported paragraph can be wider than the text on the screen.
        if (centered) (text.size.width - (layout.getLineRight(line) - left)) / 2f else left
      }
    val gap = text.positionInRoot.x + start - icon.boundsInRoot.right
    return gap / compose.density.density
  }

  private fun layout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    val action = textNode().fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
    assertEquals(true, action?.invoke(layouts), "setup: the label is laid out")
    return layouts.single()
  }

  private fun textNode() = part(ButtonIconLabelPart.Label)

  private fun part(part: ButtonIconLabelPart) =
    compose.onNode(
      SemanticsMatcher.expectValue(ButtonIconLabelPartKey, part),
      useUnmergedTree = true,
    )
}
