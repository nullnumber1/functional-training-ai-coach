package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** The legacy bridge reads and writes the first gym place, not a global table. */
class RoomEquipmentRepositoryTest {

  private val places = FakePlaces()
  private val repository =
    // The deprecation is intentional: this test pins the old API's behavior during the migration.
    @Suppress("DEPRECATION") RoomEquipmentRepository(places)

  @Test
  fun `the gym starts from its own set without outdoor-only items`() = runTest {
    // Explicit F2 table: the other pool items are never preloaded into the gym.
    val expected =
      mapOf(
        Equipment.Barbell to EquipmentStatus.Available,
        Equipment.Dumbbell to EquipmentStatus.Available,
        Equipment.Kettlebell to EquipmentStatus.Available,
        Equipment.PullUpBar to EquipmentStatus.Available,
        Equipment.Box to EquipmentStatus.Available,
        Equipment.MedicineBall to EquipmentStatus.Available,
        Equipment.Rower to EquipmentStatus.Available,
        Equipment.SkiErg to EquipmentStatus.Available,
        Equipment.AirBike to EquipmentStatus.Available,
        Equipment.AirRunner to EquipmentStatus.Available,
        Equipment.JumpRope to EquipmentStatus.Available,
        Equipment.Rings to EquipmentStatus.Unverified,
        Equipment.WallBall to EquipmentStatus.Unverified,
        Equipment.Bench to EquipmentStatus.Unverified,
        Equipment.Cable to EquipmentStatus.Unverified,
        Equipment.Band to EquipmentStatus.Unverified,
      )

    assertEquals(expected, repository.current())
    assertEquals(expected, repository.observe().first())

    repository.setStatus(Equipment.Barbell, EquipmentStatus.Available)

    assertEquals(
      expected.keys.map { EquipmentRef.BuiltIn(it) }.toSet(),
      places.get(DefaultInventory.GYM_ID)!!.inventory.keys,
    )
  }

  @Test
  fun `status of a new pool item is written and read back`() = runTest {
    repository.setStatus(Equipment.Treadmill, EquipmentStatus.Available)

    assertEquals(EquipmentStatus.Available, repository.current()[Equipment.Treadmill])
    assertEquals(EquipmentStatus.Available, repository.observe().first()[Equipment.Treadmill])
    assertEquals(
      EquipmentStatus.Available,
      places.get(DefaultInventory.GYM_ID)!!.inventory[EquipmentRef.BuiltIn(Equipment.Treadmill)],
    )
  }

  @Test
  fun `setStatus overrides defaults on the first gym place and stays observable`() = runTest {
    places.upsert(place("a-home", PlaceType.Home))
    places.upsert(place("b-gym", PlaceType.Gym))

    repository.setStatus(Equipment.Barbell, EquipmentStatus.Missing)
    repository.setStatus(Equipment.Rings, EquipmentStatus.Available)

    assertEquals(EquipmentStatus.Missing, repository.current()[Equipment.Barbell])
    assertEquals(EquipmentStatus.Available, repository.observe().first()[Equipment.Rings])
    assertEquals(
      EquipmentStatus.Available,
      places.get("a-home")!!.inventory[EquipmentRef.BuiltIn(Equipment.Barbell)],
    )
  }

  @Test
  fun `first write creates a gym with the default set`() = runTest {
    repository.setStatus(Equipment.Barbell, EquipmentStatus.Missing)

    assertEquals(1, places.all.size)
    assertEquals(PlaceType.Gym, places.all.single().type)
    assertEquals(DefaultInventory.statuses.size, places.all.single().inventory.size)
    assertEquals(EquipmentStatus.Missing, repository.current()[Equipment.Barbell])
  }

  @Test
  fun `replaceAll keeps custom and explicitly stored items and resets the gym set`() = runTest {
    val custom = EquipmentRef.Custom("outdoor_leg_press")
    places.upsert(
      place("gym", PlaceType.Gym)
        .copy(
          inventory = mapOf(custom to EquipmentStatus.Available),
        ),
    )
    repository.setStatus(Equipment.Treadmill, EquipmentStatus.Available)

    repository.replaceAll(
      mapOf(
        Equipment.Dumbbell to EquipmentStatus.Missing,
        Equipment.Rings to EquipmentStatus.Available,
      ),
    )

    assertEquals(
      DefaultInventory.statuses +
        mapOf(
          Equipment.Dumbbell to EquipmentStatus.Missing,
          Equipment.Rings to EquipmentStatus.Available,
          // Stored explicitly before the import; replaceAll must keep it.
          Equipment.Treadmill to EquipmentStatus.Available,
        ),
      repository.current(),
    )
    assertEquals(
      EquipmentStatus.Available,
      places.get("gym")!!.inventory[custom],
    )
  }

  @Test
  fun `bodyweight is never written`() = runTest {
    assertFailsWith<IllegalArgumentException> {
      repository.setStatus(Equipment.Bodyweight, EquipmentStatus.Missing)
    }
    assertFailsWith<IllegalArgumentException> {
      repository.replaceAll(mapOf(Equipment.Bodyweight to EquipmentStatus.Missing))
    }
    assertEquals(emptyList(), places.all)
  }

  private fun place(id: String, type: PlaceType) =
    Place(
      id = id,
      name = id,
      type = type,
      inventory =
        DefaultInventory.statuses.mapKeys {
          EquipmentRef.BuiltIn(it.key)
        },
    )

  /** In-memory port: same ordering as the Room query (id) and a live flow for observers. */
  private class FakePlaces : PlaceRepository {
    private val state = MutableStateFlow<List<Place>>(emptyList())
    val all: List<Place>
      get() = state.value

    override fun observeAll(): Flow<List<Place>> = state

    override suspend fun get(id: String) = all.firstOrNull { it.id == id }

    override suspend fun firstGym() = all.firstOrNull { it.type == PlaceType.Gym }

    override suspend fun upsert(place: Place) {
      state.value = (all.filterNot { it.id == place.id } + place).sortedBy(Place::id)
    }

    override suspend fun delete(id: String) {
      state.value = all.filterNot { it.id == id }
    }

    override suspend fun setItemStatus(
      placeId: String,
      ref: EquipmentRef,
      status: EquipmentStatus,
    ) {
      val place = get(placeId) ?: error("Unknown place")
      upsert(place.copy(inventory = place.inventory + (ref to status)))
    }

    override suspend fun addItem(placeId: String, ref: EquipmentRef, status: EquipmentStatus) =
      setItemStatus(placeId, ref, status)

    override suspend fun removeItem(placeId: String, ref: EquipmentRef) {
      val place = get(placeId) ?: error("Unknown place")
      upsert(place.copy(inventory = place.inventory - ref))
    }
  }
}
