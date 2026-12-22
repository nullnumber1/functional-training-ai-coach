package com.nullnumber1.aifit.features.checkin.acceptance

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.vm.CheckinRoute
import com.nullnumber1.aifit.features.checkin.vm.CheckinViewModel
import com.nullnumber1.aifit.features.checkin.vm.FakeGenerator
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Key of the note in the saved state of the released versions. */
private const val SAVED_NOTE = "note"

/** Acceptance tests of #702: the note of the check-in. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TextLimitCheckinAcceptanceTest : RestoredTextLimitRules() {
  private var savedState = SavedStateHandle()
  private var viewModel: CheckinViewModel? = null

  override val kept: String
    get() = checkNotNull(viewModel).state.value.form.note

  override fun prepare(text: String) {
    restart()
    checkNotNull(viewModel).onEvent(CheckinReducer.Event.NoteChanged(text))
  }

  override fun restore(text: String) {
    savedState = SavedStateHandle(mapOf(SAVED_NOTE to text))
    restart()
  }

  override fun restart() {
    viewModel = CheckinViewModel(FakeGenerator(), savedState = savedState)
  }

  @Composable
  override fun Screen() {
    CheckinRoute(checkNotNull(viewModel), {}, {}, {})
  }

  override fun field(): SemanticsNodeInteraction =
    compose.onNode(hasSetTextAction()).performScrollTo()
}
