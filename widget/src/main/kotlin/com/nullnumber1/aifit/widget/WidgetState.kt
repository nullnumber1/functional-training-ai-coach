package com.nullnumber1.aifit.widget

import com.nullnumber1.aifit.core.model.BlockKind

/** What the widget can show: a next workout or an invitation to generate one. */
sealed interface WidgetState {
  data class Next(
    val workoutId: String,
    val title: String,
    val blockKinds: List<BlockKind>,
    val inProgress: Boolean,
    val estimatedMinutes: Int? = null,
    val exerciseCount: Int = 0,
  ) : WidgetState

  data class NoNext(val daysSinceLast: Int?) : WidgetState
}
