package com.nullnumber1.aifit.core.data.catalog

import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.catalog.RussianCatalog
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.CustomExerciseEntity
import com.nullnumber1.aifit.core.data.settings.AppLocaleSource
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomCatalogRepositoryTest {

  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val io = UnconfinedTestDispatcher()

  @After fun close() = db.close()

  private fun repository(vararg sources: CatalogSource, io: CoroutineDispatcher = this.io) =
    RoomCatalogRepository(sources.toList(), db.catalogDao(), io)

  private fun exercise(id: String, name: String) =
    Exercise(
      id = ExerciseId(id),
      name = name,
      pattern = MovementPattern.Core,
      equipment = listOf(Equipment.Bodyweight),
    )

  private fun source(vararg exercises: Exercise, opens: AtomicInteger? = null): CatalogSource {
    val json = Json.encodeToString(exercises.toList())
    return CatalogSource(
      AssetOpener { path ->
        assertEquals(CatalogSource.DEFAULT_PATH, path)
        opens?.incrementAndGet()
        json.byteInputStream()
      },
    )
  }

  private fun newExercise(name: String) =
    NewExercise(
      name = name,
      pattern = MovementPattern.Core,
      equipment = listOf(Equipment.Bodyweight),
      description = "Synthetic instruction.",
    )

  @Test
  fun `assets and customs merge sorted by name ignoring case`() = runTest {
    val repository =
      repository(source(exercise("air_squat", "air Squat"), exercise("wall_ball", "Wall Ball")))
    repository.addCustom(newExercise("banana crawl"))
    repository.addCustom(newExercise("Zebra push"))

    val names = repository.observeAll().first().map { it.name }
    assertEquals(listOf("air Squat", "banana crawl", "Wall Ball", "Zebra push"), names)
    assertEquals(names, repository.all().map { it.name })
  }

  @Test
  fun `cached assets are reused by later readers`() = runTest {
    val opens = AtomicInteger(0)
    val repository = repository(source(exercise("air_squat", "Air Squat"), opens = opens))

    repository.all()
    repository.observeAll().first()
    repository.custom()

    assertEquals(1, opens.get())
  }

  @Test
  fun `concurrent readers load assets once`() = runTest {
    val opens = AtomicInteger(0)
    val io = QueuedDispatcher()
    val repository = repository(source(exercise("air_squat", "Air Squat"), opens = opens), io = io)

    val first = async { repository.all() }
    val second = async { repository.all() }
    runCurrent()

    // Both readers are suspended on the asset lock; without the mutex both would enqueue a load.
    val pending = io.pending
    io.drain()
    advanceUntilIdle()

    assertEquals(1, pending)
    assertEquals(1, opens.get())
    assertEquals(first.await(), second.await())
  }

  @Test
  fun `custom exercise gets a slug id and keeps only text fields`() = runTest {
    val repository = repository()
    val id = repository.addCustom(newExercise("Sled Push!"))

    assertEquals(ExerciseId("custom_sled_push"), id)
    assertEquals(
      listOf(
        Exercise(
          id = id,
          name = "Sled Push!",
          pattern = MovementPattern.Core,
          equipment = listOf(Equipment.Bodyweight),
          instructions = listOf("Synthetic instruction."),
        ),
      ),
      repository.custom(),
    )
    assertTrue(id in repository.observeAll().first().map { it.id })
  }

  @Test
  fun `empty slug and taken ids get stable suffixes`() = runTest {
    val repository = repository(source(exercise("custom_wall_ball", "Asset Wall Ball")))

    assertEquals(ExerciseId("custom_exercise"), repository.addCustom(newExercise("!!!")))
    assertEquals(ExerciseId("custom_exercise_2"), repository.addCustom(newExercise("???")))
    assertEquals(ExerciseId("custom_wall_ball_2"), repository.addCustom(newExercise("Wall Ball")))
    assertEquals(ExerciseId("custom_thruster"), repository.addCustom(newExercise("Thruster")))
    assertEquals(ExerciseId("custom_thruster_2"), repository.addCustom(newExercise("Thruster")))
  }

  @Test
  fun `replaceCustom replaces every custom exercise but keeps assets`() = runTest {
    val repository = repository(source(exercise("air_squat", "Air Squat")))
    repository.addCustom(newExercise("Old one"))
    val imported =
      listOf(
        Exercise(
          id = ExerciseId("custom_imported_a"),
          name = "Imported A",
          pattern = MovementPattern.Core,
          equipment = listOf(Equipment.Bodyweight),
          instructions = listOf("Do A."),
        ),
        Exercise(
          id = ExerciseId("custom_imported_b"),
          name = "Imported B",
          pattern = MovementPattern.Locomotion,
          equipment = listOf(Equipment.Box),
          instructions = listOf("Do B."),
        ),
      )

    repository.replaceCustom(imported)

    assertEquals(imported, repository.custom())
    assertEquals(
      listOf("Air Squat", "Imported A", "Imported B"),
      repository.observeAll().first().map { it.name },
    )

    repository.replaceCustom(emptyList())
    assertEquals(emptyList(), repository.custom())
    assertEquals(listOf("Air Squat"), repository.observeAll().first().map { it.name })
  }

  @Test
  fun `replaceCustom rejects unprefixed, colliding or repeated ids`() = runTest {
    val repository = repository(source(exercise("custom_wall_ball", "Asset Wall Ball")))
    repository.addCustom(newExercise("Old one"))
    val imported =
      Exercise(
        id = ExerciseId("custom_wall_ball"),
        name = "Imported",
        pattern = MovementPattern.Core,
        equipment = listOf(Equipment.Bodyweight),
        instructions = listOf("Do it."),
      )

    assertFailsWith<IllegalArgumentException> { repository.replaceCustom(listOf(imported)) }
    assertFailsWith<IllegalArgumentException> {
      repository.replaceCustom(listOf(imported, imported))
    }
    assertFailsWith<IllegalArgumentException> {
      repository.replaceCustom(listOf(imported.copy(id = ExerciseId("imported"))))
    }
    assertEquals(listOf("Old one"), repository.custom().map { it.name })
  }

  @Test
  fun `replaceCustom round trips empty instructions as an empty list`() = runTest {
    val repository = repository()
    val imported =
      Exercise(
        id = ExerciseId("custom_no_instructions"),
        name = "No instructions",
        pattern = MovementPattern.Core,
        equipment = listOf(Equipment.Bodyweight),
        instructions = emptyList(),
      )

    repository.replaceCustom(listOf(imported))

    assertEquals(listOf(imported), repository.custom())
  }

  @Test
  fun `replaceCustom drops primary muscles and later instructions`() = runTest {
    val repository = repository()
    val imported =
      Exercise(
        id = ExerciseId("custom_two_instructions"),
        name = "Two instructions",
        pattern = MovementPattern.Core,
        equipment = listOf(Equipment.Bodyweight),
        primaryMuscles = listOf("core"),
        instructions = listOf("First.", "Second."),
      )

    repository.replaceCustom(listOf(imported))

    assertEquals(
      listOf(imported.copy(primaryMuscles = emptyList(), instructions = listOf("First."))),
      repository.custom(),
    )
  }

  @Test
  fun `createdAt comes from the injected clock`() = runTest {
    val at = Instant.parse("2026-12-06T10:00:00Z")
    val repository =
      RoomCatalogRepository(
        emptyList(),
        db.catalogDao(),
        io,
        object : Clock {
          override fun now(): Instant = at
        },
      )

    repository.replaceCustom(listOf(exercise("custom_timed", "Timed")))

    assertEquals(at, db.catalogDao().custom().single().createdAt)
  }

  @Test
  fun `catalog replaceAll rolls back when an insert conflicts`() = runTest {
    val dao = db.catalogDao()
    val old = exercise("custom_old", "Old")
    val row =
      CustomExerciseEntity(
        id = old.id.value,
        name = old.name,
        pattern = old.pattern,
        equipment = old.equipment,
        description = "Synthetic instruction.",
        createdAt = Instant.fromEpochMilliseconds(0),
      )
    dao.replaceAll(listOf(row))
    val conflicting = row.copy(name = "New")

    assertFailsWith<SQLiteException> { dao.replaceAll(listOf(conflicting, conflicting)) }

    assertEquals(listOf(row), dao.custom())
  }

  private fun mergedIdRepository() =
    RoomCatalogRepository(
      listOf(source(exercise("treadmill_run", "Treadmill Run"))),
      db.catalogDao(),
      io,
      i18n =
        RussianCatalog(
          AssetOpener { path ->
            when (path) {
              RussianCatalog.RU_PATH -> MERGED_FIXTURE_RU.byteInputStream()
              RussianCatalog.SOURCES_PATH -> FIXTURE_SOURCES.byteInputStream()
              else -> error("Unexpected i18n asset: $path")
            }
          },
        ),
      appLocales = MutableAppLocaleSource(listOf(Locale.forLanguageTag("ru"))),
    )

  private fun textRepository(appLocales: List<Locale>, malformed: Boolean = false) =
    textRepository(MutableAppLocaleSource(appLocales), malformed)

  private fun textRepository(appLocales: AppLocaleSource, malformed: Boolean = false) =
    RoomCatalogRepository(
      listOf(
        source(
          exercise("thruster", "Thruster").copy(instructions = listOf("English step.")),
          exercise("air_squat", "Air squat").copy(instructions = listOf("Squat down.")),
        ),
      ),
      db.catalogDao(),
      io,
      i18n =
        RussianCatalog(
          AssetOpener { path ->
            when (path) {
              RussianCatalog.RU_PATH ->
                (if (malformed) MALFORMED_RU else FIXTURE_RU).byteInputStream()
              RussianCatalog.SOURCES_PATH -> FIXTURE_SOURCES.byteInputStream()
              else -> error("Unexpected i18n asset: $path")
            }
          },
        ),
      appLocales = appLocales,
    )

  @Test
  fun `ru app locale resolves Russian text from the i18n layer`() = runTest {
    val repository = textRepository(listOf(Locale.forLanguageTag("ru")))
    assertEquals(TextLanguage.RU, repository.language())

    val text = repository.text("thruster")
    assertEquals("Трастеры", text.nameLocal)
    assertEquals("Thruster", text.nameEnglish)
    assertEquals(listOf("Взять штангу."), text.steps)
    assertEquals(TextLanguage.RU, text.stepsLanguage)
    assertEquals("Правила функционального многоборья", text.source?.title)
    assertEquals(2, repository.texts().size)
  }

  @Test
  fun `en and empty app locales keep the English catalog`() = runTest {
    val english = textRepository(listOf(Locale.forLanguageTag("en")))
    assertEquals(TextLanguage.EN, english.language())
    assertEquals("Thruster", english.text("thruster").nameEnglish)
    assertEquals("", english.text("thruster").nameLocal)
    assertEquals(listOf("English step."), english.text("thruster").steps)

    val system = textRepository(emptyList())
    assertEquals(TextLanguage.EN, system.language())
    assertEquals(listOf("English step."), system.text("thruster").steps)
  }

  @Test
  fun `locale change emits new texts without a new subscription`() = runTest {
    val source = MutableAppLocaleSource(emptyList())
    val repository = textRepository(source)

    repository.observeTexts().test {
      assertEquals(TextLanguage.EN, awaitItem().getValue("thruster").stepsLanguage)
      source.setAppLocales(listOf(Locale.forLanguageTag("ru")))
      assertEquals(TextLanguage.RU, awaitItem().getValue("thruster").stepsLanguage)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `return to System follows system locales even when the JVM locale is stale`() = runTest {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.forLanguageTag("ru"))
    try {
      val source =
        SystemAppLocaleSource(
          systemLocales = listOf(Locale.forLanguageTag("en")),
          initialLocales = listOf(Locale.forLanguageTag("ru")),
        )
      val repository = textRepository(source)

      repository.observeTexts().test {
        assertEquals(TextLanguage.RU, awaitItem().getValue("thruster").stepsLanguage)
        source.setAppLocales(emptyList())
        assertEquals(TextLanguage.EN, awaitItem().getValue("thruster").stepsLanguage)
        cancelAndIgnoreRemainingEvents()
      }
    } finally {
      Locale.setDefault(previous)
    }
  }

  @Test
  fun `none mode keeps the Russian name with English steps`() = runTest {
    val text = textRepository(listOf(Locale.forLanguageTag("ru"))).text("air_squat")
    assertEquals("Приседания", text.nameLocal)
    assertEquals(listOf("Squat down."), text.steps)
    assertEquals(TextLanguage.EN, text.stepsLanguage)
    assertEquals(null, text.source)
  }

  @Test
  fun `a stored item with a merged id resolves to the kept exercise in ru and en`() = runTest {
    val repository = mergedIdRepository()

    val ru = repository.text("Running_Treadmill", TextLanguage.RU)
    assertEquals("Бег на дорожке", ru.nameLocal)
    assertEquals("Treadmill Run", ru.nameEnglish)
    val en = repository.text("Running_Treadmill", TextLanguage.EN)
    assertEquals("", en.nameLocal)
    assertEquals("Treadmill Run", en.nameEnglish)

    assertEquals(ru, repository.texts(TextLanguage.RU).getValue("Running_Treadmill"))
    assertEquals(en, repository.texts(TextLanguage.EN).getValue("Running_Treadmill"))
    assertEquals(1, repository.all().size, "The alias must not add a catalog exercise")
  }

  @Test
  fun `localized names show the kept name for a merged id in ru and en`() = runTest {
    val repository = mergedIdRepository()
    val exercises = repository.all()

    val ruNames = localizedNames(exercises, repository.texts(TextLanguage.RU))
    assertEquals("Бег на дорожке", ruNames.first.getValue("Running_Treadmill"))
    assertEquals("Treadmill Run", ruNames.second.getValue("Running_Treadmill"))

    val enNames = localizedNames(exercises, repository.texts(TextLanguage.EN))
    assertEquals("Treadmill Run", enNames.first.getValue("Running_Treadmill"))
    assertEquals("Treadmill Run", enNames.second.getValue("Running_Treadmill"))
  }

  @Test
  fun `malformed i18n asset falls back to English text`() = runTest {
    val repository = textRepository(listOf(Locale.forLanguageTag("ru")), malformed = true)
    val text = repository.text("thruster")
    assertEquals("", text.nameLocal)
    assertEquals("Thruster", text.nameEnglish)
    assertEquals(listOf("English step."), text.steps)
  }

  @Test
  fun `cancellation during i18n load is rethrown and does not poison the cache`() = runTest {
    val opens = AtomicInteger(0)
    val repository =
      RoomCatalogRepository(
        listOf(
          source(exercise("thruster", "Thruster").copy(instructions = listOf("English step."))),
        ),
        db.catalogDao(),
        io,
        i18n =
          RussianCatalog(
            AssetOpener { path ->
              if (opens.incrementAndGet() == 1 && path == RussianCatalog.RU_PATH) {
                throw CancellationException("synthetic cancellation during asset read")
              }
              when (path) {
                RussianCatalog.RU_PATH -> FIXTURE_RU.byteInputStream()
                RussianCatalog.SOURCES_PATH -> FIXTURE_SOURCES.byteInputStream()
                else -> error("Unexpected i18n asset: $path")
              }
            },
          ),
        appLocales = MutableAppLocaleSource(listOf(Locale.forLanguageTag("ru"))),
      )

    assertFailsWith<CancellationException> { repository.text("thruster") }

    // A later reader must load the layer again, not inherit an English-only empty cache.
    val text = repository.text("thruster")
    assertEquals("Трастеры", text.nameLocal)
    assertEquals(listOf("Взять штангу."), text.steps)
    assertEquals(3, opens.get())
  }

  /** Never runs inline, so two readers can be suspended on the asset lock at the same time. */
  private class QueuedDispatcher : CoroutineDispatcher() {
    private val queue = ArrayDeque<Runnable>()
    val pending: Int
      get() = queue.size

    override fun dispatch(context: CoroutineContext, block: Runnable) {
      queue.addLast(block)
    }

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = true

    fun drain() {
      while (queue.isNotEmpty()) queue.removeFirst().run()
    }
  }

  private companion object {
    const val FIXTURE_RU =
      """{
        "thruster": {
          "name": "Трастеры",
          "instructions": ["Взять штангу."],
          "source": {"name": "fm", "text": "fm", "text_mode": "official"}
        },
        "air_squat": {
          "name": "Приседания",
          "instructions": [],
          "source": {"name": "fm", "text": "fm", "text_mode": "none"}
        }
      }"""
    const val FIXTURE_SOURCES =
      """{
        "fm": {
          "title": "Правила функционального многоборья",
          "url": "https://example.invalid/fm",
          "license": "official-document"
        }
      }"""
    const val MERGED_FIXTURE_RU =
      """{
        "treadmill_run": {
          "name": "Бег на дорожке",
          "instructions": [],
          "source": {"name": "fm", "text": null, "text_mode": "none"}
        }
      }"""
    const val MALFORMED_RU = """{"thruster": {"name": """
  }
}

/** Minimal source whose resolved list is its selection, for the snapshot tests. */
private class MutableAppLocaleSource(locales: List<Locale>) : AppLocaleSource {
  override val appLocales = MutableStateFlow(locales)

  override fun setAppLocales(locales: List<Locale>) {
    appLocales.value = locales
  }
}

/** System language differs from the JVM default on purpose, as it does right after a switch. */
private class SystemAppLocaleSource(
  private val systemLocales: List<Locale>,
  initialLocales: List<Locale>,
) : AppLocaleSource {
  override val appLocales = MutableStateFlow(initialLocales)
  override val resolvedLocales: StateFlow<List<Locale>> =
    MutableStateFlow(initialLocales.ifEmpty { systemLocales })

  override fun setAppLocales(locales: List<Locale>) {
    appLocales.value = locales
    (resolvedLocales as MutableStateFlow).value = locales.ifEmpty { systemLocales }
  }
}
