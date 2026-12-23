package com.nullnumber1.aifit.features.history.acceptance

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.history.detail.DetailBlockUi
import com.nullnumber1.aifit.features.history.detail.HistoryDetailUiState
import java.time.LocalDate

/** One stored metcon result; every field is explicit so a test reads its own scenario. */
internal fun metconResult(
  rounds: Int? = null,
  extraReps: Int? = null,
  timeSec: Int? = null,
  cappedOut: Boolean = false,
): MetconResult = MetconResult(0, rounds, extraReps, timeSec, cappedOut)

/** Detail content of one metcon block with its stored result, as the screen receives it. */
internal fun metconDetail(
  format: BlockFormat,
  result: MetconResult?,
  timer: TimerSpec = TimerSpec(null, null, null, null, null, null),
  debriefPending: Boolean = false,
  processError: Boolean = false,
): HistoryDetailUiState.Content =
  HistoryDetailUiState.Content(
    id = "synthetic-metcon",
    title = "Synthetic metcon",
    date = LocalDate.of(2026, 12, 20),
    status = WorkoutStatus.Completed,
    durationMin = null,
    tonnageKg = null,
    rationale = "",
    checkin = null,
    blocks =
      listOf(DetailBlockUi(BlockKind.Metcon, format, timer, emptyList(), result, null, true)),
    edits = emptyList(),
    effort = null,
    howItWent = null,
    debriefPending = debriefPending,
    processError = processError,
  )
