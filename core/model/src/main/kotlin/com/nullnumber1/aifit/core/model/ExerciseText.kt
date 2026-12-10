package com.nullnumber1.aifit.core.model

/** Language of visible catalog text. The app language decide; the AI prompt stays English. */
enum class TextLanguage {
  RU,
  EN,
}

/** Where a translated step came from, as recorded in the i18n layer. */
enum class TextMode {
  OFFICIAL,
  CC_BY_SA,
  NONE,
}

/** One entry of `catalog/i18n/sources.json`, also shown on the Sources screen. */
data class Source(
  val title: String,
  val url: String,
  val license: String,
  val mode: TextMode = TextMode.NONE,
)

/**
 * Everything the UI needs to show one exercise, resolved in one place from the catalog and its
 * optional i18n layer. [nameLocal] is empty when there is no translation for the app language;
 * [stepsLanguage] says which language [steps] are in, so attribution is only shown for local steps.
 */
data class ExerciseText(
  val nameLocal: String,
  val nameEnglish: String,
  val steps: List<String>,
  val stepsLanguage: TextLanguage,
  val source: Source? = null,
)
