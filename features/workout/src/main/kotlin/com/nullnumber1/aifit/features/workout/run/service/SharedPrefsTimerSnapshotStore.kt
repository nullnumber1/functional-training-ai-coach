package com.nullnumber1.aifit.features.workout.run.service

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.core.timer.runtime.TimerSnapshotStore
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal const val TIMER_PREFS_NAME = "active_timer"
internal const val TIMER_SNAPSHOT_KEY = "snapshot"
internal const val TIMER_BOOT_KEY = "boot_count"
internal const val NO_BOOT = Int.MIN_VALUE

/** The device boot counter, or null when the system does not provide it. */
internal fun bootCount(context: Context): Int? =
  try {
    Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
  } catch (_: Settings.SettingNotFoundException) {
    null
  } catch (_: SecurityException) {
    null
  }

/**
 * Single-snapshot store backed by `active_timer` preferences. The boot counter is saved with the
 * snapshot: elapsed-realtime nanos are only comparable within one boot, so a snapshot from another
 * boot (or one taken when the counter is unavailable) is discarded and the block is treated as
 * interrupted — the owner starts it again or enters the result manually. Malformed JSON has the
 * same effect: [load] clears the file rather than repeatedly failing. The file also holds the
 * progress of the run, see [SharedPrefsRunProgressStore]; clearing it drops both together.
 */
class SharedPrefsTimerSnapshotStore(context: Context) : TimerSnapshotStore {
  private val app = context.applicationContext
  private val prefs = app.getSharedPreferences(TIMER_PREFS_NAME, Context.MODE_PRIVATE)
  private val json = Json

  override fun load(): TimerSnapshot? {
    val encoded = prefs.getString(TIMER_SNAPSHOT_KEY, null)
    val boot = bootCount(app)
    val snapshot =
      if (encoded != null && boot != null && boot == prefs.getInt(TIMER_BOOT_KEY, NO_BOOT)) {
        try {
          json.decodeFromString<TimerSnapshot>(encoded)
        } catch (_: SerializationException) {
          null
        }
      } else {
        null
      }
    if (snapshot == null) clear()
    return snapshot
  }

  override fun save(snapshot: TimerSnapshot) {
    val encoded = json.encodeToString(snapshot)
    prefs.edit {
      putString(TIMER_SNAPSHOT_KEY, encoded)
      putInt(TIMER_BOOT_KEY, bootCount(app) ?: NO_BOOT)
    }
  }

  override fun clear() {
    prefs.edit { clear() }
  }
}
