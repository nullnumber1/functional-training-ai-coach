package com.nullnumber1.aifit.core.model

import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Id of the place created by the v3 migration. */
const val DEFAULT_PLACE_ID = "gym"

/** Stored name of the default place; a renamed place keeps its own name instead. */
const val DEFAULT_PLACE_NAME = "Gym"

/**
 * Where a workout happens (F17). The type only suggests equipment and tells the AI about weather.
 */
@Serializable
enum class PlaceType {
  @SerialName("gym") Gym,
  @SerialName("home") Home,
  @SerialName("outdoors") Outdoors,
  @SerialName("outdoor_park") OutdoorPark,
}

/** Weather, surface and light matter outdoors; gym and home are indoors. */
val PlaceType.isOutdoors: Boolean
  get() = this == PlaceType.Outdoors || this == PlaceType.OutdoorPark

/** Readable type shown to the model; no raw id or coordinate ever leaves the device. */
val PlaceType.displayName: String
  get() =
    when (this) {
      PlaceType.Gym -> "gym"
      PlaceType.Home -> "home"
      PlaceType.Outdoors -> "outdoors"
      PlaceType.OutdoorPark -> "outdoor park"
    }

/** Optional coarse location of a place (F17). */
@Serializable data class GeoPoint(val lat: Double, val lon: Double)

private const val DECIMAL_PLACES = 2

/** A stored point is rounded HALF_UP to about a kilometre, without a negative zero (F17). */
fun GeoPoint.roundedToTwoDecimals(): GeoPoint = GeoPoint(halfUp(lat), halfUp(lon))

private fun halfUp(value: Double): Double {
  val rounded = BigDecimal.valueOf(value).setScale(DECIMAL_PLACES, RoundingMode.HALF_UP).toDouble()
  return if (rounded == 0.0) 0.0 else rounded
}

/** One place with its own inventory (F2). Bodyweight is implied and never part of [inventory]. */
@Serializable
data class Place(
  val id: String,
  val name: String,
  val type: PlaceType,
  val inventory: Map<EquipmentRef, EquipmentStatus> = emptyMap(),
  val location: GeoPoint? = null,
  val weatherMatters: Boolean = false,
  /** Free-text note about counts, weights and limits of the equipment here (F2). */
  val inventoryNote: String? = null,
)

/** A blank note is no note: storage keeps null and the AI gets no line for it (F2). */
fun String?.inventoryNoteOrNull(): String? = this?.limitInventoryNote()?.takeIf { it.isNotBlank() }

/** A run can be prescribed or started here when the inventory has a route or a treadmill (F18). */
fun Place.supportsRunning(): Boolean =
  inventory.keys.any { ref ->
    ref is EquipmentRef.BuiltIn &&
      (ref.equipment == Equipment.RunningRoute || ref.equipment == Equipment.Treadmill)
  }

/** Five starting suggestions per place type from F2; the type never restricts the pool. */
fun suggestionsFor(type: PlaceType): List<EquipmentRef> {
  fun builtIn(equipment: Equipment) = EquipmentRef.BuiltIn(equipment)
  return when (type) {
    PlaceType.Gym ->
      listOf(
        builtIn(Equipment.Barbell),
        builtIn(Equipment.Dumbbell),
        builtIn(Equipment.Kettlebell),
        builtIn(Equipment.PullUpBar),
        builtIn(Equipment.Rower),
      )
    PlaceType.Home ->
      listOf(
        builtIn(Equipment.Dumbbell),
        builtIn(Equipment.Kettlebell),
        builtIn(Equipment.Band),
        builtIn(Equipment.PullUpBar),
        builtIn(Equipment.JumpRope),
      )
    PlaceType.Outdoors ->
      listOf(
        builtIn(Equipment.RunningRoute),
        builtIn(Equipment.PullUpBar),
        builtIn(Equipment.ParallelBars),
        builtIn(Equipment.Band),
        builtIn(Equipment.Kettlebell),
      )
    PlaceType.OutdoorPark ->
      listOf(
        builtIn(Equipment.PullUpBar),
        builtIn(Equipment.ParallelBars),
        builtIn(Equipment.MonkeyBars),
        builtIn(Equipment.LowBar),
        builtIn(Equipment.Bench),
      )
  }
}
