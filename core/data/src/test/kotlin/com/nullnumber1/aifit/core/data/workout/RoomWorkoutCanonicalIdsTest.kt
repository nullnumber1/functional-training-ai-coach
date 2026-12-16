package com.nullnumber1.aifit.core.data.workout

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Stored workouts keep their old ids on disk but expose one canonical movement on read. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomWorkoutCanonicalIdsTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val repo = RoomWorkoutRepository(db, clock = TestClock(at(0))) { "w1" }

  @After fun close() = db.close()

  @Test
  fun `a stored merged id is canonical on read and still accepts an edit`() = runTest {
    val item = Item("Running_Treadmill", null, 3, 10, null, null, null, null, null, null)
    val plan =
      WorkoutPlan(
        title = "merged",
        rationale = "Synthetic plan.",
        estimatedMinutes = 40,
        blocks =
          listOf(
            Block(
              kind = BlockKind.Strength,
              format = BlockFormat.Sets,
              timer = TimerSpec(null, null, null, null, null, null),
              items = listOf(item),
              note = null,
            ),
          ),
      )
    val id = repo.createGenerated(plan, null, 1, at(0))

    val loaded = repo.get(id)!!
    assertEquals("treadmill_run", loaded.plan.blocks[0].items[0].exerciseId)
    assertEquals(
      "Running_Treadmill",
      db.workoutDao().get(id)!!.workout.plan.blocks[0].items[0].exerciseId,
    )

    val after =
      loaded.plan.copy(
        blocks =
          loaded.plan.blocks.map { block ->
            block.copy(items = block.items.map { it.copy(reps = 12) })
          },
      )
    repo.applyEdit(id, Edit(at(1), EditSource.Manual, null, loaded.plan, after))
    assertEquals(12, repo.get(id)!!.plan.blocks[0].items[0].reps)
  }

  private class TestClock(private val now: Instant) : Clock {
    override fun now(): Instant = now
  }

  private fun at(minute: Int) = Instant.fromEpochMilliseconds(1_796_000_000_000L + minute * 60_000L)
}
