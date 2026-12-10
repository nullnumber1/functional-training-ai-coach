package com.nullnumber1.aifit

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The shared label size is measured against the slot, not guessed from the font scale alone. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CommonTabLabelSizeTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `narrow slot shrinks the size but never below the minimum`() {
    val narrow = measureSlot(NARROW_SLOT_PX)
    assertTrue("narrow slot must shrink below max, got $narrow", narrow < MAX_SIZE)
    assertTrue("size must not fall below min, got $narrow", narrow >= MIN_SIZE)
  }

  @Test
  fun `wide slot keeps the maximum size`() {
    assertEquals(MAX_SIZE, measureSlot(WIDE_SLOT_PX))
  }

  private fun measureSlot(slotWidthPx: Int): TextUnit {
    var result: TextUnit? = null
    compose.setContent {
      AppTheme {
        result =
          commonTabLabelSize(
            labels = LABELS,
            style = MaterialTheme.typography.labelMedium,
            slotWidthPx = slotWidthPx,
            measurer = rememberTextMeasurer(),
            density = LocalDensity.current,
            minSize = MIN_SIZE,
            maxSize = MAX_SIZE,
          )
      }
    }
    compose.waitForIdle()
    return checkNotNull(result)
  }

  private companion object {
    const val NARROW_SLOT_PX = 40
    const val WIDE_SLOT_PX = 1_000
    val MIN_SIZE = 6.sp
    val MAX_SIZE = 12.sp
    val LABELS = listOf("Today", "History", "Exercises", "Settings")
  }
}
