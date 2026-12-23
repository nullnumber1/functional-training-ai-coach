package com.nullnumber1.aifit.features.settings.acceptance

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.vm.FakeCarried
import com.nullnumber1.aifit.features.settings.vm.FakePlaces
import com.nullnumber1.aifit.features.settings.vm.FakePool
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewAi
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDeps
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDictation
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDocumentIo
import com.nullnumber1.aifit.features.settings.vm.SettingsRoute
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** One character for the user, 4, 4 and 8 units of the limit. */
private const val FLAG = "\uD83C\uDDEB\uD83C\uDDEE"
private const val SKIN_TONE = "\uD83D\uDC4D\uD83C\uDFFD"
private const val FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"

/**
 * Rules of #702 for one field of the connected settings screen. Every check compares the shown
 * text, the cursor and the text kept by the view model.
 */
abstract class TextLimitRules(private val limit: Int = 2_000) {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  /** Exactly the limit; the end differs from the filling. */
  protected val full: String = "first" + "x".repeat(limit - 10) + "ENDed"

  private val dictation = SettingsPreviewDictation()
  private var places = FakePlaces(listOf(place("Gym", null)))
  private var deps = SettingsPreviewDeps(Profile("less volume", 2))
  private var visible by mutableStateOf(true)
  private var viewModel by mutableStateOf<SettingsViewModel?>(null)

  protected val state: SettingsVmUiState.Ready
    get() = checkNotNull(viewModel).state.value as SettingsVmUiState.Ready

  protected val storedNote: String?
    get() = places.snapshot.single().inventoryNote

  /** The text that the view model keeps now. */
  protected abstract val kept: String

  /** Opens the sheet with the field. */
  protected abstract fun openField()

  protected abstract fun field(): SemanticsNodeInteraction

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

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
    settle()

    assertField("first12345123" + "x".repeat(limit - 18) + "ENDed", cursor = 13)
  }

  @Test
  fun `a field shown again keeps the full text and its limit`() {
    open(full)
    compose.runOnIdle { visible = false }
    settle()
    compose.runOnIdle { visible = true }
    settle()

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

  /** Replaces the stored data; the next [start] reads it. */
  protected fun store(name: String = "Gym", note: String? = null, about: String = "less volume") {
    places = FakePlaces(listOf(place(name, note)))
    deps = SettingsPreviewDeps(Profile(about, 2))
  }

  /** Shows the screen of a new process over the stored data. */
  protected fun start() {
    val first = viewModel == null
    val ai = SettingsPreviewAi()
    viewModel =
      SettingsViewModel(
        settings = deps,
        profile = deps.profile,
        equipment = deps,
        backup = deps.backup,
        checker = ai,
        clients = ai,
        documents = SettingsPreviewDocumentIo(),
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        dictation = dictation,
        appScope = CoroutineScope(dispatcher),
        places = places,
        pool = FakePool(),
        carried = FakeCarried(),
      )
    if (first) {
      compose.setContent {
        AppTheme {
          Surface {
            Box {
              val current = viewModel
              if (visible && current != null) key(current) { SettingsRoute(current) }
            }
          }
        }
      }
    }
    settle()
  }

  /** Opens the field and enters [text], which fits into it. */
  protected fun open(text: String) {
    start()
    openField()
    replace(text)
  }

  protected fun send(event: SettingsEvent) {
    compose.runOnIdle { checkNotNull(viewModel).onEvent(event) }
    settle()
  }

  /** The recognizer returns [text] for the field in focus. */
  protected fun dictate(text: String) {
    compose.runOnIdle {
      checkNotNull(viewModel).onDictate()
      dictation.publish(DictationState.Recognized(text))
    }
    settle()
  }

  protected fun select(range: TextRange) {
    field().performTextInputSelection(range)
    settle()
  }

  /** One change of the keyboard: a letter, or a paste as one piece. */
  protected fun type(text: String) {
    field().performTextInput(text)
    settle()
  }

  protected fun replace(text: String) {
    select(TextRange(0, shown().length))
    type("")
    type(text)
    assertEquals(brief(text), brief(shown()), "setup: the text of the field")
  }

  protected fun assertField(text: String, cursor: Int = text.length) {
    assertTexts(text)
    val selection = field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
    assertEquals(TextRange(cursor), selection, "the cursor")
  }

  /** Like [assertField] for a field that has not been touched yet. */
  protected fun assertTexts(text: String) {
    assertEquals(brief(text), brief(shown()), "the shown text")
    assertEquals(brief(text), brief(kept), "the text of the view model")
  }

  protected fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }

  private fun shown(): String =
    field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text

  private fun place(name: String, note: String?) =
    Place("gym", name, PlaceType.Gym, inventoryNote = note)

  /** Names long runs by their length, so a failure can be read. */
  private fun brief(text: String): String =
    text.replace(Regex("x{20,}")) { "<${it.value.length} x>" }
}

/** The rules for a field whose text comes from storage. */
abstract class StoredTextLimitRules(private val limit: Int = 2_000) : TextLimitRules(limit) {
  /** Puts [text] into storage, past every limit of the screen. */
  protected abstract fun storeText(text: String)

  @Test
  fun `a full stored text opens whole and a letter in its middle is rejected`() {
    storeText(full)
    start()
    openField()
    assertTexts(full)

    select(TextRange(5))
    type("M")

    assertField(full, cursor = 5)
  }

  @Test
  fun `a stored text over the limit is cut once and typing deletes nothing more`() {
    storeText("$full and more")
    start()
    openField()
    assertTexts(full)

    select(TextRange(5))
    type("M")

    assertField(full, cursor = 5)
  }

  @Test
  fun `a stored text over the limit ends with a whole character`() {
    storeText("first" + "x".repeat(limit - 10) + FAMILY)
    start()
    openField()

    assertTexts("first" + "x".repeat(limit - 10))
  }
}
