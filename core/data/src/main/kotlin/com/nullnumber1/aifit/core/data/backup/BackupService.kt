package com.nullnumber1.aifit.core.data.backup

/** Outcome of an F15 import; counts describe the state written to the database. */
sealed interface ImportResult {
  data class Imported(
    val workouts: Int,
    val customExercises: Int,
    val journalEntries: Int,
  ) : ImportResult

  data class UnsupportedVersion(val found: Int) : ImportResult

  data class Invalid(val message: String) : ImportResult

  /** Refused before any write because replacing history would drop a running workout. */
  data object ActiveWorkout : ImportResult
}

/** String ↔ data boundary of F15; choosing the file is the settings screen's job. */
interface BackupService {
  suspend fun export(): String

  suspend fun import(text: String): ImportResult
}
