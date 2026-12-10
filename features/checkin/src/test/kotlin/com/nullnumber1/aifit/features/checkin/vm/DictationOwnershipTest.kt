package com.nullnumber1.aifit.features.checkin.vm

import androidx.lifecycle.ViewModelStore
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.DictationView
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Two screens on one dictation. Features must not depend on each other, so the preview side is a
 * stand-in built on the same public [DictationOwner] that WorkoutPreviewViewModel uses.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DictationOwnershipTest {
  private val dispatcher = StandardTestDispatcher()
  private var standInScope: CoroutineScope? = null

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    standInScope?.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `a preview result reaches only the preview field`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val checkin = CheckinViewModel(FakeGenerator(), dictation = dictation)
      val preview = preview(dictation)
      advanceUntilIdle()
      assertEquals(DictationButtonState.Idle, checkin.state.value.dictationButton)
      assertEquals(DictationButtonState.Idle, preview.button.value)

      preview.tap()
      advanceUntilIdle()
      assertEquals(DictationButtonState.Busy, checkin.state.value.dictationButton)

      dictation.publish(DictationState.Recognized("плечо ноет"))
      advanceUntilIdle()

      assertEquals("плечо ноет", preview.feedback.value)
      assertEquals("", checkin.state.value.form.note)
      assertEquals(1, dictation.commands.count { it == "reset" })
    }

  @Test
  fun `a foreign recording makes the check-in button busy and its tap is ignored`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val checkin = CheckinViewModel(FakeGenerator(), dictation = dictation)
      val preview = preview(dictation)
      advanceUntilIdle()

      preview.tap()
      advanceUntilIdle()
      val commandsBeforeTap = dictation.commands.toList()

      checkin.onDictate()
      advanceUntilIdle()

      assertEquals(DictationButtonState.Busy, checkin.state.value.dictationButton)
      assertEquals(DictationButtonState.Recording, preview.button.value)
      assertEquals(commandsBeforeTap, dictation.commands)
    }

  @Test
  fun `clearing the check-in screen does not cancel a preview recording`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val checkin = CheckinViewModel(FakeGenerator(), dictation = dictation)
      val preview = preview(dictation)
      advanceUntilIdle()

      preview.tap()
      advanceUntilIdle()
      val commandsBeforeClear = dictation.commands.toList()

      ViewModelStore().apply { put("checkin", checkin) }.clear()
      advanceUntilIdle()

      assertEquals(commandsBeforeClear, dictation.commands)
      assertEquals(DictationState.Recording(0L), dictation.state.value)
      assertEquals(DictationButtonState.Recording, preview.button.value)
    }

  private fun preview(dictation: Dictation): PreviewStandIn {
    val scope = CoroutineScope(dispatcher + SupervisorJob())
    standInScope = scope
    return PreviewStandIn(dictation, scope)
  }
}

/** A stand-in for WorkoutPreviewViewModel: it owns only the dictation it started itself. */
private class PreviewStandIn(dictation: Dictation, scope: CoroutineScope) {
  private val owner = DictationOwner(dictation)
  val feedback = MutableStateFlow("")
  val button = MutableStateFlow(DictationButtonState.Idle)

  init {
    owner.state
      .onEach { view ->
        when (view) {
          DictationView.Free -> button.value = DictationButtonState.Idle
          DictationView.Foreign -> button.value = DictationButtonState.Busy
          is DictationView.Own -> {
            val state = view.state
            when (state) {
              DictationState.Idle -> button.value = DictationButtonState.Idle
              is DictationState.Recording -> button.value = DictationButtonState.Recording
              is DictationState.Recognizing -> button.value = DictationButtonState.Busy
              is DictationState.Recognized -> {
                feedback.value = state.text
                owner.consume()
              }
              is DictationState.Failed -> owner.consume()
            }
          }
        }
      }
      .launchIn(scope)
  }

  fun tap() {
    when (button.value) {
      DictationButtonState.Idle -> owner.start()
      DictationButtonState.Recording -> owner.stop()
      DictationButtonState.Busy -> Unit
    }
  }
}
