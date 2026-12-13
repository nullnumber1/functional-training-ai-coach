package com.nullnumber1.aifit.features.catalog.detail

import androidx.annotation.StringRes
import com.nullnumber1.aifit.features.catalog.R
import java.util.Locale

/**
 * Catalog muscle keys are a closed vocabulary, but they reach the UI as raw strings. Both the
 * spaced spelling ("lower back") and the snake_case spelling ("lower_back") occur in the bundled
 * assets. Every known key resolves to a localized label; an unknown key gets a readable fallback
 * and never leaks an underscore.
 */
internal val labeledMuscleKeys: Set<String>
  get() = MUSCLE_LABELS.keys

/** Resource id of the localized muscle name, or null when the key is not in the vocabulary. */
@StringRes internal fun String.muscleLabelRes(): Int? = MUSCLE_LABELS[this]

/** Catalog key to a readable form: "lower_back" becomes "Lower back". */
internal fun String.readableMuscleLabel(): String =
  replace('_', ' ').replaceFirstChar {
    if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
  }

private val MUSCLE_LABELS =
  mapOf(
    "abdominals" to R.string.label_muscle_abdominals,
    "abductors" to R.string.label_muscle_abductors,
    "adductors" to R.string.label_muscle_adductors,
    "biceps" to R.string.label_muscle_biceps,
    "calves" to R.string.label_muscle_calves,
    "chest" to R.string.label_muscle_chest,
    "deltoids" to R.string.label_muscle_deltoids,
    "forearms" to R.string.label_muscle_forearms,
    "glutes" to R.string.label_muscle_glutes,
    "hamstrings" to R.string.label_muscle_hamstrings,
    "lats" to R.string.label_muscle_lats,
    "lower back" to R.string.label_muscle_lower_back,
    "lower_back" to R.string.label_muscle_lower_back,
    "middle back" to R.string.label_muscle_middle_back,
    "neck" to R.string.label_muscle_neck,
    "quadriceps" to R.string.label_muscle_quadriceps,
    "shoulders" to R.string.label_muscle_shoulders,
    "traps" to R.string.label_muscle_trapezius,
    "trapezius" to R.string.label_muscle_trapezius,
    "triceps" to R.string.label_muscle_triceps,
  )
