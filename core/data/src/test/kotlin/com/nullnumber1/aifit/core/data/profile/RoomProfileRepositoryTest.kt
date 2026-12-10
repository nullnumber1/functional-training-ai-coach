package com.nullnumber1.aifit.core.data.profile

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomProfileRepositoryTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val repo = RoomProfileRepository(db.profileDao())

  @After fun close() = db.close()

  @Test
  fun `profile is absent until saved and observers see the saved value`() = runTest {
    assertNull(repo.get())
    assertNull(repo.observe().first())

    val profile = Profile("Synthetic seed.", 2)
    repo.save(profile)

    assertEquals(profile, repo.get())
    assertEquals(profile, repo.observe().first())
  }

  @Test
  fun `save overwrites the single row`() = runTest {
    repo.save(Profile("first seed", 1))
    val second = Profile("second seed", 3)
    repo.save(second)

    assertEquals(second, repo.get())
    assertEquals(second, repo.observe().first())
    db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM profile").use { cursor ->
      cursor.moveToFirst()
      assertEquals(1, cursor.getInt(0))
    }
  }
}
