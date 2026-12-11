package com.nullnumber1.aifit.core.data.di

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.catalog.RussianCatalog
import com.nullnumber1.aifit.core.data.backup.BackupService
import com.nullnumber1.aifit.core.data.backup.RoomBackupService
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.RoomCatalogRepository
import com.nullnumber1.aifit.core.data.checkin.RoomCheckinOptionsSource
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.DbTransaction
import com.nullnumber1.aifit.core.data.db.RoomDbTransaction
import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.RoomCarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentPoolRepository
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.journal.RoomCoachJournalRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.profile.RoomProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiKeyStore
import com.nullnumber1.aifit.core.data.settings.DataStoreSettingsRepository
import com.nullnumber1.aifit.core.data.settings.KeystoreAiKeyStore
import com.nullnumber1.aifit.core.data.settings.LocaleManagerAppLocaleSource
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.usecase.ConfirmNewExercise
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.RoomWorkoutRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.history.CheckinOptionsSource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import java.util.HashMap
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Name of the settings DataStore: its file is `files/datastore/settings.preferences_pb` (F15). */
const val SETTINGS_DATASTORE = "settings"

/**
 * One DataStore per settings file: DataStore forbids two instances for the same file in one
 * process. The cache key is the absolute file path, so the cached value never holds [Application].
 * Robolectric gives each test a fresh `filesDir`, therefore tests never share cached preferences.
 */
private val settingsStores = HashMap<String, DataStore<Preferences>>()

internal fun Application.settingsDataStore(): DataStore<Preferences> =
  synchronized(settingsStores) {
    val file = preferencesDataStoreFile(SETTINGS_DATASTORE)
    settingsStores.getOrPut(file.absolutePath) { PreferenceDataStoreFactory.create { file } }
  }

/**
 * Data-layer bindings of the app graph. They live here, not in `AppGraph`, so that `:app` needs no
 * Room, DataStore or Keystore dependency; the graph needs [Application] and a [Clock]. A binding
 * key must be a type `:app` can see, so the DataStore stays inside the settings provider.
 *
 * Stateful objects (database, DataStore, key store, repositories with caches) are app-scoped; the
 * stateless use case is created per injection.
 */
@BindingContainer
@ContributesTo(AppScope::class)
object DataBindings {
  @Provides
  @SingleIn(AppScope::class)
  fun database(application: Application): AifitDatabase =
    Room.databaseBuilder(application, AifitDatabase::class.java, AifitDatabase.NAME)
      .addCallback(AifitDatabase.CREATE_GYM)
      .addMigrations(*AifitDatabase.MIGRATIONS.toTypedArray())
      .build()

  @Provides
  @SingleIn(AppScope::class)
  fun aiKeyStore(application: Application): AiKeyStore = KeystoreAiKeyStore.create(application)

  @Provides
  @SingleIn(AppScope::class)
  fun settingsRepository(application: Application, keyStore: AiKeyStore): SettingsRepository =
    DataStoreSettingsRepository(
      application.settingsDataStore(),
      keyStore,
      appLocaleSource = LocaleManagerAppLocaleSource(application),
      loadSources = {
        val assets = application.assets
        runCatching {
          withContext(Dispatchers.IO) {
            RussianCatalog(AssetOpener { assets.open(it) }).loadSources().values.map {
              Source(title = it.title, url = it.url, license = it.license)
            }
          }
        }
          .onFailure { if (it is CancellationException) throw it }
      },
    )

  @Provides
  @SingleIn(AppScope::class)
  fun workoutRepository(
    db: AifitDatabase,
    clock: Clock,
    places: PlaceRepository,
  ): WorkoutRepository = RoomWorkoutRepository(db, clock = clock, places = places)

  @Provides
  @SingleIn(AppScope::class)
  fun catalogRepository(
    application: Application,
    db: AifitDatabase,
    clock: Clock,
    settings: SettingsRepository,
  ): CatalogRepository {
    val assets = application.assets
    return RoomCatalogRepository(
      sources = CatalogSource.bundled(AssetOpener { assets.open(it) }),
      dao = db.catalogDao(),
      io = Dispatchers.IO,
      clock = clock,
      i18n = RussianCatalog(AssetOpener { assets.open(it) }),
      appLocales = settings,
    )
  }

  @Provides
  @SingleIn(AppScope::class)
  fun equipmentRepository(places: PlaceRepository): EquipmentRepository =
    // Settings, AI and onboarding still inject the legacy equipment API.
    @Suppress("DEPRECATION") RoomEquipmentRepository(places)

  @Provides
  @SingleIn(AppScope::class)
  fun profileRepository(db: AifitDatabase): ProfileRepository =
    RoomProfileRepository(db.profileDao())

  @Provides
  @SingleIn(AppScope::class)
  fun coachJournalRepository(db: AifitDatabase): CoachJournalRepository =
    RoomCoachJournalRepository(db.coachJournalDao())

  @Provides
  @SingleIn(AppScope::class)
  fun backupService(
    db: AifitDatabase,
    workouts: WorkoutRepository,
    catalog: CatalogRepository,
    profile: ProfileRepository,
    journal: CoachJournalRepository,
    clock: Clock,
  ): BackupService = RoomBackupService(db, workouts, catalog, profile, journal, clock)

  @Provides fun dbTransaction(db: AifitDatabase): DbTransaction = RoomDbTransaction(db)

  @Provides
  fun newExerciseConfirmer(
    workouts: WorkoutRepository,
    catalog: CatalogRepository,
    clock: Clock,
    transaction: DbTransaction,
  ): NewExerciseConfirmer = ConfirmNewExercise(workouts, catalog, clock, transaction)
}

/** Place, pool and carried-equipment bindings of the app graph (F2, F17). */
@BindingContainer
@ContributesTo(AppScope::class)
object PlaceDataBindings {
  @Provides
  @SingleIn(AppScope::class)
  fun placeRepository(db: AifitDatabase): PlaceRepository = RoomPlaceRepository(db.placeDao())

  @Provides
  @SingleIn(AppScope::class)
  fun equipmentPoolRepository(db: AifitDatabase): EquipmentPoolRepository =
    RoomEquipmentPoolRepository(db.customEquipmentDao())

  @Provides
  @SingleIn(AppScope::class)
  fun carriedEquipmentRepository(db: AifitDatabase): CarriedEquipmentRepository =
    RoomCarriedEquipmentRepository(db.carriedEquipmentDao())

  @Provides
  @SingleIn(AppScope::class)
  fun checkinOptionsSource(
    places: PlaceRepository,
    carried: CarriedEquipmentRepository,
    pool: EquipmentPoolRepository,
    workouts: WorkoutRepository,
  ): CheckinOptionsSource = RoomCheckinOptionsSource(places, carried, pool, workouts)
}
