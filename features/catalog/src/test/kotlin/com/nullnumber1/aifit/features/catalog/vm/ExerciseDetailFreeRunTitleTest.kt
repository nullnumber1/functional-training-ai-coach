package com.nullnumber1.aifit.features.catalog.vm

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.detail.DETAIL_SESSION_ROW_TAG
import java.util.Locale
import kotlin.test.assertContains
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Titles in the workout list of a running exercise, from the stored record to the row (#680). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailFreeRunTitleTest {
  @get:Rule val compose = createComposeRule()

  private var locale by mutableStateOf(EN)

  @Test
  fun `a free run reads in the app language with and without a log`() {
    show(RU, runRecord("logged", day = 13, log = runLog), runRecord("unlogged", day = 12))

    assertContains(rowTexts(0), "Бег")
    assertContains(rowTexts(1), "Бег")
  }

  @Test
  fun `a free run is Run in English`() {
    show(EN, runRecord("free", day = 13))

    assertContains(rowTexts(0), "Run")
  }

  @Test fun `a workout from the coach keeps its title in Russian`() = assertCoachTitles(RU)

  @Test fun `a workout from the coach keeps its title in English`() = assertCoachTitles(EN)

  @Test
  fun `a row without a title has no caption`() {
    show(RU, runRecord("untitled", day = 13, title = ""))

    assertEquals(2, rowTexts(0).size, "only the date and the missing log: ${rowTexts(0)}")
    assertContains(rowTexts(0), "Не записано")
  }

  @Test
  fun `the title of an open card follows the app language`() {
    show(EN, runRecord("free", day = 13))
    assertContains(rowTexts(0), "Run")

    locale = RU
    compose.waitForIdle()
    assertContains(rowTexts(0), "Бег")

    locale = EN
    compose.waitForIdle()
    assertContains(rowTexts(0), "Run")
  }

  @Test
  fun `a run deleted while the card is open leaves the list`() {
    val kept = runRecord("coach", day = 12, title = "Easy river run")
    val workouts = show(RU, runRecord("free", day = 13), kept)
    assertContains(rowTexts(0), "Бег")

    workouts.publish(listOf(kept))
    compose.waitForIdle()

    assertContains(rowTexts(0), "Easy river run")
    compose.onNodeWithTag("$DETAIL_SESSION_ROW_TAG:1").assertDoesNotExist()
  }

  /** A run with its own title, and a workout of two blocks that the coach called "Run". */
  private fun assertCoachTitles(language: Locale) {
    show(
      language,
      runRecord("own", day = 13, title = "Easy river run"),
      runRecord("blocks", day = 12, blocks = 2),
    )

    assertContains(rowTexts(0), "Easy river run")
    assertContains(rowTexts(1), "Run")
  }

  private fun show(language: Locale, vararg records: WorkoutRecord): FakeWorkouts {
    locale = language
    val workouts = FakeWorkouts(records.toList())
    val viewModel = ExerciseDetailViewModel(OUTDOOR_RUN, runCatalog(), workouts, catalogZone)
    compose.setContent {
      Localized(locale) {
        AppTheme { Surface { ExerciseDetailRoute(viewModel, onBack = {}) } }
      }
    }
    compose.waitForIdle()
    return workouts
  }

  private fun rowTexts(index: Int): List<String> =
    compose
      .onAllNodes(
        hasAnyAncestor(hasTestTag("$DETAIL_SESSION_ROW_TAG:$index")),
        useUnmergedTree = true,
      )
      .fetchSemanticsNodes()
      .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
      .map { it.text }

  @Composable
  private fun Localized(language: Locale, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val current = LocalConfiguration.current
    val configuration = remember(language) { Configuration(current).apply { setLocale(language) } }
    val context = remember(configuration) { base.createConfigurationContext(configuration) }
    CompositionLocalProvider(
      LocalContext provides context,
      LocalResources provides context.resources,
      LocalConfiguration provides configuration,
      content = content,
    )
  }

  private companion object {
    val EN: Locale = Locale.forLanguageTag("en")
    val RU: Locale = Locale.forLanguageTag("ru")
  }
}
