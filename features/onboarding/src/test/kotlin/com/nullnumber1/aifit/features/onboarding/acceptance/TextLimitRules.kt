package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import com.nullnumber1.aifit.features.onboarding.vm.FakeDictation
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingRoute
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingVmUiState
import com.nullnumber1.aifit.features.onboarding.vm.PreviewAi
import com.nullnumber1.aifit.features.onboarding.vm.PreviewDeps
import com.nullnumber1.aifit.features.onboarding.vm.PreviewPlaces
import com.nullnumber1.aifit.features.onboarding.vm.previewAi
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import org.junit.Rule
import org.junit.Test

/** Key of the step in the saved state of the released versions. */
private const val SAVED_STEP = "step"

/** One character for the user, 4, 4 and 8 units of the limit. */
private const val FLAG = "\uD83C\uDDEB\uD83C\uDDEE"
private const val SKIN_TONE = "\uD83D\uDC4D\uD83C\uDFFD"
private const val FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"

/** The connected onboarding screen of a returning user, opened on one step. */
abstract class TextLimitScreen(step: OnboardingStep) {
  @get:Rule val compose = createComposeRule()

  private val dictation = FakeDictation()
  private var savedState = SavedStateHandle(mapOf(SAVED_STEP to step.name))
  private var deps = PreviewDeps(Profile("less volume", 2))
  private var places = PreviewPlaces(listOf(place("Gym", null)))
  private var viewModel by mutableStateOf<OnboardingViewModel?>(null)

  protected val state: OnboardingVmUiState
    get() = checkNotNull(viewModel).state.value

  /** Replaces the stored data; the next [start] reads it. */
  protected fun store(
    name: String = "Gym",
    note: String? = null,
    about: String = "less volume",
    baseUrl: String = "https://synthetic.invalid/v1",
    model: String = "model-a",
  ) {
    deps = PreviewDeps(Profile(about, 2), previewAi(baseUrl, model))
    places = PreviewPlaces(listOf(place(name, note)))
  }

  /** The next [start] is a new process with a copy of the saved state of the current one. */
  protected fun keepOnlySavedState() {
    val old = savedState
    savedState = SavedStateHandle(old.keys().associateWith { old.get<Any>(it) })
    store()
  }

  /** Shows the screen of a new process. */
  protected fun start() {
    val first = viewModel == null
    val ai = PreviewAi()
    viewModel =
      OnboardingViewModel(
        defaultSeed = "synthetic default seed",
        profile = deps,
        places = places,
        settings = deps,
        checker = ai,
        clients = ai,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        dictation = dictation,
        savedState = savedState,
      )
    if (first) {
      compose.setContent {
        AppTheme {
          Surface {
            Box {
              val current = viewModel
              if (current != null) key(current) { OnboardingRoute(current, onDone = {}) }
            }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  /** The recognizer returns [text]. */
  protected fun dictate(text: String) {
    compose.runOnIdle {
      checkNotNull(viewModel).onDictate()
      dictation.publish(DictationState.Recognized(text))
    }
    compose.waitForIdle()
  }

  protected fun tap(label: String) {
    compose.onNodeWithText(label).performClick()
    compose.waitForIdle()
  }

  /** Names long runs by their length, so a failure can be read. */
  protected fun brief(text: String): String =
    text.replace(Regex("x{20,}")) { "<${it.value.length} x>" }

  private fun place(name: String, note: String?) =
    Place("gym", name, PlaceType.Gym, inventoryNote = note)
}

/**
 * Rules of #702 for one field of the connected onboarding screen. Every check compares the shown
 * text, the cursor and the text kept by the view model.
 */
abstract class TextLimitRules(step: OnboardingStep, private val limit: Int = 2_000) :
  TextLimitScreen(step) {

  /** Exactly the limit; the end differs from the filling. */
  protected val full: String = "first" + "x".repeat(limit - 10) + "ENDed"

  /** The text that the view model keeps now. */
  protected abstract val kept: String

  protected abstract fun field(): SemanticsNodeInteraction

  /** Puts [text] into storage, past every limit of the screen. */
  protected abstract fun storeText(text: String)

  /** Goes to a neighbour step and back. */
  protected open fun leaveAndReturn() {
    tap("Next")
    field().assertDoesNotExist()
    tap("Back")
  }

  @Test
  fun `a letter in the middle of a full text is rejected`() {
    open(full)
    select(TextRange(5))

    type("M")

    assertField(full, cursor = 5)
  }

  @Test
  fun `a text pasted in the middle is cut to the room and the end stays`() {
    open("first" + "x".repeat(limit - 13) + "ENDed")
    select(TextRange(5))

    type("12345")

    assertField("first123" + "x".repeat(limit - 13) + "ENDed", cursor = 8)
  }

  @Test
  fun `a longer text over a selection gets the room of the selection`() {
    open(full)
    select(TextRange(0, 5))

    type("1234567")

    assertField("12345" + "x".repeat(limit - 10) + "ENDed", cursor = 5)
  }

  @Test
  fun `a composed emoji is accepted whole or not at all`() {
    listOf(FLAG to 4, SKIN_TONE to 4, FAMILY to 8).forEachIndexed { index, (emoji, size) ->
      val short = "x".repeat(limit - size + 1)
      if (index == 0) open(short) else replace(short)
      type(emoji)
      assertField(short)

      val fits = "x".repeat(limit - size)
      replace(fits)
      type(emoji)
      assertField(fits + emoji)
    }
  }

  @Test
  fun `deleted characters free exactly their room`() {
    open(full)
    select(TextRange(5, 7))
    type("")
    assertField("first" + "x".repeat(limit - 12) + "ENDed", cursor = 5)

    listOf("1", "2", "3").forEach(::type)

    assertField("first12" + "x".repeat(limit - 12) + "ENDed", cursor = 7)
  }

  @Test
  fun `the same text pasted twice in one frame is cut once`() {
    open("first" + "x".repeat(limit - 18) + "ENDed")
    select(TextRange(5))
    val insert =
      checkNotNull(field().fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor].action)

    compose.runOnUiThread {
      val accepted = List(2) { insert(AnnotatedString("12345")) }
      check(accepted.first()) { "setup: the field takes no text" }
    }
    compose.waitForIdle()

    assertField("first12345123" + "x".repeat(limit - 18) + "ENDed", cursor = 13)
  }

  @Test
  fun `another step and back keeps the full text and its limit`() {
    open(full)

    leaveAndReturn()
    assertTexts(full)
    select(TextRange(5))
    type("M")

    assertField(full, cursor = 5)
  }

  @Test
  fun `below the limit typing and pasting and replacing work as before`() {
    open("less lume")
    select(TextRange(5))
    type("v")
    type("o")
    assertField("less volume", cursor = 7)

    select(TextRange(0, 4))
    type("much more")
    assertField("much more volume", cursor = 9)

    select(TextRange(16))
    type(FAMILY)
    assertField("much more volume$FAMILY")
  }

  @Test
  fun `a full text is restored after process death and keeps its limit`() {
    open(full)

    keepOnlySavedState()
    start()
    assertTexts(full)
    select(TextRange(5))
    type("M")

    assertField(full, cursor = 5)
  }

  @Test
  fun `a stored text over the limit is cut once and typing deletes nothing more`() {
    storeText("$full and more")
    start()
    assertTexts(full)

    select(TextRange(5))
    type("M")

    assertField(full, cursor = 5)
  }

  @Test
  fun `a stored text over the limit ends with a whole character`() {
    storeText("first" + "x".repeat(limit - 10) + FAMILY)
    start()

    assertTexts("first" + "x".repeat(limit - 10))
  }

  /** Shows the field and enters [text], which fits into it. */
  protected fun open(text: String) {
    start()
    replace(text)
  }

  /** Compares the texts of a field that has not been touched yet. */
  protected fun assertTexts(text: String) {
    assertEquals(brief(text), brief(shown()), "the shown text")
    assertEquals(brief(text), brief(kept), "the text of the view model")
  }

  private fun assertField(text: String, cursor: Int = text.length) {
    assertTexts(text)
    val selection = field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
    assertEquals(TextRange(cursor), selection, "the cursor")
  }

  private fun select(range: TextRange) {
    field().performTextInputSelection(range)
    compose.waitForIdle()
  }

  /** One change of the keyboard: a letter, or a paste as one piece. */
  private fun type(text: String) {
    field().performTextInput(text)
    compose.waitForIdle()
  }

  private fun replace(text: String) {
    select(TextRange(0, shown().length))
    type("")
    type(text)
    assertEquals(brief(text), brief(shown()), "setup: the text of the field")
  }

  private fun shown(): String =
    field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text
}
