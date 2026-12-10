package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TextMode
import java.io.File
import java.io.FileNotFoundException
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.serialization.SerializationException

class RussianCatalogTest {

  private val fixtures = File("src/test/resources/catalog/i18n")

  private fun catalog(): RussianCatalog =
    RussianCatalog(
      AssetOpener { path -> File(fixtures, File(path).name).inputStream() },
    )

  private fun exercise(): Exercise =
    Exercise(
      id = ExerciseId("thruster"),
      name = "Thruster",
      pattern = MovementPattern.Squat,
      equipment = listOf(Equipment.Barbell),
      primaryMuscles = emptyList(),
      instructions = listOf("English one.", "English two."),
    )

  @Test
  fun `official entry supplies Russian name steps and source`() {
    val data = catalog().load()
    val text = exerciseText(exercise(), data.entries["thruster"], data.sources, TextLanguage.RU)

    assertEquals("Трастеры", text.nameLocal)
    assertEquals("Thruster", text.nameEnglish)
    assertEquals(listOf("Взять штангу на грудь.", "Выжать до полного выпрямления."), text.steps)
    assertEquals(TextLanguage.RU, text.stepsLanguage)
    assertEquals("Правила функционального многоборья", text.source?.title)
    assertEquals("https://example.invalid/fm-2019", text.source?.url)
    assertEquals(TextMode.OFFICIAL, text.source?.mode)
  }

  @Test
  fun `none entry keeps Russian name but uses English steps without attribution`() {
    val data = catalog().load()
    val english = exercise().copy(id = ExerciseId("air_squat"), name = "Air squat")
    val text = exerciseText(english, data.entries["air_squat"], data.sources, TextLanguage.RU)

    assertEquals("Приседания без отягощения", text.nameLocal)
    assertEquals("Air squat", text.nameEnglish)
    assertEquals(english.instructions, text.steps)
    assertEquals(TextLanguage.EN, text.stepsLanguage)
    assertNull(text.source)
  }

  @Test
  fun `id without an entry is all English`() {
    val data = catalog().load()
    val text = exerciseText(exercise(), data.entries["missing"], data.sources, TextLanguage.RU)

    assertEquals("", text.nameLocal)
    assertEquals("Thruster", text.nameEnglish)
    assertEquals(exercise().instructions, text.steps)
    assertEquals(TextLanguage.EN, text.stepsLanguage)
    assertNull(text.source)
  }

  @Test
  fun `English language ignores the i18n layer`() {
    val data = catalog().load()
    val text = exerciseText(exercise(), data.entries["thruster"], data.sources, TextLanguage.EN)

    assertEquals("", text.nameLocal)
    assertEquals(exercise().instructions, text.steps)
    assertEquals(TextLanguage.EN, text.stepsLanguage)
    assertNull(text.source)
  }

  @Test
  fun `cc-by-sa entry carries its license`() {
    val data = catalog().load()
    val text = exerciseText(exercise(), data.entries["wiki_entry"], data.sources, TextLanguage.RU)
    assertEquals(TextMode.CC_BY_SA, text.source?.mode)
    assertEquals("CC BY-SA 4.0", text.source?.license)
  }

  @Test
  fun `local steps without a source keep the English instructions`() {
    val json = """{"thruster": {"name": "Трастеры", "instructions": ["Шаг."]}}"""
    val data =
      RussianCatalog(
          AssetOpener { path ->
            (if (path == RussianCatalog.RU_PATH) json else "{}").byteInputStream()
          },
        )
        .load()
    val text = exerciseText(exercise(), data.entries["thruster"], data.sources, TextLanguage.RU)

    assertEquals("Трастеры", text.nameLocal)
    assertEquals(exercise().instructions, text.steps)
    assertEquals(TextLanguage.EN, text.stepsLanguage)
    assertNull(text.source)
  }

  @Test
  fun `malformed JSON names the asset and keeps the parse cause`() {
    val opener = AssetOpener { """{"thruster": {"name": """"".byteInputStream() }
    val error = assertFailsWith<CatalogLoadException> { RussianCatalog(opener).load() }
    assertEquals(true, error.cause is SerializationException)
    assertEquals(true, RussianCatalog.RU_PATH in error.message.orEmpty())
  }

  @Test
  fun `missing files mean no i18n layer`() {
    val missing = RussianCatalog(AssetOpener { throw FileNotFoundException("absent") }).load()
    assertEquals(emptyMap(), missing.entries)
    assertEquals(emptyMap(), missing.sources)
  }

  @Test
  fun `app locale wins and an empty list falls back to the system locale`() {
    assertEquals(
      TextLanguage.RU,
      appTextLanguage(listOf(Locale.forLanguageTag("ru")), Locale.ENGLISH),
    )
    assertEquals(
      TextLanguage.EN,
      appTextLanguage(listOf(Locale.forLanguageTag("en")), Locale.forLanguageTag("ru")),
    )
    assertEquals(TextLanguage.EN, appTextLanguage(emptyList(), Locale.ENGLISH))
    assertEquals(TextLanguage.RU, appTextLanguage(emptyList(), Locale.forLanguageTag("ru")))
  }

  @Test
  fun `search keys ignore case and the yo letter`() {
    assertEquals(searchKey("Трастеры"), searchKey("трастеры"))
    assertEquals(searchKey("Ёжик"), searchKey("ежик"))
  }
}
