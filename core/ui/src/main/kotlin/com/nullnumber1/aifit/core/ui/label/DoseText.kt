package com.nullnumber1.aifit.core.ui.label

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.ui.R

/**
 * Whether a metcon result has a score or a cap badge to show. Pure counterpart of
 * [metconResultParts] for callers that decide whether to place a row before composing its parts.
 */
fun hasMetconResultScore(result: MetconResult, format: BlockFormat): Boolean {
  if (result.cappedOut) return true
  return if (format == BlockFormat.ForTime) {
    result.timeSec != null || (result.rounds ?: 0) > 0 || (result.extraReps ?: 0) > 0
  } else {
    result.rounds != null || result.timeSec != null
  }
}

/**
 * Splits a metcon result into readable doses according to the format of the block. A finished For
 * Time block is scored by its time; a capped one by the cap badge and its counted rounds; without a
 * time it is scored by its rounds and extra reps. [parts] is empty when the score has no value;
 * [capped] then stands alone as a badge.
 */
@Composable
fun metconResultParts(result: MetconResult, format: BlockFormat): MetconResultParts {
  val parts =
    if (format == BlockFormat.ForTime) {
      forTimeParts(result)
    } else {
      roundedParts(result)
    }
  return MetconResultParts(parts, result.cappedOut)
}

/** Dose parts of a For Time result; a cap replaces the time and hides zero rounds. */
@Composable
private fun forTimeParts(result: MetconResult): List<DosePart> {
  val timeSec = result.timeSec
  return when {
    result.cappedOut -> listOfNotNull(roundsPart(result.rounds?.takeIf { it > 0 }))
    timeSec != null -> timeParts(timeSec)
    else ->
      listOfNotNull(
        roundsPart(result.rounds?.takeIf { it > 0 }),
        extraRepsPart(result.extraReps),
      )
  }
}

/**
 * Dose parts of the other metcon formats: rounds with extra reps, or time when rounds are absent.
 */
@Composable
private fun roundedParts(result: MetconResult): List<DosePart> {
  val timeSec = result.timeSec
  return when {
    result.rounds != null ->
      listOfNotNull(roundsPart(result.rounds), extraRepsPart(result.extraReps))
    timeSec != null -> timeParts(timeSec)
    else -> emptyList()
  }
}

@Composable
private fun roundsPart(rounds: Int?): DosePart? = rounds?.let {
  DosePart(it.toString(), pluralStringResource(R.plurals.dose_unit_rounds, it))
}

@Composable
private fun extraRepsPart(extraReps: Int?): DosePart? =
  extraReps
    ?.takeIf { it > 0 }
    ?.let {
      DosePart(it.toString(), pluralStringResource(R.plurals.dose_unit_reps, it))
    }

@Composable
private fun timeParts(timeSec: Int): List<DosePart> =
  durationPart(timeSec, R.string.dose_unit_seconds, R.string.dose_unit_minutes).segments.map {
    segment ->
    DosePart(segment.value, segment.unit)
  }
