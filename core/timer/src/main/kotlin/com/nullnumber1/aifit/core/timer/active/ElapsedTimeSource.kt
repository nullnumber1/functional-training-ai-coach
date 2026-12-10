package com.nullnumber1.aifit.core.timer.active

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.TimeSource

/**
 * A [TimeSource.WithComparableMarks] backed by a nanosecond reader such as
 * `SystemClock::elapsedRealtimeNanos`. That clock keeps advancing while the device sleeps and is
 * not reset when the UI process dies, so a mark can be stored as a plain [Long] and rebuilt with
 * [markAt] later.
 */
class ElapsedTimeSource(private val readNanos: () -> Long) : TimeSource.WithComparableMarks {
  override fun markNow(): ComparableTimeMark = markAt(readNanos())

  /** Rebuilds a mark from a value previously returned by [nanosOf]. */
  fun markAt(nanos: Long): ComparableTimeMark = ElapsedTimeMark(this, nanos)

  /**
   * The raw clock value of [mark], safe to persist. Marks from another source are rejected: their
   * values are not comparable with this source's clock.
   */
  fun nanosOf(mark: ComparableTimeMark): Long {
    require(mark is ElapsedTimeMark && mark.source === this) {
      "Time mark belongs to a different ElapsedTimeSource"
    }
    return mark.nanos
  }

  internal fun nowNanos(): Long = readNanos()
}

/** A point on [source]'s clock; arithmetic stays on this source so marks never get mixed up. */
private data class ElapsedTimeMark(
  val source: ElapsedTimeSource,
  val nanos: Long,
) : ComparableTimeMark {
  override fun elapsedNow(): Duration = (source.nowNanos() - nanos).nanoseconds

  // An infinite duration has no nanosecond value; Long arithmetic would silently overflow.
  override fun plus(duration: Duration): ComparableTimeMark {
    require(duration.isFinite()) { "ElapsedTimeMark cannot move by an infinite duration" }
    return ElapsedTimeMark(source, Math.addExact(nanos, duration.inWholeNanoseconds))
  }

  override fun minus(duration: Duration): ComparableTimeMark = plus(-duration)

  override fun minus(other: ComparableTimeMark): Duration =
    (nanos - source.nanosOf(other)).nanoseconds

  override fun compareTo(other: ComparableTimeMark): Int = nanos.compareTo(source.nanosOf(other))
}
