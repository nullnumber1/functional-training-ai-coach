package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertCenteredIconLabel
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi")
class ButtonIconLabelTest {
  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "button_icon_label_light")

  @Test
  @Config(fontScale = 2f)
  fun darkDoubleFont() = capture(ThemeMode.Dark, "button_icon_label_font_2_dark")

  @Test
  fun `the group holds after the label gets longer and shorter again`() {
    var label by mutableStateOf(SHORT)
    show {
      ButtonIconLabel(Icons.Default.Check, label, style = MaterialTheme.typography.titleMedium)
    }
    val oneLine = height()
    compose.assertCenteredIconLabel(button())

    label = LONG
    compose.waitForIdle()
    assertTrue("the long label does not wrap", height() > oneLine)
    compose.assertCenteredIconLabel(button())

    label = SHORT
    compose.waitForIdle()
    assertEquals(oneLine, height())
    compose.assertCenteredIconLabel(button())
  }

  /** The row that every button used before is the reference for a label of one line. */
  @Test
  fun `a label of one line is laid out as a plain row`() {
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            Button(onClick = {}, modifier = Modifier.fillMaxWidth().testTag(BUTTON)) {
              ButtonIconLabel(
                Icons.Default.Check,
                SHORT,
                iconModifier = Modifier.testTag(ICON),
                style = MaterialTheme.typography.labelLarge,
              )
            }
            Button(onClick = {}, modifier = Modifier.fillMaxWidth().testTag(PLAIN_BUTTON)) {
              // Placed by the row of the button itself, as before the shared composable.
              Icon(
                Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.testTag(PLAIN_ICON),
              )
              Spacer(Modifier.width(8.dp))
              Text(SHORT, style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
    }
    compose.waitForIdle()

    assertEquals(offsets(PLAIN_BUTTON, PLAIN_ICON), offsets(BUTTON, ICON))
  }

  @Test
  @Config(fontScale = 2f)
  fun `loading takes the place of the icon`() {
    var loading by mutableStateOf(false)
    show { ButtonIconLabel(Icons.Default.Check, LONG, loading = loading) }
    assertEquals(0, progressIndicators())

    // The indicator never stops, so the clock is moved by hand from here.
    compose.mainClock.autoAdvance = false
    compose.runOnUiThread {
      loading = true
      Snapshot.sendApplyNotifications()
    }
    compose.mainClock.advanceTimeBy(100)
    assertEquals(1, progressIndicators())
    compose.assertCenteredIconLabel(button())
  }

  @Test
  fun `a screen reader gets one button with the label`() {
    show { ButtonIconLabel(Icons.Default.Check, SHORT) }

    val node = compose.onNode(hasClickAction() and hasText(SHORT))
    node.assertTextEquals(SHORT)
    val config = node.fetchSemanticsNode().config
    assertEquals(Role.Button, config[SemanticsProperties.Role])
    assertEquals(null, config.getOrNull(SemanticsProperties.ContentDescription))
  }

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          Column {
            Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
              ButtonIconLabel(Icons.Default.Check, SHORT)
            }
            Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
              ButtonIconLabel(Icons.Default.Check, LONG)
            }
          }
        }
      }
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun show(content: @Composable () -> Unit) {
    compose.setContent {
      AppTheme {
        Surface {
          Button(onClick = {}, modifier = Modifier.width(300.dp).testTag(BUTTON)) { content() }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun button() = compose.onNodeWithTag(BUTTON)

  private fun height(): Int = button().fetchSemanticsNode().size.height

  private fun progressIndicators(): Int =
    unmerged(BUTTON).descendants().count {
      it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null
    }

  /** Position of the icon and of the text inside the button, and the size of the button. */
  private fun offsets(button: String, icon: String): List<Any> {
    val node = unmerged(button)
    val text =
      node.descendants().single {
        it.config.getOrNull(SemanticsProperties.Text) != null
      }
    return listOf(
      unmerged(icon).positionInRoot - node.positionInRoot,
      text.positionInRoot - node.positionInRoot,
      text.size,
      node.size,
    )
  }

  private fun unmerged(tag: String): SemanticsNode =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

  private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap {
    listOf(it) + it.descendants()
  }

  private companion object {
    const val BUTTON = "button"
    const val PLAIN_BUTTON = "plain-button"
    const val ICON = "icon"
    const val PLAIN_ICON = "plain-icon"
    const val SHORT = "Сохранить"
    const val LONG = "Указать состояние и составить тренировку"
  }
}
