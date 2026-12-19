package com.nullnumber1.aifit.features.checkin

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.EntranceSemantics
import com.nullnumber1.aifit.core.ui.testing.contrastRatio
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.MAX_ENERGY
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.MIN_ENERGY
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinScreenTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `default gym place is localized in Russian`() {
    compose.setContent {
      AppTheme {
        CheckinScreen(
          state =
            CheckinUiState(
              places =
                listOf(Place(DefaultInventory.GYM_ID, DefaultInventory.GYM_NAME, PlaceType.Gym)),
              selectedPlaceId = DefaultInventory.GYM_ID,
            ),
          onMinutes = {},
          onEnergy = {},
          onToggleArea = {},
          onNote = {},
          onGenerate = {},
        )
      }
    }

    compose.onNodeWithText("Зал").assertIsDisplayed()
  }

  @Test
  fun `energy buttons announce the value and the total`() {
    compose.setContent { AppTheme { Surface { CheckinScreen() } } }

    for (level in MIN_ENERGY..MAX_ENERGY) {
      compose.onNodeWithContentDescription("Energy $level of $MAX_ENERGY").assertExists()
    }
  }

  @Test
  fun `note field shows the shared length limit`() {
    val note = "Rack is busy"
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = CheckinUiState(note = note),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
          )
        }
      }
    }

    val counter =
      ApplicationProvider.getApplicationContext<Context>()
        .resources
        .getQuantityString(R.plurals.checkin_note_length, note.length, note.length, 2_000)
    compose.onNodeWithText(counter).assertExists()
  }

  @Test fun `note island heading and field label are different in English`() = assertNoteIsland()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `note island heading and field label are different in Russian`() = assertNoteIsland()

  private fun assertNoteIsland() {
    val heading = label(R.string.checkin_note_section)
    val prompt = label(R.string.checkin_note_label)
    assertNotEquals("the note island heading repeats the field label", heading, prompt)
    assertTrue("the note island heading is empty", heading.isNotBlank())
    assertTrue("the note field label is empty", prompt.isNotBlank())

    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = CheckinUiState(),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
          )
        }
      }
    }

    compose.onNodeWithText(heading, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    // The prompt is the field's own label, so TalkBack reads the field with it.
    compose.onNode(hasSetTextAction()).performScrollTo().assert(hasText(prompt))
  }

  @Test
  fun `tapping the checked energy button clears the selection`() {
    val energies = mutableListOf<Int?>()
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = CheckinUiState(energy = 4),
            onMinutes = {},
            onEnergy = { energies.add(it) },
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
          )
        }
      }
    }

    compose.onNodeWithContentDescription("Energy 4 of $MAX_ENERGY").performClick()

    assertEquals(listOf<Int?>(null), energies)
  }

  @Test
  fun `the note field shows a dictation button that starts dictation`() {
    var dictations = 0
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = CheckinUiState(),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
            onDictate = { dictations++ },
            dictationButton = DictationButtonState.Idle,
          )
        }
      }
    }

    compose
      .onNodeWithContentDescription(
        label(com.nullnumber1.aifit.core.ui.R.string.dictation_button_start),
      )
      .assertHasClickAction()
      .performScrollTo()
      .performClick()

    assertEquals(1, dictations)
  }

  @Test
  @Config(fontScale = 2f)
  fun `double font keeps section headings and all chips within screen bounds`() {
    compose.setContent {
      AppTheme {
        CheckinScreen(
          state =
            CheckinUiState(
              minutes = CheckinUiState.LONG_MINUTES,
              energy = 4,
              soreAreas = BodyArea.entries.toSet(),
              note = "Rack is busy",
            ),
          onMinutes = {},
          onEnergy = {},
          onToggleArea = {},
          onNote = {},
          onGenerate = {},
        )
      }
    }

    compose
      .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), true)
      .assertCountEquals(HEADINGS)

    val screenWidth = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
    BodyArea.entries.forEach { area ->
      val bounds = compose.onNodeWithText(areaLabel(area)).fetchSemanticsNode().boundsInRoot
      assertTrue("${area.name} chip is clipped: $bounds", bounds.left >= 0f)
      assertTrue("${area.name} chip is clipped: $bounds", bounds.right <= screenWidth)
    }
    val generate =
      compose.onNodeWithText(label(R.string.checkin_generate)).fetchSemanticsNode().boundsInRoot
    assertTrue("generate button is clipped: $generate", generate.right <= screenWidth)
  }

  @Test
  @Config(fontScale = 2f)
  fun `partner chip at double font fits and keeps label contrast`() {
    var colors: ColorScheme? = null
    compose.setContent {
      AppTheme {
        colors = MaterialTheme.colorScheme
        CheckinScreen(
          state = CheckinUiState(withPartner = true),
          onMinutes = {},
          onEnergy = {},
          onToggleArea = {},
          onNote = {},
          onGenerate = {},
          onTogglePartner = {},
        )
      }
    }

    val chip =
      compose
        .onNodeWithText(label(R.string.checkin_partner_label))
        .performScrollTo()
        .assertIsDisplayed()
    val bounds = chip.fetchSemanticsNode().boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "partner chip is clipped: $bounds",
      bounds.left >= 0f && bounds.right <= screen.width.toFloat(),
    )
    assertTrue(
      "partner chip is clipped vertically: $bounds",
      bounds.top >= 0f && bounds.bottom <= screen.height.toFloat(),
    )

    val scheme = checkNotNull(colors)
    assertTrue(
      "unselected label contrast is too low",
      contrastRatio(scheme.onSurface, scheme.surfaceContainer) >= 4.5,
    )
    assertTrue(
      "selected label contrast is too low",
      contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5,
    )
  }

  @Test
  fun `five islands enter once and settle without replaying on state changes`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    var energy by mutableStateOf<Int?>(null)
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = CheckinUiState(energy = energy),
            onMinutes = {},
            onEnergy = { energy = it },
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()

    val initial = entranceAlphas()
    assertEquals(5, initial.size)
    assertEquals(0f, initial[1])
    assertEquals(0f, initial[2])
    assertEquals(0f, initial[3])
    assertEquals(0f, initial[4])

    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.waitForIdle()
    assertTrue("islands did not settle: ${entranceAlphas()}", entranceAlphas().all { it == 1f })

    energy = 4
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
    assertTrue("entrance replayed: ${entranceAlphas()}", entranceAlphas().all { it == 1f })
  }

  @Test
  fun `disabled system motion shows every island immediately`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    compose.mainClock.autoAdvance = false
    compose.setContent { AppTheme { Surface { CheckinScreen() } } }
    compose.waitForIdle()

    val alphas = entranceAlphas()
    assertEquals(5, alphas.size)
    assertTrue("instant branch was skipped: $alphas", alphas.all { it == 1f })
  }

  /** Compose itself keeps the focused field visible when the IME shrinks the scroll viewport. */
  @Test
  fun `the note field and the generate button stay above an opened keyboard`() {
    val ime = mutableStateOf(0)
    compose.setContent {
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(
            WindowInsetsCompat.Type.ime(),
            Insets.of(0, 0, 0, ime.value),
          )
          .build()
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme {
          CheckinScreen(
            state = CheckinUiState(note = "Rack is busy"),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
          )
        }
      }
    }
    val keyboardPx = with(compose.density) { KEYBOARD_DP.dp.toPx() }.toInt()
    val screenHeight = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.height
    val keyboardTop = screenHeight.toFloat() - keyboardPx
    val noteField = compose.onNode(hasSetTextAction()).performScrollTo()
    val noteBounds = noteField.fetchSemanticsNode().boundsInRoot
    assertTrue(
      "the test needs a note field below the future keyboard top: $noteBounds",
      noteBounds.bottom > keyboardTop,
    )
    noteField.performTextInput("x")
    compose.runOnIdle { ime.value = keyboardPx }
    repeat(FRAMES_TO_SETTLE) { compose.mainClock.advanceTimeByFrame() }
    compose.waitForIdle()

    val note = noteField.fetchSemanticsNode().boundsInRoot
    val generate =
      compose.onNodeWithText(label(R.string.checkin_generate)).fetchSemanticsNode().boundsInRoot
    assertTrue(
      "note was not brought into view: $note",
      note.width > 0f && note.height > 0f && note.top > 0f,
    )
    assertTrue("note is clipped: $note", note.top >= 0f && note.bottom <= keyboardTop)
    assertTrue(
      "generate button is clipped: $generate",
      generate.top >= 0f && generate.bottom <= keyboardTop,
    )
    assertTrue("note $note and button $generate overlap", note.bottom <= generate.top)
  }

  private fun entranceAlphas(): List<Float> {
    val values = mutableListOf<Float>()
    fun visit(node: SemanticsNode) {
      if (EntranceSemantics.Alpha in node.config) values += node.config[EntranceSemantics.Alpha]
      node.children.forEach { visit(it) }
    }
    visit(compose.onRoot().fetchSemanticsNode())
    return values
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun areaLabel(area: BodyArea): String =
    label(
      when (area) {
        BodyArea.Shoulders -> R.string.checkin_area_shoulders
        BodyArea.Elbows -> R.string.checkin_area_elbows
        BodyArea.Wrists -> R.string.checkin_area_wrists
        BodyArea.UpperBack -> R.string.checkin_area_upper_back
        BodyArea.LowerBack -> R.string.checkin_area_lower_back
        BodyArea.Hips -> R.string.checkin_area_hips
        BodyArea.Knees -> R.string.checkin_area_knees
        BodyArea.Ankles -> R.string.checkin_area_ankles
        BodyArea.Neck -> R.string.checkin_area_neck
      },
    )

  private companion object {
    /** Screen title plus the five section headers shown without a place or carried items. */
    const val HEADINGS = 6
    const val SETTLE_MS = 2_000L
    const val KEYBOARD_DP = 320
    const val FRAMES_TO_SETTLE = 30
  }
}
