package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ABOUT_LABEL = "Tell the coach about yourself: goals, experience, limits"

/** Acceptance tests of #702: the place note in onboarding, 300 characters. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitPlaceNoteAcceptanceTest : TextLimitRules(OnboardingStep.Places, limit = 300) {
  override val kept: String
    get() = state.form.places.single().inventoryNote

  override fun storeText(text: String) = store(note = text)

  override fun field(): SemanticsNodeInteraction =
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE)
}

/** Acceptance tests of #702: the name of a place in onboarding. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitPlaceNameAcceptanceTest : TextLimitRules(OnboardingStep.Places) {
  override val kept: String
    get() = state.form.places.single().name

  override fun storeText(text: String) = store(name = text)

  override fun field(): SemanticsNodeInteraction = compose.onNodeWithTag(PlaceEditorTags.NAME)
}

/** Acceptance tests of #702: the text about yourself. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitAboutAcceptanceTest : TextLimitRules(OnboardingStep.About) {
  override val kept: String
    get() = state.form.seed

  override fun storeText(text: String) = store(about = text)

  override fun field(): SemanticsNodeInteraction =
    compose.onNode(hasSetTextAction() and hasText(ABOUT_LABEL))

  @Test
  fun `dictation is cut at the end of the text before a whole character`() {
    open("first" + "x".repeat(1_985) + "ENDed")

    dictate("aa\uD83C\uDDEB\uD83C\uDDEE")

    assertTexts("first" + "x".repeat(1_985) + "ENDed aa")
  }
}

/** Acceptance tests of #702: the server address. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitBaseUrlAcceptanceTest : TextLimitRules(OnboardingStep.Coach) {
  override val kept: String
    get() = state.form.baseUrl

  override fun storeText(text: String) = store(baseUrl = text)

  override fun field(): SemanticsNodeInteraction =
    compose.onNode(hasSetTextAction() and hasText("Base URL"))

  override fun leaveAndReturn() {
    tap("Back")
    field().assertDoesNotExist()
    tap("Next")
  }
}

/** Acceptance tests of #702: the model. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitModelAcceptanceTest : TextLimitRules(OnboardingStep.Coach) {
  override val kept: String
    get() = state.form.model

  override fun storeText(text: String) = store(model = text)

  override fun field(): SemanticsNodeInteraction =
    compose.onNode(hasSetTextAction() and hasText("Model"))

  override fun leaveAndReturn() {
    tap("Back")
    field().assertDoesNotExist()
    tap("Next")
  }
}

/** Acceptance test of #702: the equipment search names a custom item. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitCustomItemAcceptanceTest : TextLimitScreen(OnboardingStep.Places) {
  @Test
  fun `the name of a custom item never ends with a part of a character`() {
    start()
    compose.onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT).performScrollTo().performClick()
    compose.waitForIdle()

    val search = compose.onNodeWithTag(PlaceEditorTags.SEARCH)
    search.performTextInput("x".repeat(1_998))
    search.performTextInput("\uD83C\uDDEB\uD83C\uDDEE")
    compose.waitForIdle()
    // The row is taller than the window: its action needs no visible center.
    compose
      .onNode(hasClickAction() and hasText("as custom item", substring = true))
      .performSemanticsAction(SemanticsActions.OnClick)
    compose.waitForIdle()

    val name = state.pool.mapNotNull { it.customName }.single()
    assertEquals(brief("x".repeat(1_998)), brief(name))
  }
}
