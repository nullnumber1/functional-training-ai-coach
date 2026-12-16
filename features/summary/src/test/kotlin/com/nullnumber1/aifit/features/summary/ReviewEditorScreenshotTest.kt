package com.nullnumber1.aifit.features.summary

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Goldens and behavior of the sheet opened from a review row. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewEditorScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    val row = notRecordedRow()
    compose.setContent { AppTheme { Surface { ReviewEditorBody(row, {}) } } }
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic exercise name passed by this test, not app copy.
        text == (row.title as ReviewTitle.Text).value
      },
    )
  }

  @Test fun editorLightFont1() = capture("summary_debrief_editor")

  @Test @Config(fontScale = 2f) fun editorLightFont2() = capture("summary_debrief_editor_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun editorRussianFont1() = capture("summary_debrief_editor_ru", ru = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun editorRussianFont2() = capture("summary_debrief_editor_ru_font_2", ru = true)

  @Test fun editorDarkFont1() = capture("summary_debrief_editor_dark", mode = ThemeMode.Dark)

  @Test
  @Config(fontScale = 2f)
  fun editorDarkFont2() = capture("summary_debrief_editor_dark_font_2", mode = ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun editorRussianDarkFont1() =
    capture("summary_debrief_editor_ru_dark", ru = true, mode = ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun editorRussianDarkFont2() =
    capture("summary_debrief_editor_ru_dark_font_2", ru = true, mode = ThemeMode.Dark)

  @Test
  fun `save stays disabled until a value is entered`() {
    compose.setContent { AppTheme { Surface { ReviewEditorBody(notRecordedRow(), {}) } } }

    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    compose.onNodeWithTag(ReviewEditors.REPS).performTextReplacement("6")

    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsEnabled()
  }

  @Test
  fun `invalid input keeps save disabled`() {
    compose.setContent { AppTheme { Surface { ReviewEditorBody(notRecordedRow(), {}) } } }

    compose.onNodeWithTag(ReviewEditors.KG).performTextReplacement("heavy")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    compose.onNodeWithTag(ReviewEditors.KG).performTextReplacement("62.5")

    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsEnabled()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h500dp-xxhdpi")
  fun `fields and save stay above the keyboard`() {
    val ime = mutableStateOf(0)
    compose.setContent {
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, ime.value))
          .build()
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        // A real sheet window is height-bounded; the content must scroll inside it.
        AppTheme { Surface(Modifier.fillMaxHeight()) { ReviewEditorBody(notRecordedRow(), {}) } }
      }
    }
    val keyboardPx = with(compose.density) { 240.dp.toPx() }.toInt()
    val screenHeight = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.height
    val keyboardTop = screenHeight.toFloat() - keyboardPx
    val reps = compose.onNodeWithTag(ReviewEditors.REPS).performScrollTo()
    reps.performTextReplacement("6")
    compose.runOnIdle { ime.value = keyboardPx }
    compose.waitForIdle()

    val save =
      compose.onNodeWithTag(ReviewEditors.SAVE).performScrollTo().fetchSemanticsNode().boundsInRoot
    val field = reps.fetchSemanticsNode().boundsInRoot
    assertTrue("field was clipped: $field", field.top >= 0f && field.bottom <= keyboardTop)
    assertTrue("save was clipped: $save", save.top >= 0f && save.bottom <= keyboardTop)
    assertTrue("field and save overlap", field.bottom <= save.top)
  }

  @Test
  fun `a clock is entered as minutes and seconds and saved as seconds`() {
    var saved: ReviewValues? = null
    compose.setContent {
      AppTheme { Surface { ReviewEditorBody(holdRow(), { saved = it }) } }
    }

    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("2:05")
    compose.onNodeWithTag(ReviewEditors.SAVE).performClick()

    assertEquals(125, saved?.timeSec)
  }

  @Test
  fun `an invalid clock keeps save disabled`() {
    compose.setContent { AppTheme { Surface { ReviewEditorBody(holdRow(), {}) } } }

    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("1:60")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("2:05")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsEnabled()
  }

  @Test
  fun `fractional and negative reps keep save disabled`() {
    compose.setContent { AppTheme { Surface { ReviewEditorBody(notRecordedRow(), {}) } } }

    compose.onNodeWithTag(ReviewEditors.REPS).performTextReplacement("6.5")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    compose.onNodeWithTag(ReviewEditors.REPS).performTextReplacement("-1")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    compose.onNodeWithTag(ReviewEditors.REPS).performTextReplacement("6")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsEnabled()
  }

  @Test
  fun `toggling the cap clears stale work counts from the saved result`() {
    var saved: ReviewValues? = null
    compose.setContent {
      AppTheme { Surface { ReviewEditorBody(forTimeCappedRow(), { saved = it }) } }
    }

    compose.onNodeWithTag(ReviewEditors.EXTRA_REPS).assertExists()
    compose.onNodeWithTag(ReviewEditors.CAPPED).performClick()
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("2:05")
    compose.onNodeWithTag(ReviewEditors.SAVE).performClick()

    assertEquals(ReviewValues(timeSec = 125, cappedOut = false), saved)
  }

  @Test
  fun `a format without a cap toggle saves no stray clock or cap flag`() {
    var saved: ReviewValues? = null
    compose.setContent {
      AppTheme { Surface { ReviewEditorBody(amrapRowWithStrayValues(), { saved = it }) } }
    }

    compose.onNodeWithTag(ReviewEditors.ROUNDS).performTextReplacement("5")
    compose.onNodeWithTag(ReviewEditors.EXTRA_REPS).performTextReplacement("7")
    compose.onNodeWithTag(ReviewEditors.SAVE).performClick()

    assertEquals(ReviewValues(rounds = 5, extraReps = 7, cappedOut = false), saved)
  }

  @Test
  fun `the review row announces its edit action`() {
    assertEquals(
      ApplicationProvider.getApplicationContext<Context>()
        .getString(R.string.summary_debrief_edit_row),
      reviewRowClickLabel(),
    )
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the review row announces its edit action in Russian`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val configuration = Configuration(context.resources.configuration)
    configuration.setLocale(Locale.forLanguageTag("ru"))
    val russian = context.createConfigurationContext(configuration)

    assertEquals(
      russian.getString(R.string.summary_debrief_edit_row),
      reviewRowClickLabel(),
    )
  }

  private fun reviewRowClickLabel(): String? {
    compose.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase = DebriefUiState.Review(listOf(notRecordedRow())),
            callbacks = DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}),
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    val actions =
      compose
        .onNodeWithTag("summary-review-row-s:0:0:0")
        .fetchSemanticsNode()
        .config[SemanticsActions.OnClick]
    return checkNotNull(actions).label
  }

  private fun forTimeCappedRow() =
    ReviewRow(
      key = "b:0",
      title = ReviewTitle.Text("For time"),
      plan = ReviewValues(timeSec = 600),
      actual = ReviewValues(rounds = 3, extraReps = 5, cappedOut = true),
      editor = ReviewEditorKind.Metcon,
      format = BlockFormat.ForTime,
    )

  private fun amrapRowWithStrayValues() =
    ReviewRow(
      key = "b:0",
      title = ReviewTitle.Text("AMRAP"),
      plan = ReviewValues(rounds = 4, timeSec = 300),
      actual = ReviewValues(rounds = 3, extraReps = 5, timeSec = 900, cappedOut = true),
      editor = ReviewEditorKind.Metcon,
      format = BlockFormat.Amrap,
    )

  private fun holdRow() =
    ReviewRow(
      key = "s:0:1:0",
      title = ReviewTitle.Text("Plank"),
      plan = ReviewValues(timeSec = 90),
      actual = ReviewValues(timeSec = 90),
    )

  private fun notRecordedRow() =
    ReviewRow(
      key = "s:0:0:0",
      title = ReviewTitle.Text("Back squat"),
      plan = ReviewValues(),
      actual = null,
    )

  private fun capture(name: String, ru: Boolean = false, mode: ThemeMode = ThemeMode.Light) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          ReviewEditorSheet(
            row =
              ReviewRow(
                key = "s:0:0:0",
                title = ReviewTitle.Text(if (ru) "Присед со штангой" else "Back squat"),
                plan = ReviewValues(),
                actual = ReviewValues(kg = 62.5, reps = 6),
              ),
            onSave = {},
            onDismiss = {},
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
