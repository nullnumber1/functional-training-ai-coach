package com.nullnumber1.aifit.features.history.detail

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.ui.testing.HeaderRestoreHarness
import com.nullnumber1.aifit.core.ui.testing.HeaderSetup
import com.nullnumber1.aifit.core.ui.testing.HeaderSetup.Companion.EN
import com.nullnumber1.aifit.core.ui.testing.HeaderSetup.Companion.RU
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A configuration change or a process restore leaves the history card header fully collapsed or
 * fully expanded, never between the two rows with both titles drawn (#514). The font cases use a
 * title that wraps to two collapsed lines at double font, so the collapsed row grows as well; the
 * locale cases use a free run, whose title comes from the app resources.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailHeaderRestoreTest {

  @get:Rule val compose = createComposeRule()

  private var runSession = false

  private val harness =
    HeaderRestoreHarness(compose, DETAIL_TOP_BAR_TAG, FOOTER) { _, loaded ->
      val state =
        if (!loaded) HistoryDetailUiState.Loading
        else if (runSession) sampleDetailContent.copy(title = FREE_RUN_TITLE, isRunSession = true)
        else sampleDetailContent.copy(title = LONG_TITLE)
      HistoryDetailScreen(state, {})
    }

  @Test
  fun `collapsed header stays collapsed when the font grows`() =
    harness.restore(HeaderSetup(1f, RU), HeaderSetup(2f, RU), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the font shrinks`() =
    harness.restore(HeaderSetup(2f, RU), HeaderSetup(1f, RU), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the locale changes to Russian`() = runSession {
    harness.restore(HeaderSetup(1f, EN), HeaderSetup(1f, RU), collapsed = true)
  }

  @Test
  fun `collapsed header stays collapsed when the locale changes to English`() = runSession {
    harness.restore(HeaderSetup(1f, RU), HeaderSetup(1f, EN), collapsed = true)
  }

  @Test
  fun `expanded header stays expanded when the font grows`() =
    harness.restore(HeaderSetup(1f, RU), HeaderSetup(2f, RU), collapsed = false)

  @Test
  fun `expanded header stays expanded when the font shrinks`() =
    harness.restore(HeaderSetup(2f, RU), HeaderSetup(1f, RU), collapsed = false)

  @Test
  fun `expanded header stays expanded when the locale changes to Russian`() = runSession {
    harness.restore(HeaderSetup(1f, EN), HeaderSetup(1f, RU), collapsed = false)
  }

  @Test
  fun `expanded header stays expanded when the locale changes to English`() = runSession {
    harness.restore(HeaderSetup(1f, RU), HeaderSetup(1f, EN), collapsed = false)
  }

  @Test
  fun `header collapsed over unscrolled content expands after a restore that starts loading`() =
    harness.restoreThroughLoading(HeaderSetup(1f, RU))

  private fun runSession(block: () -> Unit) {
    runSession = true
    block()
  }

  private companion object {
    // Wraps to the two collapsed lines allowed at double font (HistoryDetailCollapsedTitleTest).
    const val LONG_TITLE = "Приседания, жим стоя и кузнечные махи"
    const val FOOTER = "Heavy squats, finisher felt fast."
  }
}
