package com.nullnumber1.aifit.features.checkin.vm

import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.testing.assertField
import com.nullnumber1.aifit.core.ui.testing.assertFullFieldKeepsItsText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Typing in the middle of a full field keeps its end (#702). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinNoteLimitTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `the note keeps its end`() {
    show(CheckinViewModel(FakeGenerator()))

    note().assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH) { compose.waitForIdle() }
  }

  @Test
  fun `a full note is restored whole and still takes nothing`() {
    val full = "x".repeat(FREE_TEXT_MAX_LENGTH - 3) + "END"
    show(CheckinViewModel(FakeGenerator(), savedState = SavedStateHandle(mapOf("note" to full))))

    note().performTextInputSelection(TextRange(5))
    note().performTextInput("a")
    compose.waitForIdle()

    note().assertField(full, TextRange(5))
  }

  private fun note() = compose.onNode(hasSetTextAction())

  private fun show(viewModel: CheckinViewModel) {
    compose.setContent { AppTheme { Surface { CheckinRoute(viewModel, {}, {}, {}) } } }
    compose.waitForIdle()
  }
}
