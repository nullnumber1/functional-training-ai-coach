package com.nullnumber1.aifit.core.data.catalog

import com.nullnumber1.aifit.core.model.ExerciseId
import java.util.Locale

/** Ids of owner-confirmed exercises: `custom_` plus a stable slug of the name. */
internal object CustomExerciseIds {
  private const val PREFIX = ExerciseId.CUSTOM_PREFIX
  private const val FALLBACK = "exercise"
  private val NOT_SLUG = Regex("[^a-z0-9]+")

  /** Lowercase latin letters and digits, other runs collapsed to `_`, edges trimmed. */
  fun slug(name: String): String =
    name.lowercase(Locale.ROOT).replace(NOT_SLUG, "_").trim('_').ifEmpty { FALLBACK }

  /** [name]'s id, with `_2`, `_3`, ... appended while it is already in [taken]. */
  fun unique(name: String, taken: Set<String>): String {
    val base = PREFIX + slug(name)
    var candidate = base
    var suffix = 2
    while (candidate in taken) {
      candidate = "${base}_$suffix"
      suffix++
    }
    return candidate
  }
}
