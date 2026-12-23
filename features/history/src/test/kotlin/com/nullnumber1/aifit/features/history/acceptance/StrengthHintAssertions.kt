package com.nullnumber1.aifit.features.history.acceptance

import kotlin.test.assertTrue

/**
 * The Strength hint must explain that the same lift needs weight in two workouts before it is
 * charted. The exact wording is free: only the count "two", the workout noun, the same lift or
 * exercise and weight are required, in English or Russian. The failure names every missing part.
 */
internal fun assertStrengthHintNamesTwoWorkouts(hint: String) {
  val missing = strengthHintParts.filterValues { !it.containsMatchIn(hint) }.keys
  assertTrue(missing.isEmpty(), "The Strength hint must name ${missing.joinToString()}: '$hint'")
}

/** "Same" counts only next to the lift: "the same two workouts" does not ask for the same lift. */
private val strengthHintParts: Map<String, Regex> =
  mapOf(
    "two" to words("two|2|две|двух|двум|двумя"),
    "workouts" to words("workouts?|трениров(?:ка|ки|ке|ку|кой|ок|кам|ками|ках)"),
    "the same lift" to
      words(
        """same\s+(?:\p{L}+\s+)?(?:lift|exercise)s?""" +
          """|(?:то|того|тому|тем|том)\s+же\s+(?:\p{L}+\s+)?упражнени(?:е|я|ю|ем|и)""",
      ),
    "weight" to words("weights?|weighted|вес|веса|весу|весом|весе"),
  )

/** Whole words only, so "weightless" is not weight. `U` makes `\s` match a no-break space. */
private fun words(alternatives: String) =
  Regex("""(?iU)(?<![\p{L}\p{N}])(?:$alternatives)(?![\p{L}\p{N}])""")
