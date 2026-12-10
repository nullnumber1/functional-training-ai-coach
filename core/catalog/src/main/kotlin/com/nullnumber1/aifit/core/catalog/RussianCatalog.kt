package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TextMode
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

/** `text_mode` as written in `ru.json`; the UI never sees this raw form. */
@Serializable
enum class RuTextMode {
  @SerialName("official") OFFICIAL,
  @SerialName("cc-by-sa") CC_BY_SA,
  @SerialName("none") NONE,
}

@Serializable
data class RuSource(
  val name: String,
  val text: String? = null,
  @SerialName("text_mode") val textMode: RuTextMode,
)

@Serializable
data class RuEntry(
  val name: String,
  val instructions: List<String> = emptyList(),
  val source: RuSource? = null,
)

@Serializable
data class RuSourceInfo(
  val title: String,
  val url: String,
  val license: String,
)

/** Parsed content of both i18n assets. Empty maps mean "no Russian layer is bundled". */
data class RussianData(
  val entries: Map<String, RuEntry> = emptyMap(),
  val sources: Map<String, RuSourceInfo> = emptyMap(),
) {
  companion object {
    val EMPTY = RussianData()
  }
}

/**
 * Reads the optional Russian layer next to the English catalog. Both files go through the same
 * [AssetOpener] as `CatalogSource`: Android supplies AssetManager, tests supply plain files. A
 * missing file is not an error; a malformed one is, so a broken layer is never silently ignored.
 */
class RussianCatalog(
  private val assetOpener: AssetOpener,
  private val ruPath: String = RU_PATH,
  private val sourcesPath: String = SOURCES_PATH,
  private val json: Json = DEFAULT_JSON,
) {

  fun load(): RussianData =
    RussianData(
      entries = read(ruPath) { json.decodeFromStream<Map<String, RuEntry>>(it) },
      sources = loadSources(),
    )

  /** Only the source register, for the attribution screen. */
  fun loadSources(): Map<String, RuSourceInfo> =
    read(sourcesPath) { json.decodeFromStream<Map<String, RuSourceInfo>>(it) }

  private fun <T> read(path: String, decode: (InputStream) -> Map<String, T>): Map<String, T> =
    try {
      assetOpener.open(path).use(decode)
    } catch (_: FileNotFoundException) {
      emptyMap()
    } catch (e: SerializationException) {
      throw CatalogLoadException("Malformed catalog i18n asset: $path", e)
    } catch (e: IOException) {
      throw CatalogLoadException("Cannot read catalog i18n asset: $path", e)
    }

  companion object {
    const val RU_PATH = "catalog/i18n/ru.json"
    const val SOURCES_PATH = "catalog/i18n/sources.json"
    val DEFAULT_JSON = Json { ignoreUnknownKeys = true }
  }
}

/** The app language wins; an empty app locale list falls back to the system locale. */
fun appTextLanguage(appLocales: List<Locale>, system: Locale = Locale.getDefault()): TextLanguage =
  when ((appLocales.firstOrNull() ?: system).language.lowercase(Locale.ROOT)) {
    "ru" -> TextLanguage.RU
    else -> TextLanguage.EN
  }

/**
 * The single text resolution: a Russian name is a second, separate line in the UI, and Russian
 * steps are only used when the entry has a usable source mode. `none` keeps the English steps.
 */
fun exerciseText(
  exercise: Exercise?,
  entry: RuEntry?,
  sources: Map<String, RuSourceInfo>,
  language: TextLanguage,
): ExerciseText {
  val englishName = exercise?.name.orEmpty()
  if (language != TextLanguage.RU || entry == null) {
    return ExerciseText("", englishName, exercise?.instructions.orEmpty(), TextLanguage.EN)
  }
  val usesLocalSteps =
    entry.source != null &&
      entry.source.textMode != RuTextMode.NONE &&
      entry.instructions.isNotEmpty()
  val source =
    entry.source?.let { ru ->
      if (usesLocalSteps) {
        val info = sources[ru.name]
        Source(
          title = info?.title ?: ru.name,
          url = info?.url.orEmpty(),
          license = info?.license.orEmpty(),
          mode =
            when (ru.textMode) {
              RuTextMode.OFFICIAL -> TextMode.OFFICIAL
              RuTextMode.CC_BY_SA -> TextMode.CC_BY_SA
              RuTextMode.NONE -> TextMode.NONE
            },
        )
      } else null
    }
  return ExerciseText(
    nameLocal = entry.name,
    nameEnglish = englishName,
    steps = if (usesLocalSteps) entry.instructions else exercise?.instructions.orEmpty(),
    stepsLanguage = if (usesLocalSteps) TextLanguage.RU else TextLanguage.EN,
    source = source,
  )
}
