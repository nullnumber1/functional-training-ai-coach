package com.nullnumber1.aifit.core.catalog

import java.util.Locale

private val MINOR_WORDS =
  setOf("a", "an", "and", "at", "for", "in", "of", "on", "or", "the", "to", "with")

/**
 * Display form of an English exercise name: title case with minor words lowercase after the first
 * word. Every other word keeps its source casing, so acronyms ("IT") and hyphenated names
 * ("Push-Up") survive unchanged. Applied once when the bundled catalog is loaded, so every screen
 * shows the same name.
 */
fun titleCaseExerciseName(name: String): String =
  name
    .split(' ')
    .mapIndexed { index, word ->
      if (index > 0 && word.lowercase(Locale.ROOT) in MINOR_WORDS) {
        word.lowercase(Locale.ROOT)
      } else {
        word
      }
    }
    .joinToString(" ")
