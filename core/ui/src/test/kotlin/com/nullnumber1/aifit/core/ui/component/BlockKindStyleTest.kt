package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Block kinds own their glyph: the base icon set's heart and refresh are wrong (DESIGN.md). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockKindStyleTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `warm-up uses a flame and mobility a stretch`() {
    var warmup: ImageVector? = null
    var mobility: ImageVector? = null
    var strength: ImageVector? = null
    var metcon: ImageVector? = null
    compose.setContent {
      AppTheme {
        warmup = BlockKind.Warmup.style().icon
        mobility = BlockKind.Mobility.style().icon
        strength = BlockKind.Strength.style().icon
        metcon = BlockKind.Metcon.style().icon
      }
    }

    assertEquals(AppIcons.LocalFireDepartment, warmup)
    assertEquals(AppIcons.SelfImprovement, mobility)
    assertNotEquals(Icons.Default.Favorite, warmup)
    assertNotEquals(Icons.Default.Refresh, mobility)
    assertEquals(AppIcons.Dumbbell, strength)
    assertEquals(AppIcons.Bolt, metcon)
  }
}
