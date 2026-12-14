package com.nullnumber1.aifit.core.data.checkin

import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutQueries
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.model.history.CheckinOptionsSource
import com.nullnumber1.aifit.core.model.inPoolOrder
import kotlinx.coroutines.flow.first

/** One snapshot of the data a check-in edits, read from the repositories that own it (F3, F17). */
class RoomCheckinOptionsSource(
  private val places: PlaceRepository,
  private val carried: CarriedEquipmentRepository,
  private val pool: EquipmentPoolRepository,
  private val workouts: WorkoutQueries,
) : CheckinOptionsSource {
  override suspend fun checkinOptions(): CheckinOptions =
    CheckinOptions(
      places = places.observeAll().first(),
      carriedPool =
        carried.current().inPoolOrder(DefaultInventory.displayOrder(pool.all())).toSet(),
      customNames = pool.custom().associate { it.id to it.name },
      workouts = workouts.all(),
    )
}
