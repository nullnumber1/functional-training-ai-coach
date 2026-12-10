package com.nullnumber1.aifit.features.workout.run.service

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.core.timer.runtime.SignalSink
import com.nullnumber1.aifit.core.timer.runtime.TimerRuntime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SharedPrefsTimerSnapshotStoreTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val prefs = context.getSharedPreferences(TIMER_PREFS_NAME, Context.MODE_PRIVATE)
  private val store = SharedPrefsTimerSnapshotStore(context)

  @Before
  fun setUp() {
    prefs.edit().clear().commit()
    boot(7)
  }

  @Test
  fun `snapshot round trips through one preference key`() {
    val snapshot = snapshot()
    store.save(snapshot)

    assertEquals(snapshot, store.load())
    store.clear()
    assertNull(store.load())
  }

  @Test
  fun `broken json is dropped and the file is cleared`() {
    prefs.edit().putString(TIMER_SNAPSHOT_KEY, "{broken").commit()

    assertNull(store.load())
    assertNull(prefs.getString(TIMER_SNAPSHOT_KEY, null))
  }

  @Test
  fun `snapshot from another boot is discarded`() {
    store.save(snapshot())
    boot(8)

    assertNull(store.load())
    assertNull(prefs.getString(TIMER_SNAPSHOT_KEY, null))
    assertEquals(-1, prefs.getInt(TIMER_BOOT_KEY, -1))
  }

  @Test
  fun `snapshot rejected by the engine is cleared without crashing`() {
    store.save(snapshot().copy(blockIndex = -1))
    val runtime =
      TimerRuntime(
        store,
        ElapsedTimeSource { 0L },
        SignalSink {},
        CoroutineScope(StandardTestDispatcher()),
      )

    restoreTimer(runtime, store)

    assertNull(runtime.status.value)
    assertNull(store.load())
  }

  @Test
  fun `snapshot without an available boot count is discarded`() {
    store.save(snapshot())
    Settings.Global.putString(context.contentResolver, Settings.Global.BOOT_COUNT, null)

    assertNull(store.load())
    assertNull(prefs.getString(TIMER_SNAPSHOT_KEY, null))
  }

  private fun boot(value: Int) =
    Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, value)

  private fun snapshot() =
    TimerSnapshot(
      workoutId = "workout",
      blockIndex = 2,
      format = BlockFormat.Amrap,
      spec = TimerSpec(60, null, null, null, null, null),
      restOnly = false,
      startedAtNanos = 1_000_000_000L,
      pausedTotalNanos = 0L,
      pausedAtNanos = null,
      skippedNanos = 0L,
      finishedAtNanos = null,
      signalledUntilNanos = 0L,
    )
}
