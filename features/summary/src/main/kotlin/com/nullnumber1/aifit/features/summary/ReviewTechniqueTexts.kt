package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.resolveExerciseId
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.sheetTarget
import com.nullnumber1.aifit.core.ui.technique.techniqueContent
import kotlinx.coroutines.CancellationException

/**
 * Catalog text of the review in one app language: techniques by exercise id and the display names
 * of the same snapshot for an exercise without a technique entry.
 */
internal data class ReviewTechniqueTexts(
  val names: Map<String, String> = emptyMap(),
  val techniques: Map<String, TechniqueContent> = emptyMap(),
) {
  /**
   * Replaces the technique of each catalog row by its exercise id. A proposed exercise keeps its
   * model-given name, and a row without a catalog technique falls back to the current name.
   */
  fun applyTo(debrief: DebriefUiState?): DebriefUiState? =
    when (debrief) {
      is DebriefUiState.Review ->
        debrief.copy(
          rows =
            debrief.rows.map { row ->
              val exerciseId = (row.title as? ReviewTitle.Catalog)?.exerciseId ?: return@map row
              row.copy(technique = techniqueFor(exerciseId))
            },
        )
      else -> debrief
    }

  /**
   * The exercises of every plan block for its sheet (#627). An id stored before a catalog merge
   * opens the kept exercise; an id outside the catalog has no name, and the sheet shows its own
   * generic label.
   */
  fun blockSheets(blocks: List<Block>): List<BlockSheetTarget> = blocks.map { block ->
    block.sheetTarget { item ->
      item.exerciseId?.let { techniqueFor(resolveExerciseId(it)) ?: techniqueFor(it) }
        ?: techniqueContent(null, item.newExercise?.name.orEmpty())
    }
  }

  private fun techniqueFor(exerciseId: String): TechniqueContent? =
    techniques[exerciseId]
      ?: names[exerciseId]?.let { TechniqueContent(it, emptyList(), emptyList()) }
}

/** Catalog text the debrief needs: both languages for titles, one language for techniques. */
internal data class DebriefCatalogTexts(
  val reviewNames: Map<String, ExerciseText>,
  val technique: ReviewTechniqueTexts = ReviewTechniqueTexts(),
  /** True when both reads behind [technique] succeeded, so its language can be marked applied. */
  val techniqueComplete: Boolean = false,
)

/**
 * Reads the catalog once for the debrief. One failed read must not discard the others: titles,
 * technique names and exercises resolve separately. [DebriefCatalogTexts.techniqueComplete] says
 * whether the technique snapshot is complete, so a partial one is not recorded as applied.
 */
internal suspend fun CatalogRepository.debriefCatalogTexts(
  language: TextLanguage,
): DebriefCatalogTexts {
  val appTexts = readCatalogText { texts(language) }
  val exercises = readCatalogText { all() }
  return DebriefCatalogTexts(
    reviewNames = readCatalogText { texts(TextLanguage.RU) }.orEmpty(),
    technique = reviewTexts(appTexts.orEmpty(), exercises.orEmpty()),
    techniqueComplete = appTexts != null && exercises != null,
  )
}

/**
 * Reads [language] for the review. Null when either catalog read fails, so the caller keeps the
 * previous text instead of replacing it with an empty snapshot.
 */
internal suspend fun CatalogRepository.reviewTechniqueTexts(
  language: TextLanguage,
): ReviewTechniqueTexts? {
  val appTexts = readCatalogText { texts(language) }
  val exercises = readCatalogText { all() }
  return if (appTexts == null || exercises == null) null else reviewTexts(appTexts, exercises)
}

/** The one mapping of catalog text to review text, shared by both readers. */
private fun reviewTexts(
  appTexts: Map<String, ExerciseText>,
  exercises: List<Exercise>,
): ReviewTechniqueTexts =
  ReviewTechniqueTexts(
    names = appTexts.mapValues { (_, text) -> text.nameLocal.ifBlank { text.nameEnglish } },
    techniques =
      exercises.associate {
        it.id.value to techniqueContent(it, it.name, appTexts[it.id.value])
      },
  )

private suspend fun <T> readCatalogText(read: suspend () -> T): T? =
  try {
    read()
  } catch (cancellation: CancellationException) {
    throw cancellation
  } catch (_: Exception) {
    null
  }
