package com.nullnumber1.aifit.features.onboarding.vm

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.ConnectionChecker
import com.nullnumber1.aifit.core.ai.usecase.ConnectionResult
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject

/** In-memory collaborators for the route preview; tests reuse the same doubles. */
internal class PreviewDeps(
  profile: Profile? = null,
  ai: AiSettings = previewAi(),
) : ProfileRepository, SettingsRepository {
  var saved: Profile? = profile
    private set

  val saves = mutableListOf<Profile>()
  var endpoint: Pair<String, String>? = null
    private set

  var key: String? = null
    private set

  var completed = false
    private set

  var failSave = false
  var failLoad = false
  var loadGate: CompletableDeferred<Unit>? = null

  override fun observe(): Flow<Profile?> = flowOf(saved)

  override suspend fun get(): Profile? {
    loadGate?.await()
    if (failLoad) throw IOException("synthetic read failure")
    return saved
  }

  override suspend fun save(profile: Profile) {
    if (failSave) throw IOException("synthetic storage failure")
    saves += profile
    saved = profile
  }

  override val appearance: Flow<AppearanceSettings>
    get() = previewUnsupported()

  override suspend fun setAppearance(value: AppearanceSettings) = previewUnsupported()

  override val ai: Flow<AiSettings> = MutableStateFlow(ai)

  override suspend fun setAiEndpoint(baseUrl: String, model: String) {
    endpoint = baseUrl to model
  }

  override suspend fun setTokenBudget(tokens: Int) = previewUnsupported()

  override suspend fun apiKey(): String? = key

  override suspend fun setApiKey(key: String) {
    this.key = key
  }

  override suspend fun clearApiKey() {
    key = null
  }

  override val onboardingCompleted: Flow<Boolean>
    get() = previewUnsupported()

  override suspend fun setOnboardingCompleted() {
    completed = true
  }
}

/** In-memory AI ports; [result] and [gate] make the connection check deterministic in tests. */
internal class PreviewAi(var result: ConnectionResult = ConnectionResult.Ok) :
  ChatClientProvider, ConnectionChecker {
  val configs = mutableListOf<AiConfig>()
  val clients = mutableListOf<ChatClient>()
  var gate: CompletableDeferred<Unit>? = null
  var failure: Exception? = null

  override fun get(config: AiConfig): ChatClient {
    configs += config
    return PreviewChatClient
  }

  override suspend fun check(client: ChatClient): ConnectionResult {
    clients += client
    gate?.await()
    failure?.let { throw it }
    return result
  }
}

internal class PreviewEquipment(
  private var stored: Map<Equipment, EquipmentStatus> =
    Equipment.entries.associateWith {
      EquipmentStatus.Unverified
    },
) : EquipmentRepository {
  var replacements: Map<Equipment, EquipmentStatus>? = null
    private set

  override fun observe(): Flow<Map<Equipment, EquipmentStatus>> = flowOf(stored)

  override suspend fun current(): Map<Equipment, EquipmentStatus> = stored

  override suspend fun setStatus(equipment: Equipment, status: EquipmentStatus) =
    previewUnsupported()

  override suspend fun replaceAll(statuses: Map<Equipment, EquipmentStatus>) {
    // Same contract as RoomEquipmentRepository: bodyweight is implied and never stored.
    require(Equipment.Bodyweight !in statuses) { "Bodyweight is always available" }
    replacements = statuses
    stored = statuses
  }
}

/** In-memory place store for previews and tests; writes stay in this process. */
internal class PreviewPlaces(
  initial: List<Place> = emptyList(),
) : PlaceRepository {
  val stored = MutableStateFlow(initial)
  var upserts = 0
    private set

  var deletes = 0
    private set

  override fun observeAll(): Flow<List<Place>> = stored

  override suspend fun get(id: String): Place? = stored.value.firstOrNull { it.id == id }

  override suspend fun firstGym(): Place? = stored.value.firstOrNull { it.type == PlaceType.Gym }

  override suspend fun upsert(place: Place) {
    upserts++
    stored.value = stored.value.filterNot { it.id == place.id } + place
  }

  override suspend fun delete(id: String) {
    deletes++
    stored.value = stored.value.filterNot { it.id == id }
  }

  override suspend fun setItemStatus(
    placeId: String,
    ref: EquipmentRef,
    status: EquipmentStatus,
  ) = Unit

  override suspend fun addItem(
    placeId: String,
    ref: EquipmentRef,
    status: EquipmentStatus,
  ) = Unit

  override suspend fun removeItem(placeId: String, ref: EquipmentRef) = Unit
}

/** In-memory equipment pool for previews and synthetic tests; no real storage is touched (F2). */
internal class PreviewPool(initial: List<CustomEquipment> = emptyList()) : EquipmentPoolRepository {
  private val custom = linkedMapOf<String, CustomEquipment>()

  init {
    initial.forEach { custom[it.id] = it }
  }

  var failCustom = false
  var failAdd = false

  override fun observe(): Flow<List<EquipmentRef>> = flow { emit(all()) }

  override suspend fun all(): List<EquipmentRef> =
    Equipment.entries.filter { it != Equipment.Bodyweight }.map(EquipmentRef::BuiltIn) +
      custom.keys.map(EquipmentRef::Custom)

  override suspend fun custom(): List<CustomEquipment> {
    if (failCustom) throw IOException("synthetic pool read failure")
    return custom.values.toList()
  }

  override suspend fun add(name: String): CustomEquipment {
    if (failAdd) throw IOException("synthetic pool write failure")
    require(name.isNotBlank()) { "Custom equipment name must not be blank" }
    val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    val item = CustomEquipment("custom-$slug", name)
    custom[item.id] = item
    return item
  }

  fun nameOf(ref: EquipmentRef.Custom): String? = custom[ref.id]?.name
}

private const val TOKEN_BUDGET = 16_000

internal fun previewAi(
  baseUrl: String = "https://synthetic.invalid/v1",
  model: String = "model-a",
) = AiSettings(baseUrl, model, TOKEN_BUDGET, false)

internal object PreviewChatClient : ChatClient {
  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = previewUnsupported()

  override fun close() = Unit
}

internal fun previewUnsupported(): Nothing = error("Not used by previews or synthetic tests")
