package com.nullnumber1.aifit.core.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.data.catalog.RoomCatalogRepository
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.CustomEquipmentEntity
import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.inventory.RoomCarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentPoolRepository
import com.nullnumber1.aifit.core.data.journal.RoomCoachJournalRepository
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.data.profile.RoomProfileRepository
import com.nullnumber1.aifit.core.data.workout.RoomWorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F15: places, custom pool items and carried equipment travel with the history. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomBackupPlacesTest {
  private val exportedAt = Instant.parse("2026-12-06T10:00:00Z")
  private val gymId = DefaultInventory.GYM_ID
  private val oldGymId = "old-gym"
  private val parkId = "park"
  private val customItemId = "synthetic_sled"
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val workouts = RoomWorkoutRepository(db) { "workout-1" }
  private val places = RoomPlaceRepository(db.placeDao())
  private val pool = RoomEquipmentPoolRepository(db.customEquipmentDao())
  private val carried = RoomCarriedEquipmentRepository(db.carriedEquipmentDao())
  private val profile = RoomProfileRepository(db.profileDao())
  private val journal = RoomCoachJournalRepository(db.coachJournalDao())
  private val catalog =
    RoomCatalogRepository(
      listOf(
        CatalogSource(
          AssetOpener {
            DbJson.encodeToString(
                listOf(
                  Exercise(
                    ExerciseId("asset_squat"),
                    "Asset squat",
                    MovementPattern.Squat,
                    listOf(Equipment.Bodyweight),
                  ),
                ),
              )
              .byteInputStream()
          },
        ),
      ),
      db.catalogDao(),
      UnconfinedTestDispatcher(),
    )
  private val service =
    RoomBackupService(db, workouts, catalog, profile, journal, FixedClock(exportedAt))
  private val barbell = EquipmentRef.BuiltIn(Equipment.Barbell)
  private val pullUpBar = EquipmentRef.BuiltIn(Equipment.PullUpBar)
  private val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
  private val customRef = EquipmentRef.Custom(customItemId)
  private val parkNote = "Only light sandbags, the ceiling is low"

  @After fun close() = db.close()

  private class FixedClock(private val instant: Instant) : Clock {
    override fun now(): Instant = instant
  }

  private fun plan() =
    WorkoutPlan(
      title = "Synthetic session",
      rationale = "Synthetic rationale.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(
            BlockKind.Strength,
            BlockFormat.Sets,
            TimerSpec(null, null, null, null, null, null),
            listOf(Item("asset_squat", null, 3, 8, null, null, null, null, null, null)),
            null,
          ),
        ),
    )

  private suspend fun seed() {
    db.customEquipmentDao().upsert(CustomEquipmentEntity(customItemId, "Sled"))
    places.upsert(
      Place(
        oldGymId,
        "Gym",
        PlaceType.Gym,
        mapOf(barbell to EquipmentStatus.Available, customRef to EquipmentStatus.Unverified),
        null,
        false,
      ),
    )
    places.upsert(
      Place(
        parkId,
        "Park",
        PlaceType.OutdoorPark,
        mapOf(pullUpBar to EquipmentStatus.Available),
        GeoPoint(55.0, 37.0),
        true,
        inventoryNote = parkNote,
      ),
    )
    carried.replaceAll(setOf(customRef, kettlebell))
    val id = workouts.createGenerated(plan(), Checkin(40, 4, emptyList(), null), 3, exportedAt)
    val entity = requireNotNull(db.workoutDao().get(id)).workout
    db.workoutDao().update(entity.copy(placeId = parkId))
  }

  private suspend fun clear() {
    workouts.replaceAll(emptyList())
    carried.replaceAll(emptySet())
    db.placeDao().all().forEach { db.placeDao().delete(it.id) }
    db.openHelper.writableDatabase.execSQL("DELETE FROM `custom_equipment`")
  }

  private data class Snapshot(
    val places: List<Place>,
    val customPool: List<CustomEquipment>,
    val carried: Set<EquipmentRef>,
    val workouts: List<WorkoutRecord>,
    val workoutPlaces: List<String?>,
  )

  private suspend fun snapshot() =
    Snapshot(
      places.observeAll().first(),
      pool.custom().filter { it.id == customItemId },
      carried.current(),
      workouts.all(),
      db.workoutDao().all().map { it.workout.placeId },
    )

  private fun rootOf(text: String): JsonObject = DbJson.parseToJsonElement(text).jsonObject

  private suspend fun legacyFile(): String {
    val root = rootOf(service.export())
    val legacyEquipment =
      JsonArray(
        listOf(
            "barbell" to "available",
            "kettlebell" to "missing",
            "rings" to "available",
          )
          .map { (equipment, status) ->
            JsonObject(
              mapOf("equipment" to JsonPrimitive(equipment), "status" to JsonPrimitive(status)),
            )
          },
      )
    val workouts =
      JsonArray(
        root.getValue("workouts").jsonArray.map { record ->
          JsonObject(record.jsonObject.toMap() - "place_id")
        },
      )
    return JsonObject(
        root.toMap() - setOf("places", "custom_equipment", "carried_equipment") +
          mapOf(
            "schema_version" to JsonPrimitive(1),
            "equipment" to legacyEquipment,
            "workouts" to workouts,
          ),
      )
      .toString()
  }

  @Test
  fun `export carries places custom pool items carried equipment and workout place ids`() =
    runTest {
      seed()
      val root = rootOf(service.export())

      assertEquals(
        setOf(
          "schema_version",
          "exported_at",
          "profile",
          "places",
          "custom_equipment",
          "carried_equipment",
          "custom_exercises",
          "workouts",
          "journal",
        ),
        root.keys,
      )
      assertEquals("3", root.getValue("schema_version").toString())
      val places = root.getValue("places").jsonArray.map { it.jsonObject }
      assertEquals(
        setOf(oldGymId, parkId),
        places.map { it.getValue("id").jsonPrimitive.content }.toSet(),
      )
      val park = places.single { it.getValue("id").jsonPrimitive.content == parkId }
      assertEquals("Park", park.getValue("name").jsonPrimitive.content)
      assertEquals("outdoor_park", park.getValue("type").jsonPrimitive.content)
      assertEquals("true", park.getValue("weatherMatters").toString())
      assertEquals(parkNote, park.getValue("inventoryNote").jsonPrimitive.content)
      assertEquals(
        55.0,
        park.getValue("location").jsonObject.getValue("lat").jsonPrimitive.content.toDouble(),
      )
      assertTrue(park.getValue("inventory").jsonObject.isNotEmpty())
      assertEquals(
        listOf(customItemId),
        root.getValue("custom_equipment").jsonArray.map {
          it.jsonObject.getValue("id").jsonPrimitive.content
        },
      )
      assertEquals(
        setOf(customRef.asText(), kettlebell.asText()),
        root.getValue("carried_equipment").jsonArray.map { it.jsonPrimitive.content }.toSet(),
      )
      assertEquals(
        listOf(parkId),
        root.getValue("workouts").jsonArray.map {
          it.jsonObject.getValue("place_id").jsonPrimitive.content
        },
      )
    }

  @Test
  fun `version one import creates gym from legacy equipment and assigns every workout`() = runTest {
    seed()
    val file = legacyFile()
    // The device has another gym id, a second place, a custom item and a carried selection.
    assertEquals(setOf(oldGymId, parkId), places.observeAll().first().map(Place::id).toSet())
    assertEquals(listOf(customItemId), pool.custom().map(CustomEquipment::id))
    assertEquals(setOf(customRef, kettlebell), carried.current())
    assertEquals(listOf(parkId), db.workoutDao().all().map { it.workout.placeId })

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 0, journalEntries = 0),
      service.import(file),
    )
    val gym = places.observeAll().first().single()
    assertEquals(gymId, gym.id)
    assertEquals("Gym", gym.name)
    assertEquals(PlaceType.Gym, gym.type)
    assertEquals(EquipmentStatus.Available, gym.inventory[barbell])
    assertEquals(EquipmentStatus.Missing, gym.inventory[kettlebell])
    assertEquals(EquipmentStatus.Available, gym.inventory[EquipmentRef.BuiltIn(Equipment.Rings)])
    assertEquals(DefaultInventory.statuses.size, gym.inventory.size)
    assertEquals(
      EquipmentStatus.Unverified,
      gym.inventory[EquipmentRef.BuiltIn(Equipment.Cable)],
    )
    assertEquals(listOf(gymId), db.workoutDao().all().map { it.workout.placeId })
    assertTrue(pool.custom().isEmpty())
    assertTrue(carried.current().isEmpty())
  }

  @Test
  fun `an inventory note round trips and an older file without it imports null`() = runTest {
    seed()
    val exported = service.export()
    clear()

    assertEquals(
      ImportResult.Imported(workouts = 1, customExercises = 0, journalEntries = 0),
      service.import(exported),
    )
    assertEquals(parkNote, places.get(parkId)!!.inventoryNote)

    service.import(withoutInventoryNotes(exported))
    assertNull(places.get(parkId)!!.inventoryNote)
  }

  /** A file written before the note existed: the field is simply absent. */
  private fun withoutInventoryNotes(text: String): String {
    val root = rootOf(text)
    val places =
      JsonArray(
        root.getValue("places").jsonArray.map { place ->
          JsonObject(place.jsonObject.toMap() - "inventoryNote")
        },
      )
    return JsonObject(root.toMap() + ("places" to places)).toString()
  }

  @Test
  fun `round trip restores two places a custom pool item carried items and workout places`() =
    runTest {
      seed()
      val before = snapshot()
      val exported = service.export()
      clear()
      assertNotEquals(before, snapshot())

      assertEquals(
        ImportResult.Imported(workouts = 1, customExercises = 0, journalEntries = 0),
        service.import(exported),
      )
      assertEquals(before, snapshot())
      assertEquals(exported, service.export())
      assertEquals(WorkoutStatus.Generated, workouts.all().single().status)
    }
}
