package com.nullnumber1.aifit.core.ui.technique

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.resolveExerciseId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * The text a technique sheet shows for one position: a name, an optional English second line, image
 * paths, ordered steps and the source of local steps. Every feature that shows an exercise resolves
 * it here, so the app-language layer (#381, #382) has exactly one place to localize the name and
 * the steps. Images stay language-independent and keep this order: images, dose, steps, note.
 */
data class TechniqueContent(
  val name: String,
  val images: List<String>,
  val instructions: List<String>,
  val nameEnglish: String? = null,
  val source: Source? = null,
)

/** What an open technique sheet shows. Held by the host until it is dismissed. */
data class TechniqueSheetTarget(
  val content: TechniqueContent,
  val doseText: String? = null,
  val note: String? = null,
  val onEdit: (() -> Unit)? = null,
)

/**
 * Resolves one catalog entry for a position. A position without a catalog entry (a NewExercise or
 * an unknown id) still opens a sheet, showing the plan's name and no steps or images.
 */
fun techniqueContent(
  exercise: Exercise?,
  fallbackName: String,
  text: ExerciseText? = null,
): TechniqueContent {
  if (exercise == null) return TechniqueContent(fallbackName, emptyList(), emptyList())
  val resolved = text ?: ExerciseText("", exercise.name, exercise.instructions, TextLanguage.EN)
  val local = resolved.nameLocal
  return TechniqueContent(
    name = local.ifEmpty { resolved.nameEnglish.ifEmpty { exercise.name } },
    nameEnglish = if (local.isEmpty()) null else resolved.nameEnglish.takeIf { it.isNotEmpty() },
    images = exercise.images,
    // A repository with no i18n data still returns an ExerciseText with empty steps: the English
    // catalog entry remains the source of truth for those steps.
    instructions = resolved.steps.ifEmpty { exercise.instructions },
    source = resolved.source,
  )
}

/**
 * Technique of one exercise id with the display name the caller already shows. A draft, a picker
 * option and a chart chip all have an id and a name rather than a plan [Item], so they resolve
 * through this one entry point instead of building a synthetic item. Null when the catalog cannot
 * be read: the sheet simply does not open, and cancellation keeps its meaning to the coroutine.
 */
suspend fun CatalogRepository.techniqueContentFor(
  exerciseId: String?,
  displayName: String,
): TechniqueContent? {
  val exercises =
    runCatching { observeAll().first() }
      .onFailure { if (it is CancellationException) throw it }
      .getOrNull() ?: return null
  val id = exerciseId?.let(::resolveExerciseId)
  val text = id?.let { value ->
    runCatching { text(value) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
  }
  return techniqueContent(
    id?.let { value -> exercises.firstOrNull { it.id.value == value } },
    displayName,
    text,
  )
}

/**
 * Technique of one plan position, read through the catalog wherever a feature opens a sheet. Null
 * when the catalog cannot be read, as in [techniqueContentFor].
 */
suspend fun CatalogRepository.techniqueOf(source: Item): TechniqueContent? =
  techniqueContentFor(
    source.exerciseId,
    source.newExercise?.name ?: source.exerciseId?.let(::resolveExerciseId).orEmpty(),
  )
