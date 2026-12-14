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
import com.nullnumber1.aifit.core.model.history.Checkin
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomWorkoutRussianPlanTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val at = Instant.fromEpochMilliseconds(1_796_000_000_000L)
  private val repo =
    RoomWorkoutRepository(
      db,
      clock =
        object : Clock {
          override fun now(): Instant = at
        },
    ) {
      "w1"
    }

  @After fun close() = db.close()

  @Test
  fun `a plan with russian text round trips through Room`() = runTest {
    val plan =
      WorkoutPlan(
        title = "Силовая тренировка",
        rationale = "Обоснование на русском языке.",
        estimatedMinutes = 40,
        blocks =
          listOf(
            Block(
              kind = BlockKind.Strength,
              format = BlockFormat.Sets,
              timer = TimerSpec(null, null, null, null, null, null),
              items =
                listOf(Item("squat", null, 3, 8, null, null, null, null, null, "Спина прямая.")),
              note = "Начните с разминки.",
            ),
          ),
      )

    val id = repo.createGenerated(plan, Checkin(40, 4, emptyList(), null), 8, at)

    assertEquals(plan, repo.get(id)?.plan)
  }
}
