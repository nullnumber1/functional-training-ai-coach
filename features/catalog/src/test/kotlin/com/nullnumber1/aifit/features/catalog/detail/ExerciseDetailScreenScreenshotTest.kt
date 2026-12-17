package com.nullnumber1.aifit.features.catalog.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.ExerciseLevel
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.ui.component.AssetImage
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.LONG_RU_SOURCE
import com.nullnumber1.aifit.features.catalog.LONG_RU_STEP
import com.nullnumber1.aifit.features.catalog.PseudoLocaleAllow
import com.nullnumber1.aifit.features.catalog.assertTextWithinBounds
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(sampleDetailContent, {}, {}) } }
    }
    compose.waitForIdle()

    assertAllTextFromResources(compose, allow = PseudoLocaleAllow.exerciseDetail)
  }

  @Test
  fun contentLight() =
    capture(sampleDetailContent, ThemeMode.Light, "exercise_detail_content_light")

  @Test
  fun contentDark() = capture(sampleDetailContent, ThemeMode.Dark, "exercise_detail_content_dark")

  @Test fun levelLight() = capture(withLevel(), ThemeMode.Light, "exercise_detail_level_light")

  @Test fun levelDark() = capture(withLevel(), ThemeMode.Dark, "exercise_detail_level_dark")

  @Test
  fun customLight() = capture(sampleCustomContent, ThemeMode.Light, "exercise_detail_custom_light")

  @Test
  fun customDark() = capture(sampleCustomContent, ThemeMode.Dark, "exercise_detail_custom_dark")

  @Test
  fun singlePointLight() =
    capture(singlePoint(), ThemeMode.Light, "exercise_detail_single_point_light")

  @Test
  fun singlePointDark() =
    capture(singlePoint(), ThemeMode.Dark, "exercise_detail_single_point_dark")

  @Test
  fun loadingLight() =
    capture(ExerciseDetailUiState.Loading, ThemeMode.Light, "exercise_detail_loading_light")

  @Test
  fun loadingDark() =
    capture(ExerciseDetailUiState.Loading, ThemeMode.Dark, "exercise_detail_loading_dark")

  @Test
  fun noMusclesLight() = capture(noMuscles(), ThemeMode.Light, "exercise_detail_no_muscles_light")

  @Test
  fun noMusclesDark() = capture(noMuscles(), ThemeMode.Dark, "exercise_detail_no_muscles_dark")

  @Test
  fun errorLight() =
    capture(ExerciseDetailUiState.Error, ThemeMode.Light, "exercise_detail_error_light")

  @Test
  fun errorDark() =
    capture(ExerciseDetailUiState.Error, ThemeMode.Dark, "exercise_detail_error_dark")

  @Test
  fun notFoundLight() =
    capture(ExerciseDetailUiState.NotFound, ThemeMode.Light, "exercise_detail_not_found_light")

  @Test
  fun notFoundDark() =
    capture(ExerciseDetailUiState.NotFound, ThemeMode.Dark, "exercise_detail_not_found_dark")

  @Test
  fun withImagesLight() =
    capture(withImages(), ThemeMode.Light, "exercise_detail_with_images_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontLight() =
    capture(sampleDetailContent, ThemeMode.Light, "exercise_detail_large_font_light")

  @Test
  fun mixedFactsLight() =
    capture(sampleMixedFactsContent, ThemeMode.Light, "exercise_detail_mixed_facts_light")

  @Test
  fun mixedFactsDark() =
    capture(sampleMixedFactsContent, ThemeMode.Dark, "exercise_detail_mixed_facts_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun mixedFactsRuLargeFontLight() =
    capture(
      sampleMixedFactsContent,
      ThemeMode.Light,
      "exercise_detail_mixed_facts_ru_large_font_light",
    )

  @Test
  fun neverLoggedEnFont1() =
    capture(neverLogged(), ThemeMode.Light, "exercise_detail_never_logged_en_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun neverLoggedEnFont2() =
    capture(neverLogged(), ThemeMode.Light, "exercise_detail_never_logged_en_fs2_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun neverLoggedRuFont1() =
    capture(neverLogged(), ThemeMode.Light, "exercise_detail_never_logged_ru_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun neverLoggedRuFont2() =
    capture(neverLogged(), ThemeMode.Light, "exercise_detail_never_logged_ru_fs2_light")

  @Test
  fun loggedEnFont1() = capture(logged(), ThemeMode.Light, "exercise_detail_logged_en_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun loggedEnFont2() = capture(logged(), ThemeMode.Light, "exercise_detail_logged_en_fs2_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun loggedRuFont1() = capture(logged(), ThemeMode.Light, "exercise_detail_logged_ru_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun loggedRuFont2() = capture(logged(), ThemeMode.Light, "exercise_detail_logged_ru_fs2_light")

  @Test fun historyRowsEnFont1() = assertHistoryRowLayout()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun historyRowsEnFont2() = assertHistoryRowLayout()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun historyRowsRuFont1() = assertHistoryRowLayout()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun historyRowsRuFont2() = assertHistoryRowLayout()

  /** Layout and contrast of the two-row history at both locales and both text sizes. */
  private fun assertHistoryRowLayout() {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) { Surface { ExerciseDetailScreen(twoSessionsOneDate(), {}, {}) } }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(settings)
  }

  @Test fun rowCaloriesDetailsIslandEn() = captureDetailsIsland("exercise_detail_muscles_island_en")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun rowCaloriesDetailsIslandRu() = captureDetailsIsland("exercise_detail_muscles_island_ru")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun rowCaloriesDetailsIslandEnLargeFont() =
    captureDetailsIsland("exercise_detail_muscles_island_en_large_font")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun rowCaloriesDetailsIslandRuLargeFont() =
    captureDetailsIsland("exercise_detail_muscles_island_ru_large_font")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = captureRussian(ThemeMode.Light, "exercise_detail_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFontLight() =
    captureRussian(ThemeMode.Light, "exercise_detail_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun collapsedWindmillEnglishTitleLight() =
    captureCollapsed(WINDMILL, ThemeMode.Light, "exercise_detail_collapsed_windmill_en_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun collapsedWindmillEnglishTitleDoubleFontLight() =
    captureCollapsed(WINDMILL, ThemeMode.Light, "exercise_detail_collapsed_windmill_en_fs2_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun collapsedLongestRussianTitleLight() =
    captureCollapsed(LONGEST_RU, ThemeMode.Light, "exercise_detail_collapsed_longest_ru_fs1_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun collapsedLongestRussianTitleDoubleFontLight() =
    captureCollapsed(LONGEST_RU, ThemeMode.Light, "exercise_detail_collapsed_longest_ru_fs2_light")

  /** Scrolls past the expanded title, then captures the pinned one-line header. */
  private fun captureCollapsed(title: String, mode: ThemeMode, name: String) {
    val state =
      sampleDetailContent.copy(
        exercise = sampleDetailContent.exercise.copy(id = "audit", name = title),
      )
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
    compose.waitForIdle()
    compose.onNodeWithText("Drive through your heels.").performScrollTo()
    compose.waitForIdle()
    compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED_TAG).assertExists()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun russianLongTitleOnNarrowWindowLight() {
    val state =
      sampleDetailContent.copy(
        exercise =
          sampleDetailContent.exercise.copy(
            name = "Приседания с гирей на груди",
            nameEnglish = "Goblet Squat",
          ),
      )
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/exercise_detail_ru_narrow_long_title_light.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun captureRussian(mode: ThemeMode, name: String) {
    capture(sampleDetailContent, mode, name)
    assertTextWithinBounds(compose)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianCcBySaSourceLight() =
    captureRussianCcBySa(ThemeMode.Light, "exercise_detail_ru_cc_by_sa_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianCcBySaSourceDoubleFontLight() =
    captureRussianCcBySa(ThemeMode.Light, "exercise_detail_ru_cc_by_sa_large_font_light")

  private fun captureRussianCcBySa(mode: ThemeMode, name: String) {
    val state =
      sampleDetailContent.copy(
        exercise =
          sampleDetailContent.exercise.copy(
            name = "Сгибания рук со штангой",
            nameEnglish = "Barbell curl",
            instructions = listOf(LONG_RU_STEP, LONG_RU_STEP),
            source =
              Source(
                title = LONG_RU_SOURCE,
                url =
                  "https://ru.wikipedia.org/wiki/%D0%A1%D0%B3%D0%B8%D0%B1%D0%B0%D0%BD%D0%B8%D1%8F_%D1%80%D1%83%D0%BA",
                license = "CC BY-SA 4.0",
                mode = TextMode.CC_BY_SA,
              ),
          ),
      )
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
    // The technique is at the bottom of a scrollable screen: show the source and its license.
    compose.onNodeWithText("CC BY-SA 4.0").performScrollTo()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
    assertTextWithinBounds(compose)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1400dp-xxhdpi")
  fun tallContentLight() =
    capture(sampleDetailContent, ThemeMode.Light, "exercise_detail_tall_content_light")

  @Test
  fun assetImageMissingPath() {
    compose.setContent {
      AppTheme {
        Surface {
          AssetImage(
            path = "missing.png",
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(AppTheme.sizes.emptyStateIcon * 2),
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/exercise_asset_image_missing.png")
  }

  /** Row (Calories) from functional.json: its raw keys must render as localized muscle names. */
  private val rowCaloriesExercise =
    ExerciseDetailUi(
      id = "row_calories",
      name = "Row (Calories)",
      pattern = MovementPattern.Cardio,
      equipment = listOf(Equipment.Rower),
      muscles = listOf("lower_back", "quadriceps", "lats"),
      instructions = emptyList(),
      images = emptyList(),
      custom = false,
    )

  private fun captureDetailsIsland(name: String) {
    compose.setContent { AppTheme { Surface { MetadataIsland(rowCaloriesExercise) } } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun withLevel() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(level = ExerciseLevel.Expert),
    )

  private fun singlePoint() =
    sampleDetailContent.copy(
      topKg = listOf(WeightPoint(LocalDate.of(2026, 12, 12), 65f)),
      lastSessions = emptyList(),
    )

  private fun neverLogged() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(name = "Advanced Kettlebell Windmill"),
      topKg = emptyList(),
      lastSessions = emptyList(),
      sessionCount = 0,
    )

  private fun logged() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(name = "Advanced Kettlebell Windmill"),
      sessionCount = 2,
    )

  /** Two sessions on one date: the first has no facts, the second has two logged sets. */
  private fun twoSessionsOneDate() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(name = "Inchworm"),
      topKg = emptyList(),
      sessionCount = 2,
      lastSessions =
        listOf(
          SessionFacts(
            LocalDate.of(2026, 12, 13),
            emptyList(),
            workoutTitle = "Morning strength",
          ),
          SessionFacts(
            LocalDate.of(2026, 12, 13),
            listOf(SetFact(60.0, 5), SetFact(62.5, 3)),
            workoutTitle = "Evening session",
          ),
        ),
    )

  private fun noMuscles() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(muscles = emptyList()),
    )

  private fun withImages() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(images = listOf("missing.png")),
    )

  private fun capture(state: ExerciseDetailUiState, mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private companion object {
    const val WINDMILL = "Advanced Kettlebell Windmill"
    const val LONGEST_RU =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
  }
}
