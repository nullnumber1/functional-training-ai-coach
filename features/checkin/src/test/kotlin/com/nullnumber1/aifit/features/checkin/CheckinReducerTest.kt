package com.nullnumber1.aifit.features.checkin

import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.features.checkin.CheckinReducer.Event
import com.nullnumber1.aifit.features.checkin.CheckinReducer.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CheckinReducerTest {

  @Test
  fun `default state has no selection and cannot generate`() {
    val state = CheckinUiState()

    assertEquals(null, state.minutes)
    assertEquals(null, state.energy)
    assertEquals(emptySet<BodyArea>(), state.soreAreas)
    assertEquals("", state.note)
    assertFalse(state.canGenerate)
  }

  @Test
  fun `selecting a duration enables generation`() {
    val state = reduce(CheckinUiState(), Event.MinutesSelected(40))

    assertEquals(40, state.minutes)
    assertTrue(state.canGenerate)
  }

  @Test
  fun `duration can be switched between 40 and 60`() {
    val first = reduce(CheckinUiState(), Event.MinutesSelected(40))

    val second = reduce(first, Event.MinutesSelected(60))

    assertEquals(60, second.minutes)
    assertTrue(second.canGenerate)
    assertEquals(40, first.minutes)
  }

  @Test
  fun `invalid duration is ignored`() {
    val state = reduce(CheckinUiState(), Event.MinutesSelected(45))

    assertEquals(null, state.minutes)
    assertFalse(state.canGenerate)
  }

  @Test
  fun `energy is optional and validated`() {
    val selected = reduce(CheckinUiState(), Event.EnergySelected(5))
    assertEquals(5, selected.energy)

    val tooHigh = reduce(selected, Event.EnergySelected(6))
    assertEquals(5, tooHigh.energy)

    val tooLow = reduce(CheckinUiState(), Event.EnergySelected(0))
    assertEquals(null, tooLow.energy)
  }

  @Test
  fun `tapping the selected energy clears it`() {
    val selected = reduce(CheckinUiState(), Event.EnergySelected(4))

    val cleared = reduce(selected, Event.EnergySelected(null))

    assertEquals(4, selected.energy)
    assertEquals(null, cleared.energy)
  }

  @Test
  fun `clearing an already empty energy leaves the state unchanged`() {
    val state = CheckinUiState()

    assertSame(state, reduce(state, Event.EnergySelected(null)))
  }

  @Test
  fun `sore area toggles on and off independently`() {
    val withBack = reduce(CheckinUiState(), Event.AreaToggled(BodyArea.LowerBack))
    val withTwo = reduce(withBack, Event.AreaToggled(BodyArea.Neck))

    assertEquals(setOf(BodyArea.LowerBack), withBack.soreAreas)
    assertEquals(setOf(BodyArea.LowerBack, BodyArea.Neck), withTwo.soreAreas)

    val withoutBack = reduce(withTwo, Event.AreaToggled(BodyArea.LowerBack))
    assertEquals(setOf(BodyArea.Neck), withoutBack.soreAreas)
  }

  @Test
  fun `note can be typed and cleared`() {
    val typed = reduce(CheckinUiState(), Event.NoteChanged("rack is busy"))
    assertEquals("rack is busy", typed.note)

    val cleared = reduce(typed, Event.NoteChanged(""))
    assertEquals("", cleared.note)
  }

  @Test
  fun `note is cut at the shared free text limit`() {
    val typed = reduce(CheckinUiState(), Event.NoteChanged("x".repeat(2_001)))

    assertEquals(2_000, typed.note.length)
    assertEquals("x".repeat(2_000), typed.note)
  }

  @Test
  fun `generate does not change the state`() {
    val state = reduce(CheckinUiState(), Event.MinutesSelected(60))

    assertSame(state, reduce(state, Event.Generate))
  }
}
