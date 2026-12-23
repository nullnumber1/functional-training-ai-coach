package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.ai.geocoding.GeocodingClient
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingOutcome
import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.location.CURRENT_LOCATION_TIMEOUT_MS
import com.nullnumber1.aifit.core.data.location.CurrentLocationResult
import com.nullnumber1.aifit.core.data.location.CurrentLocationSource
import com.nullnumber1.aifit.core.data.location.MAP_LOCATION_TIMEOUT_MS
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.inventoryNoteOrNull
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.model.limitInventoryNote
import com.nullnumber1.aifit.core.model.roundedToTwoDecimals
import com.nullnumber1.aifit.features.settings.map.MapCamera
import com.nullnumber1.aifit.features.settings.map.MapDefaults
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MIN_QUERY_LENGTH = 2
private const val SEARCH_DEBOUNCE_MS = 400L
private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0
private const val LONGITUDE_SPAN = 360.0

/** Keeps a manually entered or provider point inside the geographic range before rounding. */
internal fun normalizeGeoPoint(value: GeoPoint): GeoPoint {
  val lon =
    if (value.lon in -MAX_LONGITUDE..MAX_LONGITUDE) value.lon
    else
      (((value.lon + MAX_LONGITUDE) % LONGITUDE_SPAN + LONGITUDE_SPAN) % LONGITUDE_SPAN) -
        MAX_LONGITUDE
  return GeoPoint(value.lat.coerceIn(-MAX_LATITUDE, MAX_LATITUDE), lon)
}

/** Used only when a host constructs the ViewModel without an injected geocoder. */
internal object UnavailableGeocoder : GeocodingClient {
  override suspend fun search(query: String, language: String): GeocodingOutcome =
    GeocodingOutcome.Failed
}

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
  private val geocoder: GeocodingClient,
  private val scope: CoroutineScope,
  /** Effective UI language tag, including the system locale when no app locale is selected. */
  private val language: () -> String,
  /** Locale whose country resolves the no-fix map camera, built from the app and device lists. */
  private val cameraLocale: () -> Locale,
  private val newPlace: NewPlaceDraft,
) {
  val draft = MutableStateFlow(newPlace.restored)
  /** Set only by [addPlace]: a place deleted under its sheet is not stored, but it is not new. */
  private var newPlaceId: String? = newPlace.restored?.id
  /** The last value written from the open sheet; storage may not show it yet. */
  private var written: Place? = null
  val target = MutableStateFlow<PickerTarget?>(null)
  val query = MutableStateFlow("")
  val locationQuery = MutableStateFlow("")
  val locationSearch = MutableStateFlow<LocationSearchUi>(LocationSearchUi.Idle)
  /** First camera of the open map editor; null when no editor is open. */
  val mapCamera = MutableStateFlow<MapCamera?>(null)
  /** Set only by a late coarse fix; the pan echo in [mapCamera] must never move the camera. */
  val mapFollow = MutableStateFlow<MapCamera?>(null)
  private var searchJob: Job? = null
  private var locationJob: Job? = null
  private var mapLocationJob: Job? = null
  private var searchGeneration = 0
  private var locationGeneration = 0
  private var mapLocationGeneration = 0
  /** A destructive delete only reaches storage after [SettingsEvent.DeletePlaceConfirm]. */
  val deleteConfirmation = MutableStateFlow(false)
  private val equipmentLabels = MutableStateFlow(emptyMap<EquipmentRef, String>())

  init {
    scope.launch { draft.collect { value -> newPlace.save(value?.takeIf { it.id == newPlaceId }) } }
  }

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

  /** Each group owns one independent edit; dispatch stays shallow. */
  fun handle(event: SettingsEvent) {
    when {
      handleLocation(event) -> Unit
      handlePicker(event) -> Unit
      handleInventory(event) -> Unit
      else -> handleCore(event)
    }
  }

  private fun handleCore(event: SettingsEvent) {
    when (event) {
      is SettingsEvent.EquipmentLabels -> setEquipmentLabels(event.labels)
      is SettingsEvent.AddPlace -> addPlace()
      is SettingsEvent.OpenPlace -> openPlace(event.id)
      is SettingsEvent.PlaceName -> rename(event.value)
      is SettingsEvent.PlaceTypeChanged -> changeType(event.value)
      is SettingsEvent.WeatherMatters -> changeWeather(event.value)
      is SettingsEvent.PlaceInventoryNote -> changeInventoryNote(event.value)
      SettingsEvent.PlaceNameDone,
      SettingsEvent.PlaceInventoryNoteDone,
      SettingsEvent.AppStopped -> commitText()
      SettingsEvent.SavePlace -> savePlace()
      SettingsEvent.DeletePlace,
      SettingsEvent.DeletePlaceConfirm,
      SettingsEvent.DeletePlaceDismiss -> handleDeleteEvent(event)
      else -> Unit
    }
  }

  private fun handleInventory(event: SettingsEvent): Boolean =
    when (event) {
      is SettingsEvent.PlaceItemStatus -> {
        editInventory { it + (event.ref to event.status) }
        true
      }
      is SettingsEvent.PlaceItemRemoved -> {
        editInventory { it - event.ref }
        true
      }
      else -> false
    }

  private fun handleLocation(event: SettingsEvent): Boolean =
    when (event) {
      is SettingsEvent.CurrentLocation -> {
        requestCurrentLocation(event.source)
        true
      }
      SettingsEvent.LocationPermissionDenied -> {
        cancelSearchWork()
        cancelLocationWork()
        locationSearch.value = LocationSearchUi.Denied
        true
      }
      is SettingsEvent.LocationQuery -> {
        search(event.value)
        true
      }
      SettingsEvent.SubmitLocationSearch -> {
        submitSearch()
        true
      }
      is SettingsEvent.PickLocation -> {
        pickLocation(event.match)
        true
      }
      SettingsEvent.ClearLocation -> {
        cancelSearchWork()
        cancelLocationWork()
        locationSearch.value = LocationSearchUi.Idle
        setLocation(null)
        true
      }
      is SettingsEvent.OpenMap -> {
        openMap(event.source)
        true
      }
      SettingsEvent.CloseMap -> {
        cancelMapLocationWork()
        mapCamera.value = null
        showSheet(SettingsSheet.Place)
        true
      }
      is SettingsEvent.MapCameraMoved -> {
        onMapCameraMoved(event.camera)
        true
      }
      is SettingsEvent.SetMapLocation -> {
        cancelSearchWork()
        cancelLocationWork()
        cancelMapLocationWork()
        locationSearch.value = LocationSearchUi.Idle
        setLocation(event.point)
        mapCamera.value = null
        showSheet(SettingsSheet.Place)
        true
      }
      else -> false
    }

  private fun handlePicker(event: SettingsEvent): Boolean =
    when (event) {
      is SettingsEvent.OpenPicker -> {
        target.value = event.target
        query.value = ""
        showSheet(SettingsSheet.EquipmentPicker)
        true
      }
      SettingsEvent.ClosePicker -> {
        target.value = null
        query.value = ""
        showSheet(if (draft.value != null) SettingsSheet.Place else null)
        true
      }
      is SettingsEvent.PickerQuery -> {
        query.value = event.value.limitFreeText()
        true
      }
      is SettingsEvent.PickEquipment -> {
        pick(event.ref)
        true
      }
      SettingsEvent.AddCustomEquipment -> {
        addCustom()
        true
      }
      else -> false
    }

  private fun handleDeleteEvent(event: SettingsEvent) {
    when (event) {
      SettingsEvent.DeletePlace -> openDeleteConfirmation()
      SettingsEvent.DeletePlaceConfirm -> deletePlace()
      SettingsEvent.DeletePlaceDismiss -> deleteConfirmation.value = false
      else -> Unit
    }
  }

  /** Closing the sheet commits a pending name or note, as losing focus would. */
  fun reset() {
    commitText()
    written = null
    newPlaceId = null
    draft.value = null
    target.value = null
    query.value = ""
    clearLocationSearch()
    mapCamera.value = null
    deleteConfirmation.value = false
  }

  /** A stale search must never appear over a different place's sheet. */
  private fun clearLocationSearch() {
    cancelSearchWork()
    cancelLocationWork()
    cancelMapLocationWork()
    locationQuery.value = ""
    locationSearch.value = LocationSearchUi.Idle
  }

  /** Cancels either a pending debounce or the request already in flight. */
  private fun cancelSearchWork() {
    searchJob?.cancel()
    searchJob = null
    searchGeneration++
  }

  private fun cancelLocationWork() {
    locationJob?.cancel()
    locationJob = null
    locationGeneration++
  }

  /** The live camera survives rotation; once it reaches the fix, the fix is no longer followed. */
  private fun onMapCameraMoved(camera: MapCamera) {
    if (camera == mapFollow.value) mapFollow.value = null
    if (mapCamera.value != null && mapCamera.value != camera) {
      cancelMapLocationWork()
      mapCamera.value = camera
    }
  }

  /** A fix requested for the map must not move a camera the user has already left. */
  private fun cancelMapLocationWork() {
    mapLocationJob?.cancel()
    mapLocationJob = null
    mapLocationGeneration++
    mapFollow.value = null
  }

  private fun addPlace() {
    val id = UUID.randomUUID().toString()
    written = null
    newPlaceId = id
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
    clearLocationSearch()
    showSheet(SettingsSheet.Place)
  }

  private fun openPlace(id: String) {
    val place = content().places.firstOrNull { it.id == id } ?: return
    written = null
    newPlaceId = null
    draft.value =
      PlaceDraft(
        place.id,
        place.name.limitFreeText(),
        place.type,
        place.weatherMatters,
        place.inventory,
        location = place.location,
        // A stored value different from the type default is a choice from an earlier visit.
        weatherTouched = place.weatherMatters != defaultsFor(place.type),
        inventoryNote = place.inventoryNote.orEmpty().limitInventoryNote(),
      )
    target.value = null
    query.value = ""
    clearLocationSearch()
    showSheet(SettingsSheet.Place)
  }

  // Typing edits the draft only; a blank name is a draft state that storage never sees.
  private fun rename(value: String) {
    val current = draft.value ?: return
    val name = value.limitFreeText()
    draft.value = current.copy(name = name, nameError = name.isBlank())
  }

  /**
   * Stores a pending name and note of a stored place with one write. A blank name is never stored,
   * and a blank note and a missing note are the same value. A new draft waits for Save, and a place
   * deleted under its open sheet is not written back.
   */
  private fun commitText() {
    val current = draft.value?.takeUnless { isNew(it.id) } ?: return
    val known = lastKnown(current.id) ?: return
    val name = current.name.trim()
    val renamed = name.isNotEmpty() && name != known.name
    if (renamed || current.inventoryNote.inventoryNoteOrNull() != known.inventoryNote) {
      persist(current)
    }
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

  /** Typing edits the draft only; [commitText] stores it. */
  private fun changeInventoryNote(value: String) {
    val current = draft.value ?: return
    draft.value = current.copy(inventoryNote = value.limitInventoryNote())
  }

  private fun savePlace() {
    val current = draft.value ?: return
    if (current.name.isBlank()) return
    if (isNew(current.id)) {
      write {
        places.upsert(current.asPlace(null, location = current.location))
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

  /** Both entry paths write the same rounded point; an empty location removes it. */
  private fun setLocation(value: GeoPoint?) {
    val current = draft.value ?: return
    val updated = current.copy(location = value?.let(::normalizeGeoPoint)?.roundedToTwoDecimals())
    draft.value = updated
    if (!isNew(current.id)) persist(updated)
  }

  private fun pickLocation(match: GeocodingMatch) {
    setLocation(match.location)
    clearLocationSearch()
  }

  /**
   * Saved point, then a short coarse fix (only when permission is already granted), then the locale
   * centroid. The editor opens at the fallback at once; a late fix just moves its camera.
   */
  private fun openMap(source: CurrentLocationSource?) {
    if (draft.value == null) return
    cancelSearchWork()
    cancelLocationWork()
    cancelMapLocationWork()
    locationSearch.value = LocationSearchUi.Idle
    val saved = draft.value?.location
    mapCamera.value = MapDefaults.camera(saved, cameraLocale())
    showSheet(SettingsSheet.Map)
    if (saved == null && source != null) {
      val generation = mapLocationGeneration
      mapLocationJob = scope.launch {
        val result = coarseResult(source, MAP_LOCATION_TIMEOUT_MS)
        currentCoroutineContext().ensureActive()
        if (generation != mapLocationGeneration || mapCamera.value == null) return@launch
        if (result is CurrentLocationResult.Located) {
          val fix = MapCamera(result.point, MapDefaults.CURRENT_ZOOM)
          mapCamera.value = fix
          mapFollow.value = fix
        }
      }
    }
  }

  /** A missed fix never overwrites a stored point; the editor shows the explanation instead. */
  private fun requestCurrentLocation(source: CurrentLocationSource) {
    if (locationJob?.isActive == true) return
    cancelLocationWork()
    cancelSearchWork()
    val generation = locationGeneration
    val draftId = draft.value?.id ?: return
    locationSearch.value = LocationSearchUi.CurrentLocationLoading
    locationJob = scope.launch {
      val result = coarseResult(source)
      // Cancellation is cooperative: a late fix must not land in a different draft.
      currentCoroutineContext().ensureActive()
      if (generation != locationGeneration || draft.value?.id != draftId) return@launch
      locationJob = null
      when (result) {
        is CurrentLocationResult.Located -> {
          setLocation(result.point)
          locationSearch.value = LocationSearchUi.Idle
        }
        CurrentLocationResult.PermissionDenied -> locationSearch.value = LocationSearchUi.Denied
        CurrentLocationResult.LocationOff -> locationSearch.value = LocationSearchUi.LocationOff
        CurrentLocationResult.Unavailable -> locationSearch.value = LocationSearchUi.Unavailable
      }
    }
  }

  /** Failure boundary: a broken provider must still produce an explicit outcome. */
  private suspend fun coarseResult(
    source: CurrentLocationSource,
    timeoutMs: Long = CURRENT_LOCATION_TIMEOUT_MS,
  ): CurrentLocationResult =
    try {
      source.current(timeoutMs)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: SecurityException) {
      CurrentLocationResult.PermissionDenied
    } catch (
      // Failure boundary: a broken provider must still produce an explicit outcome.
      @Suppress("TooGenericExceptionCaught") _: Exception,) {
      CurrentLocationResult.Unavailable
    }

  /** Typing waits for a pause; the new query cancels both the wait and any running request. */
  private fun search(value: String) {
    val query = value.limitFreeText()
    locationQuery.value = query
    cancelLocationWork()
    cancelSearchWork()
    val trimmed = query.trim()
    if (trimmed.length < MIN_QUERY_LENGTH) {
      locationSearch.value = LocationSearchUi.Idle
      return
    }
    launchSearch(trimmed, SEARCH_DEBOUNCE_MS)
  }

  /** IME Search and Retry send the last query at once, cancelling a pending debounce. */
  private fun submitSearch() {
    cancelLocationWork()
    cancelSearchWork()
    val trimmed = locationQuery.value.trim()
    if (trimmed.length < MIN_QUERY_LENGTH) {
      locationSearch.value = LocationSearchUi.Idle
      return
    }
    launchSearch(trimmed, 0L)
  }

  /** Only the latest query wins: an older response cannot overwrite a newer result list. */
  private fun launchSearch(trimmed: String, waitMs: Long) {
    val generation = searchGeneration
    val draftId = draft.value?.id ?: return
    locationSearch.value = LocationSearchUi.Loading
    val language = language()
    searchJob = scope.launch {
      if (waitMs > 0) {
        delay(waitMs)
        currentCoroutineContext().ensureActive()
        if (generation != searchGeneration || draft.value?.id != draftId) return@launch
      }
      val outcome =
        try {
          geocoder.search(trimmed, language)
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (
          // Failure boundary: a broken client must still produce an explicit error state.
          @Suppress("TooGenericExceptionCaught") _: Exception,) {
          GeocodingOutcome.Failed
        }
      currentCoroutineContext().ensureActive()
      if (generation != searchGeneration || draft.value?.id != draftId) return@launch
      locationSearch.value =
        when (outcome) {
          is GeocodingOutcome.Found -> LocationSearchUi.Results(outcome.matches)
          GeocodingOutcome.Empty -> LocationSearchUi.Empty
          GeocodingOutcome.Timeout,
          GeocodingOutcome.Failed -> LocationSearchUi.Error
        }
    }
  }

  private fun pick(ref: EquipmentRef) {
    when (val current = target.value ?: return) {
      PickerTarget.Carried ->
        write {
          if (ref in carried.current()) carried.remove(ref) else carried.add(ref)
        }
      is PickerTarget.Place -> {
        // Tapping an already added item must not reset its status or remove it.
        val inventory = draft.value?.inventory
        if (inventory != null && ref !in inventory) {
          editInventory { it + (ref to EquipmentStatus.Unverified) }
        }
      }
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

  /** A write that still runs counts as stored, so the same text is not written twice. */
  private fun lastKnown(id: String): Place? =
    written?.takeIf { it.id == id } ?: content().places.firstOrNull { it.id == id }

  private fun persist(value: PlaceDraft) {
    val place = value.asPlace(lastKnown(value.id), location = value.location)
    written = place
    write {
      var stored = false
      try {
        // The screen may be destroyed right after the stop that has started this write.
        withContext(NonCancellable) { places.upsert(place) }
        stored = true
      } finally {
        // A failed write is tried again by the next commit.
        if (!stored && written === place) written = null
      }
    }
  }
}
