package com.nullnumber1.aifit.core.ui.testing

import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.BlockSummary
import com.nullnumber1.aifit.core.ui.component.ButtonGroupOverflowSlot
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabelPart
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabelPartKey
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class LayoutInvariantsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `clipped text is reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          Text("A label far too long for its box", maxLines = 1, modifier = Modifier.width(40.dp))
        }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("clipped text was accepted", failure)
    assertTrue(failure!!.message!!.contains("visual overflow"))
  }

  @Test
  fun `a break inside a word is reported`() {
    compose.setContent {
      AppTheme {
        Surface { Text("Тренировка", fontSize = 24.sp, modifier = Modifier.width(48.dp)) }
      }
    }
    val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
    val node = compose.onNodeWithText("Тренировка").fetchSemanticsNode()
    val action = node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult]
    check(action.action!!.invoke(layouts))
    check(layouts.single().lineCount > 1) { "the word must wrap for the check to be meaningful" }

    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("a mid-word break was accepted", failure)
    assertTrue(failure!!.message!!.contains("wraps inside"))
  }

  @Test
  fun `a break between words passes`() {
    compose.setContent {
      AppTheme {
        Surface { Text("Тренировка длится долго", modifier = Modifier.width(160.dp)) }
      }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `a long text wrapped between words passes`() {
    val text = "A long line of text that wraps between words and stays readable"
    compose.setContent {
      AppTheme { Surface { Text(text, modifier = Modifier.width(160.dp)) } }
    }
    val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
    val node = compose.onNodeWithText(text).fetchSemanticsNode()
    val action = node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult]
    check(action.action!!.invoke(layouts))
    check(layouts.single().lineCount > 2) { "the text must wrap for the check to be meaningful" }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `an editable node is not checked for overflow on itself`() {
    val value = "A label far too long for its box"
    compose.setContent {
      AppTheme {
        Surface {
          Text(
            value,
            maxLines = 1,
            modifier =
              Modifier.width(40.dp).semantics {
                // A text field puts SetText on its own node, not on a parent like its label.
                setText { true }
              },
          )
        }
      }
    }
    val node = compose.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()
    assertNotNull(
      "the editable node has no set-text action",
      node.config.getOrNull(SemanticsActions.SetText),
    )
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertTrue("the clipped editable node was reported: ${failure?.message}", failure == null)
  }

  @Test
  fun `accessibility checks of the rule run on the current screen`() {
    compose.setContent {
      AppTheme {
        Surface {
          // The accessibility framework evaluates platform views only under Robolectric, so a
          // clickable View without a label is the defect that proves the checks run.
          AndroidView(
            factory = { context -> View(context).apply { isClickable = true } },
            modifier = Modifier.size(48.dp),
          )
        }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("an unlabeled clickable view was accepted", failure)
    assertTrue(
      "expected an accessibility check failure, got: $failure",
      failure!!.javaClass.simpleName == "AccessibilityViewCheckException",
    )
  }

  @Test
  fun `an element wholly outside the root is reported`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.testTag("root").size(200.dp)) {
          Text("Outside", Modifier.offset(x = 260.dp))
        }
      }
    }
    val root = compose.onNodeWithTag("root")
    val outside = compose.onNodeWithText("Outside").fetchSemanticsNode()
    check(outside.boundsInRoot.left >= root.fetchSemanticsNode().boundsInRoot.right) {
      "the node must be wholly outside the root"
    }
    val failure = runCatching { compose.assertLayoutInvariants(root) }.exceptionOrNull()
    assertNotNull("content outside the root was accepted", failure)
    assertTrue(failure!!.message!!.contains("outside the root bounds"))
  }

  @Test
  fun `text that fills its parent without clipping passes`() {
    compose.setContent {
      AppTheme { Surface { Text("Back squat", modifier = Modifier.fillMaxWidth()) } }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `faded text is allowed to overflow`() {
    compose.setContent {
      AppTheme {
        Surface {
          Text(
            "A label far too long for its box",
            maxLines = 1,
            modifier =
              Modifier.width(40.dp).fadeOverflow(overflowing = true, FadeOverflowOrientation.End),
          )
        }
      }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `ellipsized text marked as truncating passes`() {
    compose.setContent {
      AppTheme {
        Surface {
          Text(
            "A label far too long for its box",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(40.dp).semantics { this[FadedOverflow] = true },
          )
        }
      }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `an element below the sheet bottom is reported`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.testTag("sheet").height(200.dp)) {
          Box(Modifier.fillMaxSize()) {
            Text("Visible", Modifier.align(Alignment.TopStart))
            Text("Hidden", Modifier.offset(y = 170.dp))
          }
        }
      }
    }
    val sheet = compose.onNodeWithTag("sheet")
    val bottom =
      sheet.fetchSemanticsNode().boundsInRoot.bottom - with(compose.density) { 24.dp.toPx() }
    val failure = runCatching {
      compose.assertLayoutInvariants(sheet, sheetBottomPx = bottom)
    }
      .exceptionOrNull()
    assertNotNull("content below the sheet bottom was accepted", failure)
    assertTrue(failure!!.message!!.contains("below the sheet bottom"))
  }

  @Test
  fun `an element fully below the sheet bottom is reported`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.testTag("sheet").height(300.dp)) {
          Box(Modifier.fillMaxSize()) {
            Text("Visible", Modifier.align(Alignment.TopStart))
            Text("Fully hidden", Modifier.offset(y = 220.dp))
          }
        }
      }
    }
    val sheet = compose.onNodeWithTag("sheet")
    val bottom =
      sheet.fetchSemanticsNode().boundsInRoot.bottom - with(compose.density) { 100.dp.toPx() }
    val hidden = compose.onNodeWithText("Fully hidden").fetchSemanticsNode()
    check(hidden.boundsInRoot.top >= bottom) {
      "the node must be fully below the inset: top=${hidden.boundsInRoot.top}, bottom=$bottom"
    }
    val failure = runCatching {
      compose.assertLayoutInvariants(sheet, sheetBottomPx = bottom)
    }
      .exceptionOrNull()
    assertNotNull("content fully below the sheet bottom was accepted", failure)
    assertTrue(failure!!.message!!.contains("below the sheet bottom"))
  }

  @Test
  fun `a clickable box below the touch target is reported`() {
    compose.setContent {
      // Without a platform minimum the clickable is not expanded, so the 24 dp box is measured.
      WithZeroMinimumTouchTarget {
        AppTheme { Surface { Box(Modifier.size(24.dp).testTag("small").clickable {}) } }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("a 24 dp clickable was accepted", failure)
    assertTrue(failure!!.message!!.contains("small"))
    assertTrue(failure.message!!.contains("24x24 dp"))
  }

  @Test
  fun `a small icon inside an icon button passes`() {
    compose.setContent {
      AppTheme {
        Surface {
          IconButton(onClick = {}) {
            Icon(
              Icons.Default.Settings,
              contentDescription = "Settings",
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }
    // IconButton puts its minimum around a 40 dp container, so the platform minimum is what
    // makes the clickable's touch area 48 dp; this runs at the default configuration.
    val touch =
      compose.onNodeWithContentDescription("Settings").fetchSemanticsNode().touchBoundsInRoot
    with(compose.density) {
      assertTrue("touch width ${touch.width.toDp()}", touch.width.toDp() >= 48.dp)
      assertTrue("touch height ${touch.height.toDp()}", touch.height.toDp() >= 48.dp)
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `a small clickable with minimum interactive size passes`() {
    compose.setContent {
      // The clickable is the outermost node, so only the Material modifier can give it 48 dp;
      // the platform minimum is zero here.
      WithZeroMinimumTouchTarget {
        AppTheme {
          Surface {
            Box(Modifier.clickable {}.minimumInteractiveComponentSize().size(24.dp))
          }
        }
      }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `a keyed overflow slot with layout area is still checked`() {
    compose.setContent {
      // The overflow key exempts only an empty slot; a shown slot keeps the 48 dp rule.
      WithZeroMinimumTouchTarget {
        AppTheme {
          Surface {
            Box(
              Modifier.size(24.dp)
                .testTag("slot")
                .semantics { this[ButtonGroupOverflowSlot] = Unit }
                .clickable {},
            )
          }
        }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("a shown 24 dp overflow slot was accepted", failure)
    assertTrue(failure!!.message!!.contains("slot"))
  }

  @Test
  fun `a disabled clickable below the touch target passes`() {
    compose.setContent {
      WithZeroMinimumTouchTarget {
        AppTheme {
          Surface {
            Box(Modifier.size(24.dp).testTag("disabled").clickable(enabled = false) {})
          }
        }
      }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `a clickable clipped by a scroll viewport is not reported`() {
    compose.setContent {
      WithZeroMinimumTouchTarget {
        AppTheme {
          Surface {
            Column(Modifier.height(60.dp).verticalScroll(rememberScrollState(initial = 12))) {
              Box(Modifier.size(24.dp).testTag("scrolled").clickable {})
              Box(Modifier.height(300.dp))
            }
          }
        }
      }
    }
    val node = compose.onNodeWithTag("scrolled").fetchSemanticsNode()
    assertTrue(
      "the clickable must be clipped: ${node.boundsInRoot}",
      node.boundsInRoot.height < with(compose.density) { 24.dp.toPx() },
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `a clickable fully visible in a scroll viewport is still checked`() {
    compose.setContent {
      WithZeroMinimumTouchTarget {
        AppTheme {
          Surface {
            Column(Modifier.height(60.dp).verticalScroll(rememberScrollState())) {
              Box(Modifier.size(24.dp).testTag("visible").clickable {})
              Box(Modifier.height(300.dp))
            }
          }
        }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("a 24 dp clickable inside a scroll viewport was accepted", failure)
    assertTrue(failure!!.message!!.contains("visible"))
  }

  @Test
  fun `an exercise name without a click is reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            Text("Back squat")
            Text("5 sets")
          }
        }
      }
    }
    val failure = runCatching {
      compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf("Back squat"))
    }
      .exceptionOrNull()
    assertNotNull("a plain exercise name was accepted", failure)
    assertTrue(failure!!.message!!.contains("exercise name \"Back squat\" has no click action"))
  }

  @Test
  fun `an exercise name inside a clickable row passes`() {
    compose.setContent {
      AppTheme {
        Surface {
          Column(Modifier.fillMaxWidth().clickable {}.minimumInteractiveComponentSize()) {
            Text("Back squat")
            Text("5 sets")
          }
        }
      }
    }
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf("Back squat"))
    compose.assertLayoutInvariants(
      compose.onRoot(useUnmergedTree = true),
      exerciseNames = setOf("Back squat"),
    )
  }

  @Test
  fun `a block summary without a click is reported`() {
    var onClick by mutableStateOf<(() -> Unit)?>(null)
    compose.setContent {
      AppTheme {
        Surface {
          Column(
            Modifier.fillMaxWidth()
              .semantics { this[BlockSummary] = true }
              .then(onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
              .minimumInteractiveComponentSize(),
          ) {
            Text("Strength")
          }
        }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("a block summary without a click was accepted", failure)
    assertTrue(failure!!.message!!.contains("block summary \"Strength\" has no click action"))

    onClick = {}
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `an icon far from its wrapped label is reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          // The defect of #714: the wrapped text keeps the full width it was offered.
          Button(onClick = {}, modifier = Modifier.width(260.dp)) {
            Icon(
              Icons.Default.Settings,
              contentDescription = null,
              modifier =
                Modifier.semantics { this[ButtonIconLabelPartKey] = ButtonIconLabelPart.Icon },
            )
            Spacer(Modifier.width(8.dp))
            Text(
              WRAPPED_LABEL,
              textAlign = TextAlign.Center,
              modifier =
                Modifier.semantics { this[ButtonIconLabelPartKey] = ButtonIconLabelPart.Label },
            )
          }
        }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("an icon far from its label was accepted", failure)
    val message = failure!!.message!!
    val gap = Regex("""the icon of "$WRAPPED_LABEL" is ([\d.]+) dp from its label""").find(message)
    assertNotNull("the label and the gap are not named: $message", gap)
    assertTrue(message, gap!!.groupValues[1].toFloat() > 12f)
  }

  @Test
  fun `buttons with a wrapped label, a short label and no icon pass`() {
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            Button(onClick = {}, modifier = Modifier.width(260.dp)) {
              ButtonIconLabel(Icons.Default.Settings, WRAPPED_LABEL)
            }
            Button(onClick = {}) { ButtonIconLabel(Icons.Default.Settings, "Открыть") }
            Button(onClick = {}) {
              ButtonIconLabel(Icons.Default.Settings, "Отправить", gap = AppTheme.spacing.xs)
            }
            Button(onClick = {}, modifier = Modifier.width(260.dp)) { Text(WRAPPED_LABEL) }
          }
        }
      }
    }
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private companion object {
    const val WRAPPED_LABEL = "Местоположение спортплощадки"
  }
}

/**
 * Compose expands every clickable to the platform minimum touch target, which hides a small
 * clickable from the invariant. A zero minimum makes the measured touch area the layout size; every
 * other platform value is kept as it is.
 */
@Composable
private fun WithZeroMinimumTouchTarget(content: @Composable () -> Unit) {
  val platform = LocalViewConfiguration.current
  CompositionLocalProvider(
    LocalViewConfiguration provides
      object : ViewConfiguration by platform {
        override val minimumTouchTargetSize = DpSize.Zero
      },
  ) {
    content()
  }
}
