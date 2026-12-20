package com.nullnumber1.aifit.core.ui.testing

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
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
                // An editable node needs a label of its own for the accessibility checks.
                contentDescription = "Value"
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
  fun `an undersized clickable element is reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          // A plain View keeps the real 40 dp bounds: Compose extends the accessibility
          // touch target of a clickable node to the 48 dp minimum, which hides the defect.
          AndroidView(
            factory = { context ->
              View(context).apply {
                isClickable = true
                contentDescription = "Small button"
              }
            },
            modifier = Modifier.size(40.dp),
          )
        }
      }
    }
    val failure = runCatching { compose.assertLayoutInvariants(compose.onRoot()) }.exceptionOrNull()
    assertNotNull("an undersized touch target was accepted", failure)
    assertTrue(
      "expected a touch target result, got: ${failure!!.message}",
      failure.message.orEmpty().contains("TouchTargetSizeCheck"),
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
}
