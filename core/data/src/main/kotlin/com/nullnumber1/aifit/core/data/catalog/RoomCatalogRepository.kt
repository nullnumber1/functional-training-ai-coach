package com.nullnumber1.aifit.core.data.catalog

import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.catalog.RussianCatalog
import com.nullnumber1.aifit.core.catalog.RussianData
import com.nullnumber1.aifit.core.catalog.appTextLanguage
import com.nullnumber1.aifit.core.catalog.exerciseText
import com.nullnumber1.aifit.core.data.db.CatalogDao
import com.nullnumber1.aifit.core.data.db.CustomExerciseEntity
import com.nullnumber1.aifit.core.data.settings.AppLocaleSource
import com.nullnumber1.aifit.core.data.settings.NoAppLocales
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MERGED_EXERCISE_IDS
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.resolveExerciseId
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reads bundled assets once on [io] and keeps them next to the Room-backed custom exercises.
 * [clock] supplies `created_at`, so imports can be tested with a fixed time.
 */
class RoomCatalogRepository(
  private val sources: List<CatalogSource>,
  private val dao: CatalogDao,
  private val io: CoroutineDispatcher,
  private val clock: Clock = Clock.System,
  private val i18n: RussianCatalog? = null,
  private val appLocales: AppLocaleSource = NoAppLocales,
) : CatalogRepository {

  private val assetMutex = Mutex()
  private val writeMutex = Mutex()
  private val i18nMutex = Mutex()
  private var cachedAssets: List<Exercise>? = null
  private var cachedI18n: RussianData? = null

  override fun observeAll(): Flow<List<Exercise>> =
    dao.observeCustom().map { rows -> merge(assets(), rows.map(::toExercise)) }

  override suspend fun all(): List<Exercise> = merge(assets(), custom())

  override suspend fun custom(): List<Exercise> = dao.custom().map(::toExercise)

  /** The resolved locales change synchronously, including on a return to System. */
  override fun language(): TextLanguage =
    appTextLanguage(appLocales.resolvedLocales.value, Locale.getDefault())

  override fun observeLanguage(): Flow<TextLanguage> =
    appLocales.resolvedLocales
      .map { appTextLanguage(it, Locale.getDefault()) }
      .distinctUntilChanged()

  override suspend fun text(id: String, language: TextLanguage): ExerciseText {
    val current = resolveExerciseId(id)
    val data = i18nData()
    return exerciseText(
      all().firstOrNull { it.id.value == current },
      data.entries[current],
      data.sources,
      language,
    )
  }

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> {
    val data = i18nData()
    val current =
      all().associate { exercise ->
        exercise.id.value to
          exerciseText(exercise, data.entries[exercise.id.value], data.sources, language)
      }
    // Merged ids resolve to the kept entry's text, so old history rows show the current name.
    return current + MERGED_EXERCISE_IDS.mapNotNull { (old, id) -> current[id]?.let { old to it } }
  }

  /**
   * A missing layer is empty; a malformed one is reported by the loader test and falls back to the
   * English catalog here so a broken asset cannot take the app down.
   */
  private suspend fun i18nData(): RussianData = i18nMutex.withLock {
    cachedI18n?.let {
      return@withLock it
    }
    val result = runCatching {
      withContext(io) { i18n?.load() }
    }
    // runCatching catches Throwable: cancellation must keep its meaning and never poison the
    // singleton's cache with an English-only layer.
    .onFailure { if (it is CancellationException) throw it }
    val loaded = result.getOrNull() ?: RussianData.EMPTY
    // A transient read failure is not a successful load: the next reader may try again.
    if (result.isSuccess) cachedI18n = loaded
    loaded
  }

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId = writeMutex.withLock {
    val taken = assets().map { it.id.value }.toSet() + dao.ids()
    val id = CustomExerciseIds.unique(newExercise.name, taken)
    dao.insert(
      listOf(
        CustomExerciseEntity(
          id = id,
          name = newExercise.name,
          pattern = newExercise.pattern,
          equipment = newExercise.equipment,
          description = newExercise.description,
          createdAt = clock.now(),
        ),
      ),
    )
    ExerciseId(id)
  }

  override suspend fun replaceCustom(exercises: List<Exercise>) = writeMutex.withLock {
    val ids = exercises.map { it.id.value }
    require(ids.size == ids.toSet().size) { "Imported exercises must have unique ids" }
    require(ids.all { ExerciseId(it).isCustom() }) {
      "Imported exercises must use the custom_ prefix"
    }
    val assetIds = assets().map { it.id.value }.toSet()
    val colliding = ids.intersect(assetIds)
    require(colliding.isEmpty()) { "Imported ids collide with assets: ${colliding.sorted()}" }
    val createdAt = clock.now()
    dao.replaceAll(exercises.map { toEntity(it, createdAt) })
  }

  /** One load even when several readers arrive concurrently. */
  private suspend fun assets(): List<Exercise> = assetMutex.withLock {
    cachedAssets
      ?: withContext(io) { sources.flatMap(CatalogSource::load) }
        .also {
          cachedAssets = it
        }
  }

  private fun merge(assets: List<Exercise>, custom: List<Exercise>): List<Exercise> =
    (assets + custom).sortedWith(
      compareBy<Exercise, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.id.value },
    )

  /** An empty description round-trips as no instructions, not as one blank instruction. */
  private fun toExercise(row: CustomExerciseEntity) =
    Exercise(
      id = ExerciseId(row.id),
      name = row.name,
      pattern = row.pattern,
      equipment = row.equipment,
      instructions = if (row.description.isEmpty()) emptyList() else listOf(row.description),
      // Custom entries have no level column; the detail screen omits the row for them.
      level = null,
    )

  /**
   * The Room column holds one description: `primaryMuscles` and every instruction after the first
   * are lost. An empty instruction list is stored as an empty description, so it stays empty when
   * read back.
   */
  private fun toEntity(exercise: Exercise, createdAt: Instant) =
    CustomExerciseEntity(
      id = exercise.id.value,
      name = exercise.name,
      pattern = exercise.pattern,
      equipment = exercise.equipment,
      description = exercise.instructions.firstOrNull().orEmpty(),
      createdAt = createdAt,
    )
}
