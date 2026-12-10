package com.nullnumber1.aifit.core.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.TimerRing
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Showcase of every seed palette in both modes: controls, chips, an island, the ring and roles. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PaletteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private var palette by mutableStateOf(AppPalette.Classic)
  private var mode by mutableStateOf(ThemeMode.Light)

  @Test
  fun `every palette in light and dark`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode, palette = palette)) { Surface { PaletteShowcase() } }
    }
    AppPalette.entries.forEach { option ->
      listOf(ThemeMode.Light, ThemeMode.Dark).forEach { optionMode ->
        palette = option
        mode = optionMode
        compose.waitForIdle()
        compose
          .onRoot()
          .captureRoboImage(
            "src/test/screenshots/palette_${option.name.lowercase()}_${optionMode.name.lowercase()}.png",
          )
      }
    }
  }
}

@Composable
private fun PaletteShowcase() {
  val scheme = MaterialTheme.colorScheme
  Column(
    modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text("Color palette", style = MaterialTheme.typography.titleLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
      Button(onClick = {}) { Text("Continue") }
      FilledTonalButton(onClick = {}) { Text("Save") }
      OutlinedButton(onClick = {}) { Text("Cancel") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
      AssistChip(onClick = {}, label = { Text("Warm-up") })
      FilterChip(selected = true, onClick = {}, label = { Text("Metcon") })
    }
    IslandGroup(title = "Appearance") {
      row("theme") { IslandRow(headline = "Theme", supporting = "System") }
    }
    TimerRing(progress = 0.62f, remaining = 45.seconds, phaseLabel = "Work", round = 3 to 5)
    Row(modifier = Modifier.fillMaxWidth().height(AppTheme.spacing.xxl)) {
      listOf(
          scheme.primary,
          scheme.onPrimary,
          scheme.secondary,
          scheme.tertiary,
          scheme.primaryContainer,
          scheme.secondaryContainer,
          scheme.tertiaryContainer,
          scheme.surface,
        )
        .forEach { color ->
          Box(modifier = Modifier.weight(1f).background(color).height(AppTheme.spacing.xxl))
        }
    }
  }
}
