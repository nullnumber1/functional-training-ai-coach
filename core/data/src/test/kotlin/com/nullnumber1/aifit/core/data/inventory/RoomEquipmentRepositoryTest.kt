package com.nullnumber1.aifit.core.data.inventory

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomEquipmentRepositoryTest {

  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val dao = db.equipmentDao()
  private val repository = RoomEquipmentRepository(dao)

  @After fun close() = db.close()

  @Test
  fun `every equipment except bodyweight has a default status`() = runTest {
    // Explicit F2 table: comparing with DefaultInventory would not catch swapped statuses.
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
    assertEquals(repository.current(), repository.observe().first())
  }

  @Test
  fun `setStatus overrides defaults and stays observable`() = runTest {
    repository.setStatus(Equipment.Barbell, EquipmentStatus.Missing)
    repository.setStatus(Equipment.Rings, EquipmentStatus.Available)

    assertEquals(EquipmentStatus.Missing, repository.current()[Equipment.Barbell])
    assertEquals(EquipmentStatus.Available, repository.observe().first()[Equipment.Rings])
    assertEquals(DefaultInventory.statuses.size, repository.current().size)
  }

  @Test
  fun `bodyweight is never written`() = runTest {
    assertFailsWith<IllegalArgumentException> {
      repository.setStatus(Equipment.Bodyweight, EquipmentStatus.Missing)
    }
    assertFailsWith<IllegalArgumentException> {
      repository.replaceAll(mapOf(Equipment.Bodyweight to EquipmentStatus.Missing))
    }

    assertEquals(emptyList(), dao.all())
  }

  @Test
  fun `replaceAll clears old rows and fills missing entries with defaults`() = runTest {
    repository.setStatus(Equipment.Barbell, EquipmentStatus.Missing)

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
        ),
      repository.current(),
    )
    assertEquals(2, dao.all().size)
  }
}
