package com.nullnumber1.aifit.features.catalog.acceptance

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import java.nio.charset.Charset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** #712: the search text and the filters of the exercise list outlive the process. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1600dp-xhdpi")
class CatalogFilterRestoreAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val app by lazy { CatalogProcess(compose) }

  @Before
  fun openList() {
    app.open()
    assertEquals(EVERY_EXERCISE, app.names(), "setup: the whole list is shown")
  }

  @Test
  fun `the search text and its results are restored`() {
    type("squat")

    app.kill()

    assertShown("squat", 0, BACK_SQUAT, GOBLET_SQUAT)
  }

  @Test
  fun `the selected filters are restored`() {
    selectThreeFilters()

    app.kill()

    assertThreeFilters()
  }

  @Test
  fun `cleared filters do not come back`() {
    type("squat")
    app.tap(app.chip(MovementPattern.Squat, 2))
    app.clearFilters()

    app.kill()

    assertShown("", 0, *EVERY_EXERCISE.toTypedArray())
  }

  @Test
  fun `restored filters that are cleared do not come back`() {
    type("squat")
    app.tap(app.chip(MovementPattern.Squat, 2))
    app.kill()
    assertShown("squat", 1, BACK_SQUAT, GOBLET_SQUAT)

    app.clearFilters()
    app.kill()

    assertShown("", 0, *EVERY_EXERCISE.toTypedArray())
  }

  @Test
  fun `a letter typed after the restoration continues the text`() {
    type("squa")
    app.kill()
    val end = app.fieldText().orEmpty().length

    app.field().performSemanticsAction(SemanticsActions.SetSelection) { it(end, end, false) }
    app.field().performTextInput("t")
    compose.waitForIdle()

    assertShown("squat", 0, BACK_SQUAT, GOBLET_SQUAT)
  }

  @Test
  fun `the whole list never appears during the restoration`() {
    type("ring")
    app.prepareRestart()
    compose.mainClock.autoAdvance = false

    app.show()
    val seen = mutableSetOf<String>()
    repeat(FRAMES) {
      compose.mainClock.advanceTimeByFrame()
      seen += app.names()
    }

    assertEquals(setOf(RING_DIP), seen)
  }

  @Test
  fun `an unknown saved name is ignored and the known ones are restored`() {
    app.tap(app.chip(MovementPattern.Squat, 2))
    app.tap(app.chip(MovementPattern.Carry, 1))
    app.tap(app.chip(Equipment.Bodyweight, 1))
    assertShown("", 3, BEAR_CRAWL)

    app.kill { saved -> saved.rename("Squat", "Squaz") }

    assertShown("", 2, BEAR_CRAWL)
    app.chip(MovementPattern.Squat, 2).assertIsNotSelected()
    app.chip(MovementPattern.Carry, 1).assertIsSelected()
    app.chip(Equipment.Bodyweight, 1).assertIsSelected()
  }

  @Test
  fun `a rotation keeps the text and the filters`() {
    type("squat")
    selectThreeFilters()

    app.rotate()

    assertThreeFilters("squat")
  }

  @Test
  fun `a long text is cut only in the saved state`() {
    val long = "x".repeat(LIMIT + 5)
    type(long)
    assertEquals(long, app.fieldText(), "the text on the screen is not cut")

    var saved = ByteArray(0)
    app.kill { bytes -> bytes.also { saved = it } }

    assertEquals("x".repeat(LIMIT), app.fieldText())
    assertFalse(saved.holds("x".repeat(LIMIT + 1)), "the saved text is longer than the limit")
  }

  @Test
  fun `an opened exercise keeps the text and the filters`() {
    type("squat")
    selectThreeFilters()

    app.openCard()
    app.closeCard()

    assertThreeFilters("squat")
  }

  @Test
  fun `an older saved text does not replace a newer one`() {
    type("squat")
    app.kill()
    assertShown("squat", 0, BACK_SQUAT, GOBLET_SQUAT)

    app.field().performTextReplacement("ring")
    app.openCard()
    app.closeCard()
    assertShown("ring", 0, RING_DIP)

    app.rotate()
    assertShown("ring", 0, RING_DIP)
    app.kill()
    assertShown("ring", 0, RING_DIP)
  }

  @Test
  fun `the list under an exercise card is restored`() {
    type("squat")
    selectThreeFilters()
    app.openCard()

    app.kill()
    app.closeCard()

    assertThreeFilters("squat")
  }

  @Test
  fun `the list under an exercise card is restored after two restarts`() {
    type("squat")
    app.openCard()

    app.kill()
    app.kill()
    app.closeCard()

    assertShown("squat", 0, BACK_SQUAT, GOBLET_SQUAT)
  }

  @Test
  fun `two quick taps leave a chip as it was`() {
    app.tap(app.chip(Equipment.Barbell, 1))
    app.tapTwice(app.chip(MovementPattern.Squat, 2))
    assertShown("", 1, BACK_SQUAT)

    app.kill()

    assertShown("", 1, BACK_SQUAT)
    app.tapTwice(app.chip(Equipment.Barbell, 1))
    app.chip(MovementPattern.Squat, 2).assertIsNotSelected()
    app.chip(Equipment.Barbell, 1).assertIsSelected()
  }

  @Test
  fun `a retry after a failed read shows the restored text and filters`() {
    type("squat")
    selectThreeFilters()
    app.failToRead(true)
    app.kill()

    app.failToRead(false)
    app.retry()

    assertThreeFilters("squat")
  }

  @Test
  fun `a restart during a failed read loses nothing`() {
    type("squat")
    selectThreeFilters()
    app.failToRead(true)
    app.kill()

    app.failToRead(false)
    app.kill()

    assertThreeFilters("squat")
  }

  private fun type(text: String) {
    app.field().performTextInput(text)
    compose.waitForIdle()
    assertEquals(text, app.fieldText(), "setup: the text is typed")
  }

  private fun selectThreeFilters() {
    app.tap(app.chip(MovementPattern.Squat, 2))
    app.tap(app.chip(MovementPattern.PushVertical, 1))
    app.tap(app.chip(Equipment.Barbell, 1))
    assertEquals(app.filtersDescription(3), app.filtersDescription(), "setup: three filters")
  }

  private fun assertThreeFilters(text: String = "") {
    assertShown(text, 3, BACK_SQUAT)
    app.chip(MovementPattern.Squat, 2).assertIsSelected()
    app.chip(MovementPattern.PushVertical, 1).assertIsSelected()
    app.chip(Equipment.Barbell, 1).assertIsSelected()
    app.chip(Equipment.Dumbbell, 1).assertIsNotSelected()
  }

  private fun assertShown(text: String, filters: Int, vararg names: String) {
    compose.waitForIdle()
    assertEquals(text, app.fieldText())
    assertEquals(app.filtersDescription(filters), app.filtersDescription())
    assertEquals(names.toList(), app.names())
  }

  /** Renames a saved value whatever its place in the saved state is; both names have one size. */
  private fun ByteArray.rename(old: String, new: String): ByteArray {
    assertTrue(holds(old), "the filters are not saved by name")
    return ENCODINGS.fold(this) { bytes, encoding ->
      // Latin-1 maps every byte to one character, so the other bytes stay as they are.
      String(bytes, Charsets.ISO_8859_1)
        .replace(old.bytesIn(encoding), new.bytesIn(encoding))
        .toByteArray(Charsets.ISO_8859_1)
    }
  }

  private fun ByteArray.holds(text: String): Boolean {
    val bytes = String(this, Charsets.ISO_8859_1)
    return ENCODINGS.any { text.bytesIn(it) in bytes }
  }

  private fun String.bytesIn(encoding: Charset) = String(toByteArray(encoding), Charsets.ISO_8859_1)

  private companion object {
    const val FRAMES = 60
    const val LIMIT = 2_000
    val ENCODINGS = listOf(Charsets.UTF_16LE, Charsets.UTF_8)
  }
}
