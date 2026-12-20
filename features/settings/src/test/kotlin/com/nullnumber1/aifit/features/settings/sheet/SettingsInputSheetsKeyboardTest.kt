package com.nullnumber1.aifit.features.settings.sheet

import android.view.View
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.max
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Input sheets open fully expanded and keep their field and action above the keyboard. The
 * partially expanded detent is disabled, so the keyboard cannot cover the input.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi")
class SettingsInputSheetsKeyboardTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `api key sheet opens expanded`() {
    val sheet = openSheet(sheetStateFactory = { rememberApiKeySheetState() }) { ApiKeyContent() }

    assertEquals(SheetValue.Expanded, sheet.state.currentValue)
    assertFalse(sheet.state.hasPartiallyExpandedState)
  }

  @Test
  fun `text value sheet opens expanded`() {
    val sheet =
      openSheet(sheetStateFactory = { rememberTextValueSheetState() }) { TextValueContent() }

    assertEquals(SheetValue.Expanded, sheet.state.currentValue)
    assertFalse(sheet.state.hasPartiallyExpandedState)
  }

  @Test
  fun `api key sheet keeps field and save above the keyboard at font scale 1`() =
    assertAboveKeyboard(sheetStateFactory = { rememberApiKeySheetState() }) { ApiKeyContent() }

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `api key sheet keeps field and save above the keyboard at font scale 2`() =
    assertAboveKeyboard(sheetStateFactory = { rememberApiKeySheetState() }) { ApiKeyContent() }

  @Test
  fun `text value sheet keeps field and save above the keyboard at font scale 1`() =
    assertAboveKeyboard(sheetStateFactory = { rememberTextValueSheetState() }) {
      TextValueContent()
    }

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `text value sheet keeps field and save above the keyboard at font scale 2`() =
    assertAboveKeyboard(sheetStateFactory = { rememberTextValueSheetState() }) {
      TextValueContent()
    }

  @Test
  @Config(qualifiers = "ru-w360dp-h480dp-xxhdpi", fontScale = 2f)
  fun `api key sheet entry opens expanded, not partially expanded`() =
    assertPublicSheetFullyExpanded {
      ApiKeySheet("synthetic-key", false, {}, {}, {}, null, {})
    }

  @Test
  @Config(qualifiers = "ru-w360dp-h480dp-xxhdpi", fontScale = 2f)
  fun `text value sheet entry opens expanded, not partially expanded`() =
    assertPublicSheetFullyExpanded {
      TextValueSheet("Model", "gpt-4o-mini", {}, {}, {})
    }

  private fun assertAboveKeyboard(
    sheetStateFactory: @Composable () -> SheetState,
    content: @Composable () -> Unit,
  ) {
    val sheet = openSheet(sheetStateFactory, content)
    assertEquals(SheetValue.Expanded, sheet.state.currentValue)

    val keyboardTop = sheet.hostView.height.toFloat() - imePx()
    val action = compose.onNodeWithTag(SettingsSheetTags.SAVE).fetchSemanticsNode().boundsInRoot
    assertTrue(
      "the test needs the action under the future keyboard: $action",
      action.bottom > keyboardTop,
    )

    dispatchIme(sheet.hostView)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()

    assertFalse(
      "the sheet keeps a partially expanded detent",
      sheet.state.hasPartiallyExpandedState,
    )
    val field = compose.onNode(hasSetTextAction()).assertIsDisplayed().fetchSemanticsNode()
    val save =
      compose.onNodeWithTag(SettingsSheetTags.SAVE).assertIsDisplayed().fetchSemanticsNode()
    assertTrue(
      "the field is covered by the keyboard: ${field.boundsInRoot}",
      field.boundsInRoot.bottom <= keyboardTop,
    )
    assertTrue(
      "save is covered by the keyboard: ${save.boundsInRoot}",
      save.boundsInRoot.bottom <= keyboardTop,
    )
  }

  /**
   * Opens the public sheet in a window shorter than twice the sheet, so the expanded and partially
   * expanded anchors differ, and asserts the rendered result: the sheet sits on the expanded anchor
   * and Save clears the navigation bar. The public composable is rendered because its own call to
   * the state factory is exactly what a content-only test cannot see.
   */
  private fun assertPublicSheetFullyExpanded(sheet: @Composable () -> Unit) {
    compose.mainClock.autoAdvance = false
    compose.renderSheetWithNavigationBar(NAV_BAR_DP) { sheet() }
    compose.mainClock.advanceTimeBy(OPEN_ANIMATION_MS)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()

    assertAtExpandedAnchor()

    val save =
      compose
        .onNodeWithTag(SettingsSheetTags.SAVE)
        .performScrollTo()
        .assertIsDisplayed()
        .fetchSemanticsNode()
    val limit = save.windowBottom() - with(compose.density) { NAV_BAR_DP.dp.roundToPx() }
    assertTrue(
      "save does not clear the navigation bar: ${save.boundsInRoot}, limit $limit",
      save.boundsInRoot.bottom <= limit,
    )
  }

  /**
   * A fully expanded sheet has its bottom on the window bottom and its top on the expanded anchor;
   * a partially expanded one stops at another anchor.
   */
  private fun assertAtExpandedAnchor() {
    val save = compose.onNodeWithTag(SettingsSheetTags.SAVE).fetchSemanticsNode()
    val sheet = sheetSurfaceOf(save)
    val bounds = sheet.boundsInRoot
    val bottom = sheet.windowBottom()
    val expandedTop = max(0f, bottom.toFloat() - bounds.height)
    assertEquals(
      "the sheet is not on the expanded anchor: $bounds in a ${bottom}px window",
      expandedTop,
      bounds.top,
      with(compose.density) { 1.dp.toPx() },
    )
  }

  /** The modal surface is the nearest ancestor of [node] that carries a pane title. */
  private fun sheetSurfaceOf(node: SemanticsNode): SemanticsNode {
    var current = node.parent
    while (current != null) {
      if (current.config.contains(SemanticsProperties.PaneTitle)) return current
      current = current.parent
    }
    error("no sheet surface around ${node.boundsInRoot}")
  }

  /** Bottom of the window that hosts this node, in that window's root coordinates. */
  private fun SemanticsNode.windowBottom(): Int =
    requireNotNull(root) { "no window root for ${boundsInRoot}" }
      .semanticsOwner
      .rootSemanticsNode
      .boundsInRoot
      .bottom
      .roundToInt()

  /**
   * Opens the real modal sheet and drives the show animation to its end. `SheetState.show()`
   * targets `PartiallyExpanded` whenever it is enabled, whatever the content height, so the default
   * enabled values would stop there.
   */
  private fun openSheet(
    sheetStateFactory: @Composable () -> SheetState,
    content: @Composable () -> Unit,
  ): OpenedSheet {
    lateinit var sheetState: SheetState
    lateinit var hostView: View
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        sheetState = sheetStateFactory()
        AppModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          hostView = LocalView.current
          content()
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(OPEN_ANIMATION_MS)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
    return OpenedSheet(sheetState, hostView)
  }

  /** Robolectric has no IME of its own, so the keyboard is a synthetic window inset. */
  private fun dispatchIme(view: View) {
    compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(view.rootView, imeInsets()) }
    compose.waitForIdle()
  }

  private fun imeInsets(): WindowInsetsCompat =
    WindowInsetsCompat.Builder()
      .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imePx()))
      .setVisible(WindowInsetsCompat.Type.ime(), true)
      .build()

  private fun imePx(): Int = with(compose.density) { IME_HEIGHT.roundToPx() }

  private data class OpenedSheet(val state: SheetState, val hostView: View)

  private companion object {
    const val OPEN_ANIMATION_MS = 2_000L

    /** A gesture navigation bar; the public-sheet cases assert Save ends above it. */
    const val NAV_BAR_DP = 24

    /** Comfortably above the 300 dp floor; the sheet content stays shorter than the screen. */
    val IME_HEIGHT = 320.dp
  }
}

@Composable
private fun ApiKeyContent() {
  ApiKeySheetContent("synthetic-key", false, {}, {}, {}, null)
}

@Composable
private fun TextValueContent() {
  TextValueSheetContent("Model", "gpt-4o-mini", {}, {})
}
