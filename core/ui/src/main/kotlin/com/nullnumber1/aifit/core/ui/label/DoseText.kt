package com.nullnumber1.aifit.core.ui.label

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.ui.R

/**
 * Splits a metcon result into readable doses. [parts] is empty when the result has neither rounds
 * nor time, even if it was capped out: the cap then stands alone as a badge.
 */
@Composable
fun metconResultParts(result: MetconResult): MetconResultParts {
  val rounds = result.rounds
  val timeSec = result.timeSec
  val parts =
    when {
      rounds != null ->
        listOfNotNull(
          DosePart(rounds.toString(), pluralStringResource(R.plurals.dose_unit_rounds, rounds)),
          result.extraReps
            ?.takeIf { it > 0 }
            ?.let { extra ->
              DosePart(extra.toString(), pluralStringResource(R.plurals.dose_unit_reps, extra))
            },
        )
      timeSec != null ->
        durationPart(timeSec, R.string.dose_unit_seconds, R.string.dose_unit_minutes)
          .segments
          .map { segment -> DosePart(segment.value, segment.unit) }
      else -> emptyList()
    }
  return MetconResultParts(parts, result.cappedOut)
}
