package com.nullnumber1.aifit.core.ai.di

import com.nullnumber1.aifit.core.ai.client.KtorChatClient
import com.nullnumber1.aifit.core.ai.usecase.CachingChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.CheckConnection
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.ConnectionChecker
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.ai.usecase.ExtractDebriefFactory
import com.nullnumber1.aifit.core.ai.usecase.GenerateWorkout
import com.nullnumber1.aifit.core.ai.usecase.ReworkWorkout
import com.nullnumber1.aifit.core.ai.usecase.UpdateCoachJournal
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.ai.weather.KtorWeatherClient
import com.nullnumber1.aifit.core.ai.weather.WeatherClient
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.CheckinOptionsSource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.okhttp.OkHttp
import java.time.Clock
import java.time.ZoneId

/**
 * AI-layer bindings of the app graph; `:app` needs no Ktor dependency. The graph supplies the data
 * repositories, a [java.time.Clock] and a [ZoneId].
 *
 * The client provider is app-scoped: it keeps the one live client (and its OkHttp engine) and
 * closes it when the AI configuration changes. Use cases are stateless and created per injection.
 */
@BindingContainer
@ContributesTo(AppScope::class)
object AiBindings {
  @Provides
  @SingleIn(AppScope::class)
  fun chatClientProvider(): ChatClientProvider = CachingChatClientProvider {
    KtorChatClient(it, OkHttp.create())
  }

  @Provides
  @SingleIn(AppScope::class)
  fun weatherClient(): WeatherClient = KtorWeatherClient(OkHttp.create())

  @Provides
  fun workoutGenerator(
    settings: SettingsRepository,
    profile: ProfileRepository,
    places: PlaceRepository,
    equipmentPool: EquipmentPoolRepository,
    catalog: CatalogRepository,
    workouts: WorkoutRepository,
    journal: CoachJournalRepository,
    clients: ChatClientProvider,
    weather: WeatherClient,
    clock: Clock,
    zone: ZoneId,
    checkinSource: CheckinOptionsSource,
  ): WorkoutGenerator =
    GenerateWorkout(
      settings,
      profile,
      places,
      equipmentPool,
      catalog,
      workouts,
      journal,
      clients,
      weather,
      clock,
      zone,
      checkinSource,
    )

  @Provides
  fun workoutReworker(
    settings: SettingsRepository,
    profile: ProfileRepository,
    places: PlaceRepository,
    equipmentPool: EquipmentPoolRepository,
    catalog: CatalogRepository,
    workouts: WorkoutRepository,
    journal: CoachJournalRepository,
    clients: ChatClientProvider,
    weather: WeatherClient,
    clock: Clock,
    zone: ZoneId,
  ): WorkoutReworker =
    ReworkWorkout(
      settings,
      profile,
      places,
      equipmentPool,
      catalog,
      workouts,
      journal,
      clients,
      weather,
      clock,
      zone,
    )

  @Provides
  fun coachJournalUpdater(
    settings: SettingsRepository,
    workouts: WorkoutRepository,
    journal: CoachJournalRepository,
    catalog: CatalogRepository,
    equipmentPool: EquipmentPoolRepository,
    clients: ChatClientProvider,
    clock: Clock,
    zone: ZoneId,
  ): CoachJournalUpdater =
    UpdateCoachJournal(settings, workouts, journal, catalog, equipmentPool, clients, clock, zone)

  /** Bound per workout by the summary screen; the settings and client are shared. */
  @Provides
  fun debriefRunnerFactory(
    settings: SettingsRepository,
    clients: ChatClientProvider,
  ): DebriefRunnerFactory = ExtractDebriefFactory(settings, clients)

  @Provides fun connectionChecker(): ConnectionChecker = CheckConnection()
}
