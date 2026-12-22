package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The last exercise of the block sheet stays above the navigation bar (#627). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class BlockSheetBottomInsetTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `sheet clears the gesture navigation bar`() = checkSheet(GESTURE_NAV_DP)

  @Test fun `sheet clears the button navigation bar`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheet clears the button navigation bar at double font size`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheet clears the button navigation bar`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheet clears the button navigation bar at double font size`() =
    checkSheet(BUTTON_NAV_DP)

  private fun checkSheet(navBarDp: Int) {
    val rows = Array(ROWS) { sheetExercise("Exercise ${it + 1}") }
    compose.renderSheetWithNavigationBar(navBarDp) {
      BlockSheetHost(target = sheetTarget(*rows), onDismiss = {})
    }
    compose.assertLastElementClearsNavigationBar(
      compose.onNode(hasText("Exercise $ROWS") and hasClickAction()),
      navBarDp,
      "BlockSheetHost",
    )
  }
}

private const val EN_QUALIFIERS = "en-w411dp-h480dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h480dp-xxhdpi"
private const val GESTURE_NAV_DP = 24
private const val BUTTON_NAV_DP = 48

// Taller than the short window, so the check always reaches the end of a real scroll.
private const val ROWS = 10
