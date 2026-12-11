package com.nullnumber1.aifit.core.data.inventory

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F2: onboarding writes the gym set, not the whole equipment pool, into the seeded gym. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomEquipmentRepositoryFreshInstallTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .addCallback(AifitDatabase.CREATE_GYM)
      .allowMainThreadQueries()
      .build()
  private val places = RoomPlaceRepository(db.placeDao())
  private val equipment =
    // The legacy API is what onboarding and settings still inject.
    @Suppress("DEPRECATION") RoomEquipmentRepository(places)

  @After fun close() = db.close()

  @Test
  fun `onboarding replacement keeps the gym set of a fresh database`() = runTest {
    val onboarding =
      Equipment.entries.associateWith { EquipmentStatus.Unverified } +
        mapOf(
          Equipment.Barbell to EquipmentStatus.Available,
          Equipment.Rower to EquipmentStatus.Missing,
          Equipment.Treadmill to EquipmentStatus.Available,
        )

    equipment.replaceAll(onboarding - Equipment.Bodyweight)

    val expectedRefs = DefaultInventory.statuses.keys.map { EquipmentRef.BuiltIn(it) }.toSet()
    val gym = places.get(DefaultInventory.GYM_ID)!!
    assertEquals(expectedRefs, gym.inventory.keys)
    assertEquals(DefaultInventory.statuses.keys, equipment.current().keys)
    assertEquals(EquipmentStatus.Available, gym.inventory[EquipmentRef.BuiltIn(Equipment.Barbell)])
    assertEquals(EquipmentStatus.Missing, gym.inventory[EquipmentRef.BuiltIn(Equipment.Rower)])
    assertFalse(Equipment.Treadmill in equipment.current())
  }
}
