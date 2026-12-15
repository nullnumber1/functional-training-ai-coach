package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TextMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Integrity of the bundled Russian catalog layer (`catalog/i18n/ru.json` and `sources.json`, #407).
 * Decodes the production assets through [RussianCatalog] and enforces catalog coverage, source
 * attribution, license consistency, and absence of unicode markup.
 */
class BundledRussianCatalogTest {

  private val assets = File("src/main/assets")
  private val opener = AssetOpener { path -> File(assets, path).inputStream() }
  private val catalogExercises: List<Exercise> by lazy {
    CatalogSource.bundled(opener).flatMap(CatalogSource::load)
  }
  private val catalogById by lazy { catalogExercises.associateBy { it.id.value } }
  private val russianData: RussianData by lazy { RussianCatalog(opener).load() }

  @Test
  fun `bundled ru asset covers every catalog exercise with no extra ids`() {
    assertTrue(russianData.entries.isNotEmpty(), "Bundled ru.json is empty")
    assertEquals(catalogById.keys, russianData.entries.keys)
  }

  @Test
  fun `CrossFit machines keep their Latin names in Russian`() {
    val expectedNames =
      mapOf(
        "row_calories" to "Concept2 (калории)",
        "ski_erg_calories" to "SkiErg (калории)",
        "air_bike_calories" to "Echo Bike (калории)",
        "air_runner_run" to "Бег на Air Runner",
      )
    expectedNames.forEach { (id, name) ->
      assertEquals(name, russianData.entries.getValue(id).name, id)
    }

    val russianMachineWords =
      listOf(
        "ассолтбайк",
        "аэробайк",
        "велотренажёр",
        "лыжн",
        "гребн",
        "механической дорожк",
        "беговой тренажёр",
      )
    russianData.entries.forEach { (id, entry) ->
      (listOf(entry.name) + entry.instructions).forEach { text ->
        russianMachineWords.forEach { word ->
          assertTrue(
            !text.contains(word, ignoreCase = true),
            "$id still names a machine with '$word': $text",
          )
        }
      }
    }
  }

  @Test
  fun `the motorized treadmill and the air runner have distinct Russian names`() {
    val treadmillName = russianData.entries.getValue("Running_Treadmill").name
    val airRunnerName = russianData.entries.getValue("air_runner_run").name
    assertEquals("Бег на беговой дорожке", treadmillName)
    assertNotEquals(airRunnerName, treadmillName)

    val cardioIds =
      listOf("air_runner_run", "Running_Treadmill", "Rowing_Stationary", "row_calories")
    val names = cardioIds.map { it to russianData.entries.getValue(it).name }
    assertEquals(names.toMap().values.toSet().size, names.size, "Duplicated cardio names: $names")
  }

  @Test
  fun `every source in sources json has valid fields and unique title`() {
    assertTrue(russianData.sources.isNotEmpty(), "Bundled sources.json is empty")
    assertTrue(COMPOSED_SOURCE in russianData.sources, "Missing '$COMPOSED_SOURCE' source")

    val titles = russianData.sources.values.map { it.title }
    assertEquals(titles.size, titles.toSet().size, "Duplicate titles in sources.json")

    russianData.sources.forEach { (key, info) ->
      assertTrue(info.title.isNotBlank(), "Blank title for source $key")
      assertTrue(info.license.isNotBlank(), "Blank license for source $key")
      if (key != COMPOSED_SOURCE) {
        assertTrue(info.url.isNotBlank(), "Blank url for source $key")
      }
      assertNoForbiddenMarkup(info.title, "sources[$key].title")
    }
  }

  @Test
  fun `every entry references allowed sources and matches instructions with text mode`() {
    russianData.entries.forEach { (id, entry) ->
      assertTrue(entry.name.isNotBlank(), "Blank name for $id")
      assertNoForbiddenMarkup(entry.name, "$id.name")

      val source = assertNotNull(entry.source, "Missing source for $id")
      assertTrue(source.name in russianData.sources, "Unknown source.name '${source.name}' for $id")

      when (source.textMode) {
        RuTextMode.NONE -> {
          assertTrue(entry.instructions.isEmpty(), "Expected empty instructions for none entry $id")
          source.text?.let { textKey ->
            assertTrue(textKey in russianData.sources, "Unknown source.text '$textKey' for $id")
          }
        }
        RuTextMode.OFFICIAL,
        RuTextMode.CC_BY_SA -> {
          assertTrue(entry.instructions.isNotEmpty(), "Expected instructions for $id")
          entry.instructions.forEachIndexed { index, step ->
            assertTrue(step.isNotBlank(), "Blank step $index for $id")
            assertNoForbiddenMarkup(step, "$id.instructions[$index]")
          }
          val textKey = assertNotNull(source.text, "Missing source.text for $id")
          assertTrue(textKey in russianData.sources, "Unknown source.text '$textKey' for $id")
          assertEquals(
            source.name,
            textKey,
            "source.name must match source.text for local-steps entry $id",
          )
          val expectedLicense =
            if (source.textMode == RuTextMode.OFFICIAL) LICENSE_OFFICIAL else LICENSE_CC_BY_SA
          assertEquals(
            expectedLicense,
            russianData.sources.getValue(textKey).license,
            "License mismatch for $id",
          )
        }
      }
    }
  }

  @Test
  fun `exerciseText resolves official cc-by-sa and composed bundled entries`() {
    val thruster =
      exerciseText(
        catalogById.getValue("thruster"),
        russianData.entries["thruster"],
        russianData.sources,
        TextLanguage.RU,
      )
    assertEquals("Трастеры", thruster.nameLocal)
    assertEquals(TextLanguage.RU, thruster.stepsLanguage)
    assertEquals(TextMode.OFFICIAL, thruster.source?.mode)

    val plank =
      exerciseText(
        catalogById.getValue("plank"),
        russianData.entries["plank"],
        russianData.sources,
        TextLanguage.RU,
      )
    assertEquals("Планка", plank.nameLocal)
    assertEquals(TextLanguage.RU, plank.stepsLanguage)
    assertEquals(TextMode.CC_BY_SA, plank.source?.mode)

    val facePull =
      exerciseText(
        catalogById.getValue("Face_Pull"),
        russianData.entries["Face_Pull"],
        russianData.sources,
        TextLanguage.RU,
      )
    assertTrue(facePull.nameLocal.isNotBlank())
    assertEquals(TextLanguage.EN, facePull.stepsLanguage)
    assertNull(facePull.source)
  }

  private fun assertNoForbiddenMarkup(text: String, location: String) {
    assertTrue("..." !in text, "ASCII ellipsis in $location: $text")
    var i = 0
    while (i < text.length) {
      val cp = text.codePointAt(i)
      assertTrue(
        !isForbiddenCodePoint(cp),
        "Forbidden unicode markup U+${cp.toString(HEX_RADIX)} in $location: $text",
      )
      i += Character.charCount(cp)
    }
  }

  private fun isForbiddenCodePoint(cp: Int): Boolean =
    cp == MIDDLE_DOT ||
      cp == MULTIPLICATION_SIGN ||
      cp == BULLET ||
      cp == ELLIPSIS ||
      cp == MINUS_SIGN ||
      cp == PIPE_CHAR ||
      cp in ARROW_RANGE ||
      cp in GEOMETRIC_RANGE ||
      cp in MISC_RANGE ||
      cp in EMOJI_RANGE

  private companion object {
    const val COMPOSED_SOURCE = "composed"
    const val LICENSE_OFFICIAL = "official-document"
    const val LICENSE_CC_BY_SA = "CC BY-SA 4.0"
    const val HEX_RADIX = 16
    const val PIPE_CHAR = '|'.code
    const val MIDDLE_DOT = 0x00B7
    const val MULTIPLICATION_SIGN = 0x00D7
    const val BULLET = 0x2022
    const val ELLIPSIS = 0x2026
    const val MINUS_SIGN = 0x2212
    val ARROW_RANGE = 0x2190..0x21FF
    val GEOMETRIC_RANGE = 0x25A0..0x25FF
    val MISC_RANGE = 0x2600..0x27BF
    val EMOJI_RANGE = 0x1F300..0x1FAFF
  }
}
