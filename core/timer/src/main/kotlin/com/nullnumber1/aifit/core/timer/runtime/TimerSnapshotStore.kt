package com.nullnumber1.aifit.core.timer.runtime

import com.nullnumber1.aifit.core.timer.active.TimerSnapshot

/** Holds the single snapshot from which a run is rebuilt after process death. */
interface TimerSnapshotStore {
  fun load(): TimerSnapshot?

  fun save(snapshot: TimerSnapshot)

  fun clear()
}
