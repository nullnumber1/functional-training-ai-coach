package com.nullnumber1.aifit.core.data.workout

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Feedback
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The unsaved summary form lives with its workout and goes with it (#689, F19). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomDebriefDraftTest {
  private val db =
    Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AifitDatabase::class.java,
      )
      .allowMainThreadQueries()
      .build()
  private var counter = 0
  private val repo = RoomWorkoutRepository(db) { "w${++counter}" }
  private val at = Instant.fromEpochMilliseconds(1_796_000_000_000L)
  private val feedback = Feedback(7, "Synthetic session.", emptyMap())
  private val draft = DebriefDraft(8, "Synthetic note.", mapOf(1 to BlockRating.Hard), revision = 3)

  @After fun close() = db.close()

  private val plan =
    WorkoutPlan(
      "Session",
      "Synthetic rationale.",
      40,
      List(2) {
        Block(
          BlockKind.Metcon,
          BlockFormat.Amrap,
          TimerSpec(600, null, null, null, null, null),
          emptyList(),
          null,
        )
      },
    )

  /** Only one workout is in progress at a time, so end the previous one before the next. */
  private suspend fun inProgress(): String = repo.createRunSession(plan, "gym", at)

  private suspend fun withDraft(): String = inProgress().also { repo.saveDebriefDraft(it, draft) }

  @Test
  fun `a draft is read back and the next one replaces it`() = runTest {
    val id = inProgress()
    assertNull(repo.debriefDraft(id))

    repo.saveDebriefDraft(id, draft)
    assertEquals(draft, repo.debriefDraft(id))

    repo.saveDebriefDraft(id, DebriefDraft())
    assertEquals(DebriefDraft(), repo.debriefDraft(id))
  }

  @Test
  fun `a draft belongs to one workout and changes nothing in its record`() = runTest {
    val id = inProgress()
    val other = repo.createGenerated(plan, null, 1, at)
    val before = repo.get(id)

    repo.saveDebriefDraft(id, draft)

    assertNull(repo.debriefDraft(other))
    assertEquals(before, repo.get(id))
  }

  @Test
  fun `finishing or dropping the workout removes its draft only`() = runTest {
    // A second workout in progress is refused, so the foreign row is stored past the repository.
    val kept = inProgress()
    repo.complete(kept, feedback, at)
    db.workoutLogDao().upsertDebriefDraft(draft.toEntity(kept))

    assertDraftEndsWith("complete") { repo.complete(it, feedback, at) }
    assertDraftEndsWith("pending debrief") { repo.completePendingDebrief(it, feedback, at) }
    assertDraftEndsWith("cancel") { repo.cancel(it) }
    assertDraftEndsWith("restart") { repo.restart(it) }
    assertDraftEndsWith("delete") { repo.delete(it) }

    assertEquals(draft, repo.debriefDraft(kept))
  }

  private suspend fun assertDraftEndsWith(name: String, end: suspend (String) -> Unit) {
    val id = withDraft()
    end(id)
    assertNull(repo.debriefDraft(id), name)

    // A write that was still on its way must not bring the draft back.
    repo.saveDebriefDraft(id, draft)
    assertNull(repo.debriefDraft(id), "late write after $name")
  }

  @Test
  fun `a start refused during a workout keeps the draft of that workout`() = runTest {
    val generated = repo.createGenerated(plan, null, 1, at)
    val id = withDraft()

    assertFailsWith<IllegalStateException> { repo.start(generated) }
    assertFailsWith<IllegalStateException> { repo.createRunSession(plan, "gym", at) }

    assertEquals(draft, repo.debriefDraft(id))
  }

  @Test
  fun `a refused restart keeps the draft`() = runTest {
    val id = withDraft()
    // A store from before the rule may hold two workouts in progress.
    repo.insertIfAbsent(checkNotNull(repo.get(id)).copy(id = "legacy"))

    assertFailsWith<IllegalStateException> { repo.restart(id) }

    assertEquals(draft, repo.debriefDraft(id))
  }

  @Test
  fun `a restarted workout starts again without a draft`() = runTest {
    val id = withDraft()

    repo.restart(id)
    repo.start(id)

    assertNull(repo.debriefDraft(id))
  }

  @Test
  fun `replacing the history removes every draft`() = runTest {
    val id = withDraft()
    val records = repo.all()

    repo.replaceAll(records)

    assertEquals(records, repo.all())
    assertNull(repo.debriefDraft(id))
  }
}
