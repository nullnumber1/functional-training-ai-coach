package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.limitFreeText
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Owns the place sheet drafts and all place, pool and carried writes (F2, F17). Kept out of
 * [SettingsViewModel] so neither class has to hold every settings island at once.
 */
internal class PlacesController(
  private val places: PlaceRepository,
  private val pool: EquipmentPoolRepository,
  private val carried: CarriedEquipmentRepository,
  private val content: () -> com.nullnumber1.aifit.features.settings.SettingsUiState,
  private val write: (suspend () -> Unit) -> Unit,
  private val closeSheet: () -> Unit,
  private val showSheet: (SettingsSheet?) -> Unit,
) {
  val draft = MutableStateFlow<PlaceDraft?>(null)
  val target = MutableStateFlow<PickerTarget?>(null)
  val query = MutableStateFlow("")
  /** A destructive delete only reaches storage after [SettingsEvent.DeletePlaceConfirm]. */
  val deleteConfirmation = MutableStateFlow(false)
  private val equipmentLabels = MutableStateFlow(emptyMap<EquipmentRef, String>())

  /** The host resolves built-in labels with its resources; search must use those exact strings. */
  fun setEquipmentLabels(value: Map<EquipmentRef, String>) {
    equipmentLabels.value = value
  }

  val labelRows: Flow<Map<EquipmentRef, String>> = equipmentLabels

  val placeRows: Flow<List<Place>> = places.observeAll()
  val carriedRows: Flow<Set<EquipmentRef>> = carried.observe()
  val poolRows: Flow<List<EquipmentItemUi>> =
    pool.observe().map { refs ->
      val names = pool.custom().associateBy(CustomEquipment::id, CustomEquipment::name)
      refs.map { ref -> EquipmentItemUi(ref, (ref as? EquipmentRef.Custom)?.id?.let(names::get)) }
    }

  fun handle(event: SettingsEvent) {
    when (event) {
      is SettingsEvent.EquipmentLabels -> setEquipmentLabels(event.labels)
      is SettingsEvent.AddPlace -> addPlace()
      is SettingsEvent.OpenPlace -> openPlace(event.id)
      is SettingsEvent.PlaceName -> rename(event.value)
      SettingsEvent.PlaceNameDone -> commitName()
      is SettingsEvent.PlaceTypeChanged -> changeType(event.value)
      is SettingsEvent.WeatherMatters -> changeWeather(event.value)
      SettingsEvent.SavePlace -> savePlace()
      SettingsEvent.DeletePlace,
      SettingsEvent.DeletePlaceConfirm,
      SettingsEvent.DeletePlaceDismiss -> handleDeleteEvent(event)
      is SettingsEvent.PlaceItemStatus -> editInventory { it + (event.ref to event.status) }
      is SettingsEvent.PlaceItemRemoved -> editInventory { it - event.ref }
      is SettingsEvent.OpenPicker,
      SettingsEvent.ClosePicker,
      is SettingsEvent.PickerQuery,
      is SettingsEvent.PickEquipment,
      SettingsEvent.AddCustomEquipment -> handlePicker(event)
      else -> Unit
    }
  }

  private fun handlePicker(event: SettingsEvent) {
    when (event) {
      is SettingsEvent.OpenPicker -> {
        target.value = event.target
        query.value = ""
        showSheet(SettingsSheet.EquipmentPicker)
      }
      SettingsEvent.ClosePicker -> {
        target.value = null
        query.value = ""
        showSheet(if (draft.value != null) SettingsSheet.Place else null)
      }
      is SettingsEvent.PickerQuery -> query.value = event.value.limitFreeText()
      is SettingsEvent.PickEquipment -> pick(event.ref)
      SettingsEvent.AddCustomEquipment -> addCustom()
      else -> Unit
    }
  }

  private fun handleDeleteEvent(event: SettingsEvent) {
    when (event) {
      SettingsEvent.DeletePlace -> openDeleteConfirmation()
      SettingsEvent.DeletePlaceConfirm -> deletePlace()
      SettingsEvent.DeletePlaceDismiss -> deleteConfirmation.value = false
      else -> Unit
    }
  }

  /** Closing the sheet commits a pending name, as losing focus would. */
  fun reset() {
    commitName()
    draft.value = null
    target.value = null
    query.value = ""
    deleteConfirmation.value = false
  }

  private fun addPlace() {
    val id = UUID.randomUUID().toString()
    draft.value =
      PlaceDraft(
        id,
        "",
        PlaceType.Gym,
        defaultsFor(PlaceType.Gym),
        startingInventory(PlaceType.Gym),
      )
    target.value = null
    query.value = ""
    showSheet(SettingsSheet.Place)
  }

  private fun openPlace(id: String) {
    val place = content().places.firstOrNull { it.id == id } ?: return
    draft.value =
      PlaceDraft(
        place.id,
        place.name,
        place.type,
        place.weatherMatters,
        place.inventory,
        // A stored value different from the type default is a choice from an earlier visit.
        weatherTouched = place.weatherMatters != defaultsFor(place.type),
      )
    target.value = null
    query.value = ""
    showSheet(SettingsSheet.Place)
  }

  // Typing edits the draft only; a blank name is a draft state that storage never sees.
  private fun rename(value: String) {
    val current = draft.value ?: return
    val name = value.limitFreeText()
    draft.value = current.copy(name = name, nameError = name.isBlank())
  }

  private fun commitName() {
    val current = draft.value ?: return
    val stored = content().places.firstOrNull { it.id == current.id }?.name
    val name = current.name.trim()
    if (stored != null && name.isNotEmpty() && name != stored) persist(current)
  }

  private fun changeType(type: PlaceType) {
    val current = draft.value ?: return
    val fresh = isNew(current.id)
    val updated =
      current.copy(
        type = type,
        weatherMatters = if (current.weatherTouched) current.weatherMatters else defaultsFor(type),
        inventory =
          if (fresh && !current.inventoryEdited) startingInventory(type) else current.inventory,
      )
    draft.value = updated
    if (!fresh) persist(updated)
  }

  private fun changeWeather(value: Boolean) {
    val current = draft.value ?: return
    val updated = current.copy(weatherMatters = value, weatherTouched = true)
    draft.value = updated
    if (!isNew(current.id)) persist(updated)
  }

  private fun savePlace() {
    val current = draft.value ?: return
    if (current.name.isBlank()) return
    if (isNew(current.id)) {
      write {
        places.upsert(current.asPlace(null))
        closeSheet()
      }
    } else {
      closeSheet()
    }
  }

  private fun openDeleteConfirmation() {
    val current = draft.value ?: return
    if (content().places.none { it.id == current.id } || content().places.size <= 1) return
    deleteConfirmation.value = true
  }

  private fun deletePlace() {
    val current = draft.value ?: return
    if (content().places.size <= 1) {
      deleteConfirmation.value = false
      return
    }
    deleteConfirmation.value = false
    write {
      places.delete(current.id)
      // The deleted place must not be written back by the name commit on close.
      draft.value = null
      closeSheet()
    }
  }

  private fun editInventory(
    change: (Map<EquipmentRef, EquipmentStatus>) -> Map<EquipmentRef, EquipmentStatus>,
  ) {
    val current = draft.value ?: return
    val updated = current.copy(inventory = change(current.inventory), inventoryEdited = true)
    draft.value = updated
    if (!isNew(current.id)) persist(updated)
  }

  private fun pick(ref: EquipmentRef) {
    when (val current = target.value ?: return) {
      PickerTarget.Carried ->
        write {
          if (ref in carried.current()) carried.remove(ref) else carried.add(ref)
        }
      is PickerTarget.Place -> editInventory { it + (ref to EquipmentStatus.Unverified) }
    }
  }

  private fun addCustom() {
    val name = query.value.trim()
    val current = target.value ?: return
    if (name.isEmpty()) return
    query.value = ""
    write {
      val ref = EquipmentRef.Custom(pool.add(name).id)
      when (current) {
        PickerTarget.Carried -> carried.add(ref)
        is PickerTarget.Place -> {
          val currentDraft = draft.value ?: return@write
          val updated =
            currentDraft.copy(
              inventory = currentDraft.inventory + (ref to EquipmentStatus.Unverified),
              inventoryEdited = true,
            )
          draft.value = updated
          if (!isNew(updated.id)) {
            places.setItemStatus(updated.id, ref, EquipmentStatus.Unverified)
          }
        }
      }
    }
  }

  private fun isNew(id: String): Boolean = content().places.none { it.id == id }

  private fun persist(value: PlaceDraft) = write {
    val existing = content().places.firstOrNull { it.id == value.id }
    places.upsert(value.asPlace(existing))
  }

  /** A blank draft name never reaches storage: an existing place keeps its stored name. */
  private fun PlaceDraft.asPlace(existing: Place?) =
    Place(
      id = id,
      name = name.trim().ifEmpty { existing?.name.orEmpty() },
      type = type,
      inventory = inventory,
      location = existing?.location,
      weatherMatters = weatherMatters,
    )
}
