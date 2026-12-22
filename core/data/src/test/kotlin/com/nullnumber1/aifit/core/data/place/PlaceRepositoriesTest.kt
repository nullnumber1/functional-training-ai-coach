package com.nullnumber1.aifit.core.data.place

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.checkin.RoomCheckinOptionsSource
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.SetLogEntity
import com.nullnumber1.aifit.core.data.db.WorkoutEntity
import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.inventory.RoomCarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentPoolRepository
import com.nullnumber1.aifit.core.data.workout.RoomWorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PlaceRepositoriesTest {

  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val places = RoomPlaceRepository(db.placeDao())
  private val pool: EquipmentPoolRepository = RoomEquipmentPoolRepository(db.customEquipmentDao())
  private val carried: CarriedEquipmentRepository =
    RoomCarriedEquipmentRepository(db.carriedEquipmentDao())

  @After fun close() = db.close()

  @Test
  fun `places are observed with inventory location and weather flag`() = runTest {
    assertEquals(emptyList(), places.observeAll().first())
    val place =
      Place(
        id = "park-1",
        name = "Summer park",
        type = PlaceType.OutdoorPark,
        inventory = mapOf(EquipmentRef.BuiltIn(Equipment.LowBar) to EquipmentStatus.Available),
        location = GeoPoint(55.75, 37.61),
        weatherMatters = true,
      )

    places.upsert(place)

    assertEquals(listOf(place), places.observeAll().first())
    assertEquals(place, places.get("park-1"))
    assertNull(places.get("missing"))
  }

  @Test
  fun `an inventory note is stored and a blank one becomes null`() = runTest {
    places.upsert(
      Place("gym-1", "Gym", PlaceType.Gym, inventoryNote = "One 28 kg kettlebell"),
    )
    assertEquals("One 28 kg kettlebell", places.get("gym-1")!!.inventoryNote)

    places.upsert(places.get("gym-1")!!.copy(inventoryNote = "   "))
    assertNull(places.get("gym-1")!!.inventoryNote)
  }

  @Test
  fun `upsert replaces the inventory and the last place cannot be deleted`() = runTest {
    val first = Place("home-1", "Home", PlaceType.Home)
    places.upsert(first)
    assertFailsWith<IllegalStateException> { places.delete("home-1") }

    places.upsert(
      first.copy(
        inventory = mapOf(EquipmentRef.BuiltIn(Equipment.Band) to EquipmentStatus.Available),
      ),
    )
    assertEquals(
      mapOf<EquipmentRef, EquipmentStatus>(
        EquipmentRef.BuiltIn(Equipment.Band) to EquipmentStatus.Available,
      ),
      places.get("home-1")!!.inventory,
    )

    places.upsert(Place("gym-1", "Gym", PlaceType.Gym))
    places.delete("home-1")
    assertEquals(listOf("gym-1"), places.observeAll().first().map(Place::id))
    assertEquals(PlaceType.Gym, places.firstGym()!!.type)
  }

  @Test
  fun `items are added status changed and removed`() = runTest {
    places.upsert(Place("gym-1", "Gym", PlaceType.Gym))
    val ref = EquipmentRef.Custom("sled")

    places.addItem("gym-1", ref)
    assertEquals(EquipmentStatus.Unverified, places.get("gym-1")!!.inventory[ref])
    places.setItemStatus("gym-1", ref, EquipmentStatus.Available)
    assertEquals(EquipmentStatus.Available, places.get("gym-1")!!.inventory[ref])
    places.removeItem("gym-1", ref)
    assertEquals(emptyMap<EquipmentRef, EquipmentStatus>(), places.get("gym-1")!!.inventory)
    assertFailsWith<IllegalStateException> {
      places.setItemStatus(
        "gym-1",
        EquipmentRef.BuiltIn(Equipment.Bodyweight),
        EquipmentStatus.Available,
      )
    }
  }

  @Test
  fun `pool lists built in items and adds custom items with stable ids`() = runTest {
    assertEquals(Equipment.entries.size - 1, pool.all().size)

    val first = pool.add("Outdoor Leg Press")
    val second = pool.add("Outdoor Leg Press")

    assertEquals("outdoor_leg_press", first.id)
    assertEquals("outdoor_leg_press_2", second.id)
    assertEquals(first, pool.custom().first())
    assertEquals(
      setOf(EquipmentRef.Custom(first.id), EquipmentRef.Custom(second.id)),
      pool.observe().first().filterIsInstance<EquipmentRef.Custom>().toSet(),
    )
  }

  @Test
  fun `carried equipment is added removed and replaced`() = runTest {
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    val bands = EquipmentRef.Custom("bands")

    carried.add(kettlebell)
    carried.add(bands)
    assertEquals(setOf(kettlebell, bands), carried.observe().first())
    carried.remove(kettlebell)
    assertEquals(setOf(bands), carried.current())
    carried.replaceAll(setOf(kettlebell))
    assertEquals(setOf(kettlebell), carried.current())
  }

  @Test
  fun `places are returned in creation order and an update keeps that order`() = runTest {
    val created =
      listOf(
        Place("zulu-uuid", "First", PlaceType.Gym),
        Place("alpha-uuid", "Second", PlaceType.Home),
        Place("mike-uuid", "Third", PlaceType.Outdoors),
      )
    created.forEach { places.upsert(it) }

    assertEquals(created.map(Place::id), places.observeAll().first().map(Place::id))
    assertEquals(created.map(Place::id), db.placeDao().all().map { it.id })

    places.upsert(created.first().copy(name = "Renamed"))
    assertEquals(created.map(Place::id), places.observeAll().first().map(Place::id))
  }

  @Test
  fun `carried items follow the catalog order of the pool`() = runTest {
    val source = RoomCheckinOptionsSource(places, carried, pool, RoomWorkoutRepository(db))
    val barbell = EquipmentRef.BuiltIn(Equipment.Barbell)
    val band = EquipmentRef.BuiltIn(Equipment.Band)
    val sled = pool.add("Sled")

    carried.replaceAll(setOf(EquipmentRef.Custom(sled.id), band, barbell))

    assertEquals(
      listOf(barbell, band, EquipmentRef.Custom(sled.id)),
      source.checkinOptions().carriedPool.toList(),
    )
  }

  @Test
  fun `workout place and set log distance are stored`() = runTest {
    db
      .workoutDao()
      .insert(
        WorkoutEntity(
          id = "workout-1",
          createdAt = Instant.fromEpochMilliseconds(1_796_000_000_000),
          status = WorkoutStatus.InProgress,
          checkin = null,
          plan = WorkoutPlan("Run", "Synthetic rationale.", 40, emptyList()),
          promptVersion = 1,
          completedAt = null,
          completedBlocks = emptySet(),
          placeId = "park-1",
        ),
      )
    db
      .workoutLogDao()
      .upsertSetLog(
        SetLogEntity("workout-1", 0, 0, 0, null, null, 120, true, 450.0),
      )

    assertEquals("park-1", db.workoutDao().get("workout-1")!!.workout.placeId)
    db.openHelper.writableDatabase
      .query("SELECT `distance_m` FROM `set_log` WHERE `workout_id` = 'workout-1'")
      .use { cursor ->
        assertEquals(1, cursor.count)
        cursor.moveToFirst()
        assertEquals(450.0, cursor.getDouble(0))
      }
  }

  @Test
  fun `checkin options collect places carried pool custom names and history`() = runTest {
    val source = RoomCheckinOptionsSource(places, carried, pool, RoomWorkoutRepository(db))
    places.upsert(Place("home", "Home", PlaceType.Home))
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    carried.add(bands)
    val custom = pool.add("Outdoor leg press")

    val options = source.checkinOptions()

    assertEquals(listOf("home"), options.places.map { it.id })
    assertEquals(setOf(bands), options.carriedPool)
    assertEquals(custom.name, options.customNames[custom.id])
    assertEquals(emptyList(), options.workouts)
  }
}
