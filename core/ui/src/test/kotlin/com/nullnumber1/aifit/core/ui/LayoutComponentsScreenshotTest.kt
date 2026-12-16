package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.BlockKindIcon
import com.nullnumber1.aifit.core.ui.component.CountBadge
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.HeroCard
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.StatTile
import com.nullnumber1.aifit.core.ui.component.StatTileRow
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.workoutStatParts
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** All layout-standard components on one tonal background (#195). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LayoutComponentsScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeSettings(mode = ThemeMode.Light), "layout_components_light")

  @Test fun dark() = capture(ThemeSettings(mode = ThemeMode.Dark), "layout_components_dark")

  @Test
  fun pureBlack() =
    capture(ThemeSettings(mode = ThemeMode.Dark, pureBlack = true), "layout_components_black")

  @Test
  fun dynamicLight() =
    capture(
      ThemeSettings(mode = ThemeMode.Light, dynamicColor = true),
      "layout_components_dynamic_light",
    )

  @Test
  fun dynamicDark() =
    capture(
      ThemeSettings(mode = ThemeMode.Dark, dynamicColor = true),
      "layout_components_dynamic_dark",
    )

  @Test fun countBadgeLight() = countBadgeCapture(ThemeMode.Light, "count_badge_light")

  @Test fun countBadgeDark() = countBadgeCapture(ThemeMode.Dark, "count_badge_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun statTileRowDoubleFontScale() {
    compose.setContent {
      AppTheme {
        Surface { StatTileRow(workoutStatParts(minutes = 45, blocks = 3, exercises = 9)) }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/stat_tile_row_font_scale_2.png")
  }

  @Test fun sectionHeader() = sectionHeaderCapture("section_header_en")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun sectionHeaderDoubleFontScale() = sectionHeaderCapture("section_header_en_font_2")

  private fun countBadgeCapture(mode: ThemeMode, name: String) {
    compose.setContent { AppTheme(ThemeSettings(mode = mode)) { Surface { CountBadge(3) } } }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun sectionHeaderCapture(name: String) {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxWidth()) {
          SectionHeader("Exercises with extra equipment", count = 12)
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun capture(settings: ThemeSettings, name: String) {
    compose.setContent {
      AppTheme(settings) {
        TonalBackground {
          Column(
            modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
          ) {
            HeroCard {
              Text("Workout of the day", style = MaterialTheme.typography.labelLarge)
              Text("Air Runner Intervals", style = MaterialTheme.typography.headlineSmallEmphasized)
              StatTileRow(workoutStatParts(minutes = 45, blocks = 3, exercises = 9))
            }
            SectionHeader("Blocks", count = 4)
            Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
              BlockKind.entries.forEach { BlockKindIcon(it) }
            }
            DoseChipRow(
              listOf(
                DosePart("3", "sets"),
                DosePart("8", "reps"),
                DosePart("60", "kg"),
                DosePart("7", "RPE", unitFirst = true),
                DosePart("90", "s rest"),
              ),
            )
            Row(
              horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              ShapedIcon(Icons.Default.Person, shape = MaterialShapes.Cookie9Sided)
              StatTile(DosePart("1", "min", followers = listOf(DoseSegment("30", "s rest"))))
              DoseChip(DosePart("12", "min cap"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
              StatusBadge("Completed", BadgeTone.Neutral, icon = Icons.Default.Check)
              StatusBadge("Cancelled", BadgeTone.Error)
              StatusBadge("Suggested", BadgeTone.Tertiary)
            }
          }
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
