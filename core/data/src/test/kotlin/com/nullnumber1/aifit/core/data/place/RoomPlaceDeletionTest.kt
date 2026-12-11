package com.nullnumber1.aifit.core.data.place

import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.WorkoutEntity
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F17: deleting a place detaches its workouts in one transaction and keeps at least one place. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomPlaceDeletionTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .addCallback(AifitDatabase.CREATE_GYM)
      .allowMainThreadQueries()
      .build()
  private val places = RoomPlaceRepository(db.placeDao())

  @After fun close() = db.close()

  private suspend fun saveWorkout(id: String, placeId: String?) {
    db
      .workoutDao()
      .insert(
        WorkoutEntity(
          id = id,
          createdAt = Instant.fromEpochMilliseconds(1_796_000_000_000),
          status = WorkoutStatus.Generated,
          checkin = null,
          plan = WorkoutPlan("Synthetic session", "Synthetic rationale.", 40, emptyList()),
          promptVersion = 1,
          completedAt = null,
          completedBlocks = emptySet(),
          placeId = placeId,
        ),
      )
  }

  private fun home() =
    Place(
      id = "home",
      name = "Home",
      type = PlaceType.Home,
      inventory = mapOf(EquipmentRef.BuiltIn(Equipment.Band) to EquipmentStatus.Available),
    )

  @Test
  fun `deleting a place clears its workouts and removes its inventory`() = runTest {
    places.upsert(home())
    saveWorkout("gym-workout", DefaultInventory.GYM_ID)
    saveWorkout("home-workout", "home")

    places.delete("home")

    assertEquals(listOf(DefaultInventory.GYM_ID), places.observeAll().first().map { it.id })
    assertNull(db.workoutDao().get("home-workout")!!.workout.placeId)
    assertEquals(DefaultInventory.GYM_ID, db.workoutDao().get("gym-workout")!!.workout.placeId)
    assertEquals(emptyList(), db.placeDao().items("home"))
  }

  @Test
  fun `deleting the last place fails and leaves rows untouched`() = runTest {
    val gym = places.get(DefaultInventory.GYM_ID)!!
    saveWorkout("only-workout", DefaultInventory.GYM_ID)

    assertFailsWith<IllegalStateException> { places.delete(DefaultInventory.GYM_ID) }

    assertEquals(gym, places.get(DefaultInventory.GYM_ID))
    assertEquals(DefaultInventory.GYM_ID, db.workoutDao().get("only-workout")!!.workout.placeId)
    assertEquals(
      DefaultInventory.statuses.size,
      db.placeDao().items(DefaultInventory.GYM_ID).size,
    )
  }

  @Test
  fun `a failed place delete rolls back the workout update`() = runTest {
    places.upsert(home())
    saveWorkout("home-workout", "home")
    db.openHelper.writableDatabase.execSQL(
      "CREATE TRIGGER reject_home_delete BEFORE DELETE ON `place` " +
        "WHEN OLD.id = 'home' BEGIN SELECT RAISE(ABORT, 'synthetic conflict'); END",
    )

    assertFailsWith<SQLiteException> { places.delete("home") }

    assertEquals("home", db.workoutDao().get("home-workout")!!.workout.placeId)
    assertNotNull(places.get("home"))
    assertEquals(1, db.placeDao().items("home").size)
  }
}
