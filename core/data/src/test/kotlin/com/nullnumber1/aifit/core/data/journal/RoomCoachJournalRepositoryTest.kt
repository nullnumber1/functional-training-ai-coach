package com.nullnumber1.aifit.core.data.journal

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomCoachJournalRepositoryTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val repo = RoomCoachJournalRepository(db.coachJournalDao())

  @After fun close() = db.close()

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)

  private fun entry(text: String, minute: Int, covered: Int) =
    CoachJournalEntry(text, at(minute), covered)

  @Test
  fun `latest follows created time while history stays in ascending order`() = runTest {
    val oldest = entry("oldest", 0, 1)
    val middle = entry("middle", 5, 2)
    val newest = entry("newest", 10, 3)

    repo.save(newest)
    repo.save(oldest)
    repo.save(middle)

    assertEquals(newest, repo.latest())
    assertEquals(newest, repo.observeLatest().first())
    assertEquals(listOf(oldest, middle, newest), repo.all())
  }

  @Test
  fun `save appends an entry instead of replacing the previous one`() = runTest {
    val first = entry("first", 0, 1)
    val second = entry("second", 10, 2)
    repo.save(first)
    repo.save(second)

    assertEquals(listOf(first, second), repo.all())
    assertEquals(second, repo.latest())
  }

  @Test
  fun `replaceAll swaps the whole history and can clear it`() = runTest {
    repo.save(entry("old", 0, 1))
    val imported = listOf(entry("imported-first", 10, 2), entry("imported-last", 20, 3))

    repo.replaceAll(imported)

    assertEquals(imported, repo.all())
    assertEquals(imported.last(), repo.latest())
    assertEquals(imported.last(), repo.observeLatest().first())

    repo.replaceAll(emptyList())

    assertEquals(emptyList(), repo.all())
    assertNull(repo.latest())
    assertNull(repo.observeLatest().first())
  }
}
