package com.nullnumber1.aifit.features.workout.technique

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheet
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetContent
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.run.ui.CurrentExercise
import com.nullnumber1.aifit.features.workout.run.ui.sampleBlock
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueSheetTest {

  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings())

  @Test
  fun `steps are one full-text node each with their own numbers`() {
    val steps = listOf("Brace your core.", "Descend below your knees.", "Drive through your heels.")
    setSheet(ThemeMode.Light, images = listOf("missing.png"), steps = steps)

    steps.forEachIndexed { index, step ->
      compose.onAllNodesWithText(step, substring = false).assertCountEquals(1)
      compose.onAllNodesWithText((index + 1).toString()).assertCountEquals(1)
    }
    compose.onAllNodesWithContentDescription("Image 1").assertCountEquals(1)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `the last step is reachable by scrolling at double font size`() {
    val steps =
      listOf(
        "Brace your core before you unrack the bar.",
        "Descend slowly until your hips break parallel.",
        "Pause with the bar tight against your back.",
        "Drive through your heels and extend your hips.",
      )
    setSheet(ThemeMode.Light, images = listOf("missing.png"), steps = steps)

    compose
      .onNodeWithTag(TECHNIQUE_SCROLL_TAG)
      .performScrollToNode(hasText(steps.last(), substring = false))
    compose.onNodeWithText(steps.last(), substring = false).assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h480dp-xxhdpi")
  fun `edit clears the navigation bar at the end of a short scroll`() =
    checkEditClearsNavigationBar(GESTURE_NAV_DP)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `edit clears the navigation bar at the end of a short scroll at double font size`() =
    checkEditClearsNavigationBar(THREE_BUTTON_NAV_DP)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h480dp-xxhdpi")
  fun `Russian edit clears the navigation bar at the end of a short scroll`() =
    checkEditClearsNavigationBar(THREE_BUTTON_NAV_DP)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `Russian edit clears the navigation bar at the end of a short scroll at double font size`() =
    checkEditClearsNavigationBar(GESTURE_NAV_DP)

  @Test
  fun `Russian entry shows local name English caption local steps and attribution`() {
    compose.setContent {
      AppTheme {
        Surface {
          TechniqueSheetContent(
            "Трастеры",
            emptyList(),
            listOf("Взять штангу на грудь."),
            nameEnglish = "Thruster",
            source =
              Source(
                title = "Правила функционального многоборья",
                url = "https://example.invalid/fm",
                license = "official-document",
                mode = TextMode.OFFICIAL,
              ),
          )
        }
      }
    }

    compose.onNodeWithText("Трастеры").assertIsDisplayed()
    compose.onNodeWithText("Thruster").assertIsDisplayed()
    compose.onNodeWithText("Взять штангу на грудь.").assertIsDisplayed()
    compose.onNodeWithText("Source").assertIsDisplayed()
    compose.onNodeWithText("Правила функционального многоборья").assertIsDisplayed()
    compose.onAllNodesWithText("License").assertCountEquals(0)
  }

  @Test
  fun `cc-by-sa entry shows its license next to the source`() {
    compose.setContent {
      AppTheme {
        Surface {
          TechniqueSheetContent(
            "Ёжик",
            emptyList(),
            listOf("Шаг."),
            source =
              Source(
                title = "Открытая энциклопедия",
                url = "https://example.invalid/wiki",
                license = "CC BY-SA 4.0",
                mode = TextMode.CC_BY_SA,
              ),
          )
        }
      }
    }

    compose.onNodeWithText("License").assertIsDisplayed()
    compose.onNodeWithText("CC BY-SA 4.0").assertIsDisplayed()
  }

  @Test
  fun `none entry shows English steps and no source line`() {
    compose.setContent {
      AppTheme {
        Surface { TechniqueSheetContent("Приседания", emptyList(), listOf("Squat down.")) }
      }
    }

    compose.onNodeWithText("Squat down.").assertIsDisplayed()
    compose.onAllNodesWithText("Source").assertCountEquals(0)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Russian sheet keeps the edit gap with long steps`() {
    setRussianSheet()
    compose.onNodeWithText("Изменить").performScrollTo()
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/technique_ru_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `Russian sheet keeps the edit gap with long steps at double font size`() {
    setRussianSheet()
    compose.onNodeWithText("Изменить").performScrollTo()
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/technique_ru_large_font_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `local name and English caption wrap instead of clipping at double font size`() {
    val name = "Растяжка сгибателей бедра стоя на одном колене"
    val caption = "Kneeling hip flexor stretch with a very long English description"
    setSheet(ThemeMode.Light, emptyList(), listOf("Шаг."), name = name, nameEnglish = caption)

    compose.onNodeWithText(name).assertIsDisplayed()
    compose
      .onNodeWithTag(TECHNIQUE_SCROLL_TAG)
      .performScrollToNode(hasText(caption, substring = false))
    compose.onNodeWithText(caption, substring = false).assertIsDisplayed()
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/technique_localized_large_font_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test
  fun `modal sheet shows the exercise name`() {
    compose.setContent {
      AppTheme {
        TechniqueSheet(
          "Back squat",
          emptyList(),
          listOf("Brace your core."),
          onDismiss = {},
        )
      }
    }
    compose.onNodeWithText("Back squat").assertIsDisplayed()
  }

  @Test
  fun `dose and note are shown and edit closes the sheet`() {
    var edits = 0
    var dismissals = 0
    compose.setContent {
      AppTheme {
        TechniqueSheet(
          "Air bike",
          emptyList(),
          emptyList(),
          onDismiss = { dismissals++ },
          doseText = "12 cal",
          note = "Minute 2, steady pace",
          onEdit = { edits++ },
        )
      }
    }

    compose.onNodeWithText("12 cal").assertIsDisplayed()
    compose.onNodeWithText("Minute 2, steady pace").assertIsDisplayed()
    compose.onNodeWithText("Edit").assertIsDisplayed().performClick()
    assertEquals(1, edits)
    assertEquals(0, dismissals)
  }

  @Test
  fun `edit is absent without a callback and the empty line appears without description`() {
    setSheet(ThemeMode.Light, emptyList(), emptyList())
    compose.onAllNodesWithText("Edit").assertCountEquals(0)
    compose.onNodeWithText("No description for this exercise yet").assertIsDisplayed()
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
  }

  @Test fun withImageLight() = capture(ThemeMode.Light, Content.WithImage, "technique_light")

  @Test fun withImageDark() = capture(ThemeMode.Dark, Content.WithImage, "technique_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun withImageLargeLight() =
    capture(ThemeMode.Light, Content.WithImage, "technique_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun withImageLargeDark() = capture(ThemeMode.Dark, Content.WithImage, "technique_large_font_dark")

  @Test
  fun withNoteLight() = capture(ThemeMode.Light, Content.WithNote, "technique_with_note_light")

  @Test fun withNoteDark() = capture(ThemeMode.Dark, Content.WithNote, "technique_with_note_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun withNoteLargeLight() =
    capture(ThemeMode.Light, Content.WithNote, "technique_with_note_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun withNoteLargeDark() =
    capture(ThemeMode.Dark, Content.WithNote, "technique_with_note_large_font_dark")

  @Test fun emptyLight() = capture(ThemeMode.Light, Content.Empty, "technique_empty_light")

  @Test fun emptyDark() = capture(ThemeMode.Dark, Content.Empty, "technique_empty_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyLargeLight() =
    capture(ThemeMode.Light, Content.Empty, "technique_empty_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun emptyLargeDark() = capture(ThemeMode.Dark, Content.Empty, "technique_empty_large_font_dark")

  @Test
  fun currentExerciseWithTechniqueLight() {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) {
        Surface { CurrentExercise(sampleBlock().items[0], true, {}, {}, {}) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/run_current_technique_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun checkEditClearsNavigationBar(navBarDp: Int) {
    val steps =
      listOf(
        "Brace your core before you unrack the bar and keep your shoulders tight.",
        "Descend slowly until your hips break parallel and your knees track your toes.",
        "Pause with the bar tight against your back and your elbows under the bar.",
        "Drive through your heels and extend your hips and knees together.",
      )
    val editLabel =
      ApplicationProvider.getApplicationContext<Context>().getString(CoreUiR.string.technique_edit)
    renderWithNavigationBar(navBarDp) {
      TechniqueSheet(
        "Разведение рук перед грудью с резиновым жгутом",
        listOf("missing.png"),
        steps,
        note = "Лёгкая лента, без боли в плечах и локтях",
        onEdit = {},
        onDismiss = {},
      )
    }
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).performScrollToNode(hasText(editLabel))
    // Bring the trailing inset fully into the viewport, not just the button itself.
    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()
    val edit = compose.onNodeWithText(editLabel)
    edit.assertIsDisplayed()
    assertAboveNavigationBar(edit.fetchSemanticsNode().boundsInRoot.bottom, navBarDp)
  }

  private fun renderWithNavigationBar(navBarDp: Int, content: @Composable () -> Unit) {
    val bottomPx = with(compose.density) { navBarDp.dp.toPx().roundToInt() }
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottomPx))
        .build()
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme { Surface { content() } }
      }
    }
    compose.waitForIdle()
  }

  private fun assertAboveNavigationBar(bottomPx: Float, navBarDp: Int) {
    val rootBottomPx =
      compose.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
    val limitPx = rootBottomPx - with(compose.density) { navBarDp.dp.toPx() }
    val tolerancePx = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      bottomPx <= limitPx + tolerancePx,
      "the last element ends under the navigation bar: bottom $bottomPx, limit $limitPx",
    )
  }

  private enum class Content {
    WithImage,
    WithNote,
    Empty,
  }

  private fun setRussianSheet() {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          TechniqueSheetContent(
            "Растяжка сгибателей бедра стоя на одном колене",
            emptyList(),
            listOf(
              "Встаньте прямо, ноги на ширине плеч и чуть согнуты в коленях, поясница слегка прогнута",
              "Перенесите вес на переднюю ногу и мягко потяните бедро назад, не разворачивая таз",
            ),
            doseText = "3 подхода",
            onEdit = {},
          )
        }
      }
    }
  }

  private fun setSheet(
    mode: ThemeMode,
    images: List<String>,
    steps: List<String>,
    name: String = "Back squat",
    nameEnglish: String? = null,
  ) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        Surface { TechniqueSheetContent(name, images, steps, nameEnglish = nameEnglish) }
      }
    }
  }

  private fun capture(mode: ThemeMode, content: Content, name: String) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          when (content) {
            Content.WithImage ->
              TechniqueSheetContent(
                "Back squat",
                listOf("missing.png"),
                listOf("Brace your core.", "Descend below your knees."),
                doseText = "4 sets, 6 reps",
                onEdit = {},
              )
            Content.WithNote ->
              TechniqueSheetContent(
                "Air bike",
                emptyList(),
                emptyList(),
                doseText = "12 cal",
                note = "Minute 2, steady pace",
                onEdit = {},
              )
            Content.Empty -> TechniqueSheetContent("New movement", emptyList(), emptyList())
          }
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}

private const val GESTURE_NAV_DP = 24
private const val THREE_BUTTON_NAV_DP = 48
