package com.nullnumber1.aifit.features.settings.acceptance

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.settings.NoOpSettingsContent
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.previewSettingsUiState
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #655 on Settings: the collapsed header and the edge below it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h640dp-xxhdpi")
class SettingsHeaderEdgeAcceptanceTest {
  @get:Rule(order = 0) val motion = NoEntranceMotion()

  @get:Rule(order = 1) val compose = createComposeRule()

  private val stage = HeaderEdgeStage(compose) { NoOpSettingsContent(previewSettingsUiState) }

  @Test
  fun `content cut by the header fades into the background`() {
    stage.open()
    stage.scrollTo(target())

    stage.assertTopFadesInEveryTheme()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `content cut by the header fades at font scale two`() {
    stage.open()
    stage.scrollTo(target())

    stage.assertTopFadesInEveryTheme()
  }

  @Test
  fun `the collapsed header has the background of the screen`() {
    stage.open()
    stage.scrollTo(target())

    stage.assertHeaderHasTheScreenBackgroundInEveryTheme()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `the collapsed header has the background of the screen at font scale two`() {
    stage.open()
    stage.scrollTo(target())

    stage.assertHeaderHasTheScreenBackgroundInEveryTheme()
  }

  @Test
  fun `the top edge has no fade at the start`() {
    stage.open()

    stage.assertNoTopFade()
  }

  @Test
  fun `the top fade goes when the content is back at its start`() {
    stage.open()
    stage.scrollTo(target())
    stage.assertTopFadesInEveryTheme()

    stage.scrollToStart()

    stage.assertNoTopFade()
  }

  private fun target(): String =
    ApplicationProvider.getApplicationContext<Context>().getString(R.string.settings_seed)
}
