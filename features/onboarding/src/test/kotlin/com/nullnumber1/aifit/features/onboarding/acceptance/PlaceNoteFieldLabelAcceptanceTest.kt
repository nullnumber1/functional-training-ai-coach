package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #701, part 3, in the place step of the onboarding: the label of the note is a
 * text above the field and still its name. The outline itself is checked by the goldens.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
abstract class PlaceNoteFieldLabelCases {
  @get:Rule val compose = createComposeRule()

  private val stage by lazy { PlaceNoteFieldStage(compose) }

  // Acceptance criterion 1.
  @Test
  fun `the label is above a filled field and clear of the equipment`() {
    stage.open(NOTE)

    stage.assertLabelAboveField()
  }

  @Test
  fun `an empty field has its label at the same place`() {
    stage.open(NOTE)
    val filled = stage.labelPlace()

    stage.replaceNote("")

    stage.assertLabelAboveField()
    assertEquals(filled, stage.labelPlace())
  }

  // Acceptance criterion 3.
  @Test
  fun `a screen reader says the label once for an empty field`() {
    stage.open("")

    stage.assertFieldNamedOnce()
  }

  @Test
  fun `a screen reader says the label once for a filled field`() {
    stage.open(NOTE)

    stage.assertFieldNamedOnce()
  }

  // Break scenario 5.
  @Test
  fun `the label stays in its place when the note is cleared and typed again`() {
    stage.open(NOTE)
    val before = stage.labelPlace()

    stage.clearNote()
    assertEquals(before, stage.labelPlace(), "after the note was cleared")
    stage.typeNote(NOTE)

    assertEquals(before, stage.labelPlace(), "after the note was typed again")
    stage.assertLabelAboveField()
  }

  private companion object {
    const val NOTE = "24 kg, 28 kg"
  }
}

@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class PlaceNoteFieldLabelAcceptanceTest : PlaceNoteFieldLabelCases()

@Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class PlaceNoteFieldLabelRussianLargeAcceptanceTest : PlaceNoteFieldLabelCases()

@Config(qualifiers = "ru-w320dp-h891dp-xxhdpi", fontScale = 2f)
class PlaceNoteFieldLabelRussianNarrowAcceptanceTest : PlaceNoteFieldLabelCases()
