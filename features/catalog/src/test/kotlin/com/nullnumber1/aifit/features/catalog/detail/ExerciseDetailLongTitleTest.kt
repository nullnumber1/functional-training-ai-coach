package com.nullnumber1.aifit.features.catalog.detail

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.R
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The exercise name is the main information on the detail screen. The longest localized names must
 * be readable in full in both supported locales, at both accessibility sizes and on both window
 * widths, without the fade becoming the normal way to read them.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ExerciseDetailLongTitleTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `90 90 hamstring fits in Russian at regular font`() =
    capture(
      HAMSTRING,
      HAMSTRING_EN,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_ru_411_fs1_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `90 90 hamstring fits in Russian at double font`() =
    capture(
      HAMSTRING,
      HAMSTRING_EN,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_ru_411_fs2_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi")
  fun `90 90 hamstring fits in Russian on a narrow window`() =
    capture(
      HAMSTRING,
      HAMSTRING_EN,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_ru_360_fs1_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `90 90 hamstring fits in Russian on a narrow window at double font`() =
    capture(
      HAMSTRING,
      HAMSTRING_EN,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_ru_360_fs2_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `90 90 hamstring fits in English at regular font`() =
    capture(
      HAMSTRING_EN,
      null,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_en_411_fs1_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `90 90 hamstring fits in English at double font`() =
    capture(
      HAMSTRING_EN,
      null,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_en_411_fs2_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi")
  fun `90 90 hamstring fits in English on a narrow window`() =
    capture(
      HAMSTRING_EN,
      null,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_en_360_fs1_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `90 90 hamstring fits in English on a narrow window at double font`() =
    capture(
      HAMSTRING_EN,
      null,
      HAMSTRING_ID,
      "exercise_detail_90_90_hamstring_en_360_fs2_light",
    )

  @Test
  fun `longest name fits in Russian at regular font`() =
    capture(LONGEST, LONGEST_EN, LONGEST_ID, "exercise_detail_longest_ru_411_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `longest name fits in Russian at double font`() =
    capture(LONGEST, LONGEST_EN, LONGEST_ID, "exercise_detail_longest_ru_411_fs2_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi")
  fun `longest name fits in Russian on a narrow window`() =
    capture(LONGEST, LONGEST_EN, LONGEST_ID, "exercise_detail_longest_ru_360_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `longest name fits in Russian on a narrow window at double font`() =
    capture(LONGEST, LONGEST_EN, LONGEST_ID, "exercise_detail_longest_ru_360_fs2_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `longest name fits in English at regular font`() =
    capture(LONGEST_EN, null, LONGEST_ID, "exercise_detail_longest_en_411_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `longest name fits in English at double font`() =
    capture(LONGEST_EN, null, LONGEST_ID, "exercise_detail_longest_en_411_fs2_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi")
  fun `longest name fits in English on a narrow window`() =
    capture(LONGEST_EN, null, LONGEST_ID, "exercise_detail_longest_en_360_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `longest name fits in English on a narrow window at double font`() =
    capture(LONGEST_EN, null, LONGEST_ID, "exercise_detail_longest_en_360_fs2_light")

  @Test
  fun `90 90 hamstring title has no visual overflow at regular font`() {
    assertFullyVisible(HAMSTRING, HAMSTRING_EN, HAMSTRING_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.3f)
  fun `90 90 hamstring title has no visual overflow at small accessibility font`() {
    assertFullyVisible(HAMSTRING, HAMSTRING_EN, HAMSTRING_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.5f)
  fun `90 90 hamstring title has no visual overflow at medium accessibility font`() {
    assertFullyVisible(HAMSTRING, HAMSTRING_EN, HAMSTRING_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.8f)
  fun `90 90 hamstring title has no visual overflow at large accessibility font`() {
    assertFullyVisible(HAMSTRING, HAMSTRING_EN, HAMSTRING_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `90 90 hamstring title has no visual overflow at double font`() {
    assertFullyVisible(HAMSTRING, HAMSTRING_EN, HAMSTRING_ID)
  }

  @Test
  fun `longest title has no visual overflow at regular font`() {
    assertFullyVisible(LONGEST, LONGEST_EN, LONGEST_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.3f)
  fun `longest title has no visual overflow at small accessibility font`() {
    assertFullyVisible(LONGEST, LONGEST_EN, LONGEST_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.5f)
  fun `longest title has no visual overflow at medium accessibility font`() {
    assertFullyVisible(LONGEST, LONGEST_EN, LONGEST_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1.8f)
  fun `longest title has no visual overflow at large accessibility font`() {
    assertFullyVisible(LONGEST, LONGEST_EN, LONGEST_ID)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `longest title has no visual overflow at double font`() {
    assertFullyVisible(LONGEST, LONGEST_EN, LONGEST_ID)
  }

  @Test
  fun `line limit grows with font size and is capped at six`() {
    assertEquals(4, expandedTitleMaxLines(1f))
    assertEquals(5, expandedTitleMaxLines(1.2f))
    assertEquals(6, expandedTitleMaxLines(1.3f))
    assertEquals(6, expandedTitleMaxLines(1.5f))
    assertEquals(6, expandedTitleMaxLines(1.8f))
    assertEquals(6, expandedTitleMaxLines(2f))
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `grown header keeps the back row and the English caption clear of the title`() {
    setContent(
      LONGEST,
      LONGEST_EN,
      LONGEST_ID,
      mutableStateOf(ThemeSettings(mode = ThemeMode.Light)),
    )
    val title = bounds(DETAIL_TITLE_EXPANDED_TAG)
    val caption = bounds(DETAIL_SUBTITLE_TAG)
    val backLabel =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.catalog_detail_back)
    val back = compose.onNodeWithContentDescription(backLabel).fetchSemanticsNode().boundsInRoot
    check(title.top >= back.bottom) {
      "title top ${title.top} is above the back row ${back.bottom}"
    }
    check(title.bottom <= caption.top) {
      "title bottom ${title.bottom} overlaps the caption top ${caption.top}"
    }
  }

  private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

  private fun capture(name: String, nameEnglish: String?, id: String, golden: String) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    setContent(name, nameEnglish, id, settings)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$golden.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun assertFullyVisible(name: String, nameEnglish: String?, id: String) {
    setContent(name, nameEnglish, id, mutableStateOf(ThemeSettings(mode = ThemeMode.Light)))
    val layouts = mutableListOf<TextLayoutResult>()
    val node = compose.onNodeWithTag(DETAIL_TITLE_EXPANDED_TAG).fetchSemanticsNode()
    check(node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
    val layout = layouts.single()
    check(!layout.hasVisualOverflow) {
      "title uses ${layout.lineCount} of ${layout.layoutInput.maxLines} lines in ${layout.size}"
    }
  }

  private fun setContent(
    name: String,
    nameEnglish: String?,
    id: String,
    settings: MutableState<ThemeSettings>,
  ) {
    val state =
      sampleDetailContent.copy(
        exercise =
          sampleDetailContent.exercise.copy(
            id = id,
            name = name,
            nameEnglish = nameEnglish,
          ),
      )
    compose.setContent {
      AppTheme(settings.value) { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
    compose.waitForIdle()
  }

  private companion object {
    const val HAMSTRING = "Растяжка задней поверхности бедра лёжа под прямым углом"
    const val HAMSTRING_EN = "90/90 Hamstring"
    const val HAMSTRING_ID = "90_90_Hamstring"
    const val LONGEST = "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    const val LONGEST_EN = "Iron Crosses (stretch)"
    const val LONGEST_ID = "Iron_Crosses_stretch"
  }
}
