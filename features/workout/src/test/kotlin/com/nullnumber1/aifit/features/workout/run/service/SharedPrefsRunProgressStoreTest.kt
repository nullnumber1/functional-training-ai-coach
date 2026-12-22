package com.nullnumber1.aifit.features.workout.run.service

import android.content.Context
import android.provider.Settings
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunProgress
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.SavedTimerDraft
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SharedPrefsRunProgressStoreTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val snapshots = SharedPrefsTimerSnapshotStore(context)
  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    context.getSharedPreferences(TIMER_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    boot(7)
    snapshots.save(snapshot())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `progress is read back by a new store`() {
    val counted = RunProgress("workout", block = 2, rounds = 3)
    store().save(counted)
    assertEquals(counted, store().load())

    val stored = counted.copy(draft = SavedTimerDraft(2, 1_000L))
    store().save(stored)
    assertEquals(stored, store().load())

    val withoutRun = counted.copy(draft = SavedTimerDraft(2, null))
    store().save(withoutRun)
    assertEquals(withoutRun, store().load())

    store().save(counted)
    assertEquals(counted, store().load())
  }

  @Test
  fun `saving a later timer snapshot keeps the progress`() {
    val counted = RunProgress("workout", block = 2, rounds = 3)
    store().save(counted)
    snapshots.save(snapshot())

    assertEquals(counted, store().load())
  }

  @Test
  fun `progress goes away together with the timer snapshot`() {
    store().save(RunProgress("workout", block = 2, rounds = 3))
    snapshots.clear()

    assertNull(store().load())
  }

  @Test
  fun `progress from another boot is ignored`() {
    store().save(RunProgress("workout", block = 2, rounds = 3))
    boot(8)

    assertNull(store().load())
  }

  @Test
  fun `a run restored after process death finishes with the rounds counted before it`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1)))
      val before =
        viewModel(
          workouts,
          FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, startedAtNanos = RUN)),
        )
      advanceUntilIdle()
      repeat(3) {
        before.roundTap()
        advanceUntilIdle()
      }

      // The timer reports nothing until its own restore has run, later than the screen opens.
      val restored = FakeTimer()
      viewModel(workouts, restored)
      advanceUntilIdle()
      restored.emit(
        RunVmFixtures.status(
          AMRAP,
          TimerPhase.Finished,
          finishReason = FinishReason.Completed,
          startedAtNanos = RUN,
        ),
      )
      advanceUntilIdle()

      assertEquals(3, workouts.timerDrafts.single().rounds)
    }

  private fun viewModel(workouts: FakeRunWorkouts, timer: FakeTimer) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      workouts,
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { "Workout unavailable" },
      appScope = noOpAppScope,
      runProgress = store(),
    )

  private fun store() = SharedPrefsRunProgressStore(context)

  private fun boot(value: Int) =
    Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, value)

  private fun snapshot() =
    TimerSnapshot(
      workoutId = RunVmFixtures.ID,
      blockIndex = AMRAP,
      format = BlockFormat.Amrap,
      spec = TimerSpec(60, null, null, null, null, null),
      restOnly = false,
      startedAtNanos = RUN,
      pausedTotalNanos = 0L,
      pausedAtNanos = null,
      skippedNanos = 0L,
      finishedAtNanos = null,
      signalledUntilNanos = 0L,
    )

  private companion object {
    const val RUN = 1_000L
  }
}
