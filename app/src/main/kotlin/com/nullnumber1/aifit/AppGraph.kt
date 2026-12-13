package com.nullnumber1.aifit

import android.app.Application
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingClient
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.ConnectionChecker
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.backup.BackupService
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.features.settings.vm.ContentResolverDocumentIo
import com.nullnumber1.aifit.features.settings.vm.DocumentIo
import com.nullnumber1.aifit.features.settings.vm.SpeechDownloadController
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Root DI graph.
 *
 * Where providers live: each layer contributes its own `@BindingContainer` to [AppScope] —
 * `DataBindings` in `:core:data` (Room, DataStore, Keystore, repositories, backup, new-exercise
 * confirmation) and `AiBindings` in `:core:ai` (chat client provider, generation, rework, journal,
 * connection check); `SpeechBindings` in `:core:speech` (model download, dictation). That keeps
 * Room, DataStore and Ktor off the `:app` classpath. Only what no layer owns is provided here: the
 * [Application], clocks, the zone and the app [CoroutineScope].
 *
 * The accessors below are the entry points ViewModels are built from; each one makes Metro check
 * its whole binding chain at compile time.
 */
@DependencyGraph(AppScope::class)
interface AppGraph {
  val application: Application

  val settings: SettingsRepository
  val workouts: WorkoutRepository
  val catalog: CatalogRepository
  val equipment: EquipmentRepository
  val profile: ProfileRepository
  val coachJournal: CoachJournalRepository
  val places: PlaceRepository
  val equipmentPool: EquipmentPoolRepository
  val carriedEquipment: CarriedEquipmentRepository
  val backup: BackupService
  val newExerciseConfirmer: NewExerciseConfirmer

  val workoutGenerator: WorkoutGenerator
  val workoutReworker: WorkoutReworker
  val coachJournalUpdater: CoachJournalUpdater
  val connectionChecker: ConnectionChecker
  val debriefRunnerFactory: DebriefRunnerFactory
  val chatClients: ChatClientProvider
  val geocoder: GeocodingClient
  val documentIo: DocumentIo

  val speechModels: SpeechModelManager
  val dictation: Dictation

  /** One download job for the app, so a new settings screen can cancel the previous one's. */
  val speechDownloads: SpeechDownloadController

  /** Work that must outlive a screen; a failed child does not cancel its siblings. */
  val applicationScope: CoroutineScope

  @Provides fun clock(): Clock = Clock.System

  /** Use cases of `:core:ai` read only instants from this clock; the zone comes separately. */
  @Provides fun javaClock(): java.time.Clock = java.time.Clock.systemUTC()

  /** Not scoped: a change of the device time zone reaches the next injection. */
  @Provides fun zone(): ZoneId = ZoneId.systemDefault()

  /** SAF-backed documents for the settings backup; the Uri always comes from the system picker. */
  @Provides
  fun provideDocumentIo(application: Application): DocumentIo =
    ContentResolverDocumentIo(application)

  @Provides
  @SingleIn(AppScope::class)
  fun provideApplicationScope(): CoroutineScope =
    CoroutineScope(SupervisorJob() + Dispatchers.Default)

  @DependencyGraph.Factory
  fun interface Factory {
    fun create(@Provides application: Application): AppGraph
  }
}
