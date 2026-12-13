package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandSegment
import com.nullnumber1.aifit.core.ui.testing.assertSegmentedRowCorners
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Outer corners of a row group stay rounded in both locales at both font scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SegmentedRowCornersTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `english normal font`() = renderAndCheck()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `english large font`() = renderAndCheck()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian normal font`() = renderAndCheck()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `russian large font`() = renderAndCheck()

  @Test
  fun `square full width bands are rejected`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface(color = MaterialTheme.colorScheme.surface) {
          Column(Modifier.padding(AppTheme.spacing.l)) {
            repeat(3) { index ->
              Box(
                Modifier.fillMaxWidth()
                  .heightIn(min = AppTheme.sizes.touchTarget)
                  .background(MaterialTheme.colorScheme.surfaceContainer)
                  .islandSegment(index, 3),
              )
            }
          }
        }
      }
    }
    compose.waitForIdle()

    assertFailsWith<IllegalStateException> { compose.assertSegmentedRowCorners() }
  }

  private fun renderAndCheck() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) { Surface { SegmentedRows() } }
    }
    compose.waitForIdle()
    compose.assertSegmentedRowCorners()
  }
}

@Composable
private fun SegmentedRows() {
  Column(Modifier.padding(AppTheme.spacing.l)) {
    IslandGroup(title = "Session") {
      repeat(4) { index ->
        row("row:$index") { IslandRow(headline = "Synthetic row ${index + 1}") }
      }
    }
  }
}
