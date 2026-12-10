package com.nullnumber1.aifit

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.navigation.Destination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Bottom tab labels must fit on one line at double font, in both locales, without ellipsis. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class AppNavigationLabelTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `ru labels fit on one line at double font`() {
    assertAllLabelsFit()
  }

  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  @Test
  fun `en labels fit on one line at double font`() {
    assertAllLabelsFit()
  }

  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  @Test
  fun `ru labels keep the labelMedium font size at normal font`() {
    var expectedFontSize: TextUnit? = null
    val layouts =
      assertAllLabelsFit(fontScale = 1f) {
        expectedFontSize = MaterialTheme.typography.labelMedium.fontSize
      }
    val size = checkNotNull(expectedFontSize)
    labels().forEach { label ->
      assertEquals(
        "label '$label' must keep the style size at fontScale 1",
        size,
        layouts.getValue(label).layoutInput.style.fontSize,
      )
    }
  }

  /** The old unconstrained Text really wraps at 411dp in ru, so the guard above is not vacuous. */
  @Test
  fun `plain label wraps at double font in ru`() {
    compose.setContent {
      AppTheme {
        NavigationBar {
          TAB_LABELS.forEach { resId ->
            NavigationBarItem(
              selected = false,
              onClick = {},
              icon = { Icon(Icons.Filled.Home, contentDescription = null) },
              label = { Text(stringResource(resId)) },
            )
          }
        }
      }
    }
    assertTrue(
      "an unconstrained tab label must wrap at fontScale 2 in ru",
      labels().any { layoutFor(it).lineCount > 1 },
    )
  }

  private fun assertAllLabelsFit(
    fontScale: Float? = null,
    onContent: @Composable () -> Unit = {},
  ): Map<String, TextLayoutResult> {
    compose.setContent {
      AppTheme {
        onContent()
        if (fontScale == null) {
          BottomTabBar(Destination.Home) {}
        } else {
          DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
            BottomTabBar(Destination.Home) {}
          }
        }
      }
    }
    val tabBounds =
      compose
        .onAllNodes(
          SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .map { it.boundsInRoot }
        .sortedBy { it.left }
    assertEquals("expected four tab items", 4, tabBounds.size)
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val edgePadding = edgePaddingPx()
    val textBounds = mutableListOf<Rect>()
    val layouts =
      labels().associateWith { label ->
        val layout = layoutFor(label)
        assertEquals("label '$label' wrapped", 1, layout.lineCount)
        assertFalse("label '$label' visually overflows", layout.hasVisualOverflow)
        assertFalse("label '$label' overflows its width", layout.didOverflowWidth)
        val node = compose.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes()
        val text = node.single().boundsInRoot
        textBounds += text
        val tab = tabBounds[labels().indexOf(label)]
        assertTrue(
          "label '$label' escaped its tab item: $text vs $tab",
          tab.left - BOUNDS_TOLERANCE <= text.left &&
            text.right <= tab.right + BOUNDS_TOLERANCE &&
            tab.top - BOUNDS_TOLERANCE <= text.top &&
            text.bottom <= tab.bottom + BOUNDS_TOLERANCE,
        )
        layout
      }
    val fontSizes = layouts.values.map { it.layoutInput.style.fontSize }.toSet()
    assertEquals("all tab labels must share one font size", 1, fontSizes.size)
    textBounds.sortBy { it.left }
    assertTrue(
      "first label must keep ${AppTheme.spacing.xs} from the left edge: ${textBounds.first().left}",
      textBounds.first().left >= root.left + edgePadding - BOUNDS_TOLERANCE,
    )
    assertTrue(
      "last label must keep ${AppTheme.spacing.xs} from the right edge: ${textBounds.last().right}",
      textBounds.last().right <= root.right - edgePadding + BOUNDS_TOLERANCE,
    )
    return layouts
  }

  private fun edgePaddingPx(): Float {
    val density =
      ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
    return with(Density(density)) { AppTheme.spacing.xs.toPx() }
  }

  private fun layoutFor(label: String): TextLayoutResult {
    val nodes = compose.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes()
    assertEquals("expected one node with text '$label'", 1, nodes.size)
    val layouts = mutableListOf<TextLayoutResult>()
    val action = nodes.single().config[SemanticsActions.GetTextLayoutResult].action
    check(action?.invoke(layouts) == true) { "no text layout for '$label'" }
    return layouts.single()
  }

  private fun labels(): List<String> = TAB_LABELS.map { string(it) }

  private fun string(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)

  private companion object {
    const val BOUNDS_TOLERANCE = 1f
    val TAB_LABELS =
      listOf(
        R.string.tab_today,
        R.string.tab_history,
        R.string.tab_exercises,
        R.string.tab_settings,
      )
  }
}
