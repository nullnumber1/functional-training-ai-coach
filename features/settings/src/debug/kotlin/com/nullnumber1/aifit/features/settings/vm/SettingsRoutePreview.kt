package com.nullnumber1.aifit.features.settings.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow

@Preview(name = "Settings route")
@Composable
private fun SettingsRoutePreview() {
  val deps = SettingsPreviewDeps()
  val ai = SettingsPreviewAi()
  val speechModels = SettingsPreviewSpeechModels()
  val viewModel = remember {
    SettingsViewModel(
      settings = deps,
      profile = deps.profile,
      equipment = deps,
      backup = deps.backup,
      checker = ai,
      clients = ai,
      documents = SettingsPreviewDocumentIo(),
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      speechModels = speechModels,
      places = EmptyPlaces,
      pool = EmptyPool,
      carried = EmptyCarried,
    )
  }
  AppTheme { Surface { SettingsRoute(viewModel) } }
}

/** The preview reads flows only; writes never happen in a preview. */
private object EmptyPlaces : PlaceRepository {
  override fun observeAll(): Flow<List<Place>> = emptyFlow()

  override suspend fun get(id: String): Place? = null

  override suspend fun firstGym(): Place? = null

  override suspend fun upsert(place: Place) = Unit

  override suspend fun delete(id: String) = Unit

  override suspend fun setItemStatus(placeId: String, ref: EquipmentRef, status: EquipmentStatus) =
    Unit

  override suspend fun addItem(placeId: String, ref: EquipmentRef, status: EquipmentStatus) = Unit

  override suspend fun removeItem(placeId: String, ref: EquipmentRef) = Unit
}

private object EmptyPool : EquipmentPoolRepository {
  override fun observe(): Flow<List<EquipmentRef>> = emptyFlow()

  override suspend fun all(): List<EquipmentRef> = emptyList()

  override suspend fun custom(): List<CustomEquipment> = emptyList()

  override suspend fun add(name: String): CustomEquipment = error("Preview has no storage")
}

private object EmptyCarried : CarriedEquipmentRepository {
  private val refs = MutableStateFlow(emptySet<EquipmentRef>())

  override fun observe(): Flow<Set<EquipmentRef>> = refs

  override suspend fun current(): Set<EquipmentRef> = refs.value

  override suspend fun add(ref: EquipmentRef) = Unit

  override suspend fun remove(ref: EquipmentRef) = Unit

  override suspend fun replaceAll(refs: Set<EquipmentRef>) = Unit
}

/** Synthetic dictation shared by the Route preview and the ViewModel tests. */
internal class SettingsPreviewDictation : Dictation {
  private val mutable = MutableStateFlow<DictationState>(DictationState.Idle)
  override val state: StateFlow<DictationState> = mutable.asStateFlow()
  val commands = mutableListOf<String>()

  fun publish(value: DictationState) {
    mutable.value = value
  }

  private fun emit(command: String, value: DictationState) {
    commands += command
    publish(value)
  }

  override fun start() = emit("start", DictationState.Recording(0L))

  override fun stop() = emit("stop", DictationState.Recognizing)

  override fun cancel() = emit("cancel", DictationState.Idle)

  override fun reset() = emit("reset", DictationState.Idle)
}

/** Synthetic model manager shared by the Route preview and the ViewModel tests. */
internal class SettingsPreviewSpeechModels : SpeechModelManager {
  private val mutable =
    MutableStateFlow<SpeechModelState>(
      SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes),
    )
  override val state: StateFlow<SpeechModelState> = mutable.asStateFlow()
  var downloads = 0
    private set

  fun publish(value: SpeechModelState) {
    mutable.value = value
  }

  override suspend fun download() {
    downloads++
  }

  override suspend fun delete() =
    publish(SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes))
}
