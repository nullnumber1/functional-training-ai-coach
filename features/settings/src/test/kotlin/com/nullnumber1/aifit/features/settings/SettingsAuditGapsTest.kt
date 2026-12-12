package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.sheet.ApiKeySheetContent
import com.nullnumber1.aifit.features.settings.sheet.SettingsSheetTags
import com.nullnumber1.aifit.features.settings.sheet.SourcesSheetContent
import com.nullnumber1.aifit.features.settings.sheet.TextValueSheetContent
import com.nullnumber1.aifit.features.settings.vm.SourcesUiState
import kotlin.math.max
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Node-bounds checks for the Settings UI audit of 11 December. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsAuditGapsTest {

  @get:Rule val compose = createComposeRule()

  private var screen by mutableStateOf<@Composable () -> Unit>({})

  // Item 1: the API key buttons keep a gap and never clip a wrapped label.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 1 English normal font buttons`() = checkApiKeyButtons()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 English double font buttons`() = checkApiKeyButtons()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 1 Russian normal font buttons`() = checkApiKeyButtons()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 Russian double font buttons`() = checkApiKeyButtons()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 narrow screen buttons`() = checkApiKeyButtons()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 narrow screen stacks the buttons`() = checkApiKeyStacking()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 wrapped label grows its button`() = checkApiKeyWrappedLabel()

  // Item 2: the shared save button grows for a wrapped label.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 2 English normal font save button`() = checkSaveButton()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 English double font save button`() = checkSaveButton()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 2 Russian normal font save button`() = checkSaveButton()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 Russian double font save button`() = checkSaveButton()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 narrow screen save button`() = checkSaveButton()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 narrow screen grows its button`() = checkSaveButtonGrows()

  // Item 3: the dialogs and the choice row keep their gaps in both locales.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 3 English normal font surfaces`() = checkItem3Surfaces()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 English double font surfaces`() = checkItem3Surfaces()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 3 Russian normal font surfaces`() = checkItem3Surfaces()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font surfaces`() = checkItem3Surfaces()

  private fun checkApiKeyButtons() {
    compose.setContent {
      AppTheme { Surface { ApiKeySheetContent("synthetic-key", false, {}, {}, {}, {}) } }
    }
    compose.waitForIdle()
    val clear = compose.onNodeWithTag(SettingsSheetTags.CLEAR).bounds()
    val save = compose.onNodeWithTag(SettingsSheetTags.SAVE).bounds()
    assertGap(clear, save, "API key buttons")
    assertLabelInside(SettingsSheetTags.SAVE, label(R.string.settings_sheet_save), "save")
    assertLabelInside(SettingsSheetTags.CLEAR, label(R.string.settings_sheet_clear), "clear")
  }

  private fun checkApiKeyStacking() {
    compose.setContent {
      AppTheme { Surface { ApiKeySheetContent("synthetic-key", false, {}, {}, {}, {}) } }
    }
    compose.waitForIdle()
    val clear = compose.onNodeWithTag(SettingsSheetTags.CLEAR).bounds()
    val save = compose.onNodeWithTag(SettingsSheetTags.SAVE).bounds()
    assertTrue(
      "the wrapped labels need separate rows: $clear, $save",
      save.top >= clear.bottom || clear.top >= save.bottom,
    )
  }

  private fun checkApiKeyWrappedLabel() {
    // A very narrow body forces three lines at double font scale: a fixed height would clip.
    compose.setContent {
      AppTheme {
        Surface(Modifier.width(AppTheme.spacing.xxl * 4)) {
          ApiKeySheetContent("synthetic-key", false, {}, {}, {}, {})
        }
      }
    }
    compose.waitForIdle()
    assertLabelInside(SettingsSheetTags.SAVE, label(R.string.settings_sheet_save), "save")
  }

  private fun checkSaveButton() {
    // A narrow body forces the localized save label to wrap at double font scale.
    compose.setContent {
      AppTheme {
        Column {
          Surface(Modifier.width(AppTheme.spacing.xxl * 4)) {
            TextValueSheetContent("Model", "synthetic-model", {}, {})
          }
        }
      }
    }
    compose.waitForIdle()
    assertLabelInside(SettingsSheetTags.SAVE, label(R.string.settings_sheet_save), "save")
  }

  private fun checkSaveButtonGrows() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.width(AppTheme.spacing.xxl * 4)) {
          TextValueSheetContent("Model", "synthetic-model", {}, {})
        }
      }
    }
    compose.waitForIdle()
    val button = compose.onNodeWithTag(SettingsSheetTags.SAVE).bounds()
    assertTrue(
      "the wrapped save label needs a taller button: $button",
      button.height > px(AppTheme.sizes.primaryAction) + px(1.dp),
    )
  }

  private fun checkItem3Surfaces() {
    compose.setContent { AppTheme { Surface { screen() } } }
    checkImportDialog()
    checkSpeechDeleteDialog()
    checkSourcesGaps()
    checkLanguageRow()
  }

  private fun show(content: @Composable () -> Unit) {
    screen = content
    compose.waitForIdle()
  }

  private fun checkImportDialog() {
    show { ImportReplaceDialog(AUDIT_URI, {}, {}) }
    val confirm = compose.onNodeWithTag(ImportReplaceTags.CONFIRM).bounds()
    val dismiss = compose.onNodeWithTag(ImportReplaceTags.DISMISS).bounds()
    assertGap(confirm, dismiss, "import replace dialog buttons")
  }

  private fun checkSpeechDeleteDialog() {
    show {
      SpeechSection(
        SpeechModelUi.Ready(SpeechModel.GigaAmV4.totalBytes),
        {},
        {},
        {},
        {},
        {},
        confirmDelete = true,
      )
    }
    val confirm = compose.onNodeWithTag(SettingsTags.SPEECH_DELETE_CONFIRM).bounds()
    val dismiss =
      compose
        .onNodeWithText(label(R.string.settings_speech_cancel), useUnmergedTree = true)
        .bounds()
    assertGap(confirm, dismiss, "speech delete dialog buttons")
  }

  private fun checkSourcesGaps() {
    val source = auditSource()
    show { SourcesSheetContent(SourcesUiState.Ready(listOf(source)), {}, {}) }
    val license = compose.onNodeWithText(source.license, useUnmergedTree = true).bounds()
    val url = compose.onNodeWithText(source.url, useUnmergedTree = true).bounds()
    assertGap(license, url, "source license and address")
  }

  private fun checkLanguageRow() {
    show { LanguageRow(AppLocaleUi.Russian, {}) }
    val labels = AppLocaleUi.entries.map { compose.onNodeWithText(label(it.labelRes())).bounds() }
    labels.zipWithNext().forEach { (first, second) -> assertGap(first, second, "language choices") }
  }

  private fun assertLabelInside(tag: String, text: String, name: String) {
    val button = compose.onNodeWithTag(tag).bounds()
    val labelBounds = compose.onNodeWithText(text, useUnmergedTree = true).bounds()
    val tolerance = px(1.dp)
    assertTrue(
      "$name label is clipped by its button: $labelBounds in $button",
      labelBounds.top >= button.top - tolerance && labelBounds.bottom <= button.bottom + tolerance,
    )
  }

  private fun assertGap(first: Rect, second: Rect, name: String) {
    assertTrue("$name overlap: $first, $second", !first.overlaps(second))
    val horizontal =
      if (first.right <= second.left) second.left - first.right
      else if (second.right <= first.left) first.left - second.right else 0f
    val vertical =
      if (first.bottom <= second.top) second.top - first.bottom
      else if (second.bottom <= first.top) first.top - second.bottom else 0f
    assertTrue(
      "$name gap ${max(horizontal, vertical)} is below ${AppTheme.spacing.xs}",
      max(horizontal, vertical) >= px(AppTheme.spacing.xs) - 1f,
    )
  }

  private fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private fun auditSource() =
    Source(
      title = "Правила функционального мультифитнеса и базовые нормативы 2019 года",
      url = "https://example.invalid/ru/fm-2019-rules-and-standards",
      license = "Официальный документ, версия 2019 года",
    )

  private companion object {
    const val AUDIT_URI = "content://synthetic/backup"
  }
}
