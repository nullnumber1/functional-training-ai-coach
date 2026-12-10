package com.nullnumber1.aifit.core.data.usecase

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.data.catalog.RoomCatalogRepository
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.data.db.RoomDbTransaction
import com.nullnumber1.aifit.core.data.workout.RoomWorkoutRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Verifies that a failed plan edit rolls back the catalog insert in one real Room transaction. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ConfirmNewExerciseRoomTest {
  private val at = Instant.parse("2026-12-06T09:00:00Z")
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private val catalog =
    RoomCatalogRepository(
      listOf(
        CatalogSource(
          AssetOpener { DbJson.encodeToString(emptyList<Exercise>()).byteInputStream() },
        ),
      ),
      db.catalogDao(),
      UnconfinedTestDispatcher(),
      clock = FixedClock(at),
    )

  @After fun close() = db.close()

  @Test
  fun `a rejected plan edit rolls the custom exercise back`() = runTest {
    val plan = plan()
    val workouts = RoomWorkoutRepository(db, clock = FixedClock(at)) { "w1" }
    val id = workouts.createGenerated(plan, null, 1, at)
    val failing =
      object : WorkoutRepository by workouts {
        override suspend fun applyEdit(id: String, edit: Edit): Unit =
          error("synthetic edit failure")
      }
    val confirmer = ConfirmNewExercise(failing, catalog, FixedClock(at), RoomDbTransaction(db))

    assertFailsWith<IllegalStateException> { confirmer.confirm(id, 0, 0) }

    assertTrue(catalog.custom().isEmpty())
    assertTrue(workouts.get(id)?.plan == plan)
  }

  @Test
  fun `a successful confirmation commits both writes through the real room transaction`() =
    runTest {
      val workouts = RoomWorkoutRepository(db, clock = FixedClock(at)) { "w1" }
      val id = workouts.createGenerated(plan(), null, 1, at)
      val confirmer = ConfirmNewExercise(workouts, catalog, FixedClock(at), RoomDbTransaction(db))

      val customId = confirmer.confirm(id, 0, 0)

      assertEquals(customId, catalog.custom().single().id)
      val record = checkNotNull(workouts.get(id))
      assertEquals(1, record.edits.size)
      assertEquals(customId.value, record.plan.blocks[0].items[0].exerciseId)
    }

  private fun newExercise() =
    NewExercise(
      name = "Box Jump",
      pattern = MovementPattern.Cardio,
      equipment = listOf(Equipment.Box),
      description = "Synthetic instruction.",
    )

  private fun plan() =
    WorkoutPlan(
      title = "Synthetic plan",
      rationale = "Synthetic rationale.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(
            kind = BlockKind.Strength,
            format = BlockFormat.Sets,
            timer = TimerSpec(null, null, null, null, null, 3),
            items = listOf(Item(null, newExercise(), 3, 10, null, null, null, null, null, null)),
            note = null,
          ),
        ),
    )

  private class FixedClock(private val instant: Instant) : Clock {
    override fun now(): Instant = instant
  }
}
