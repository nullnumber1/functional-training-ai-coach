package com.nullnumber1.aifit.features.history.acceptance

import kotlin.test.assertTrue

/**
 * The Strength hint must explain that a lift needs weight in two workouts before it is charted. The
 * exact wording is free: only the count "two" and the workout noun are required, in English or
 * Russian.
 */
internal fun assertStrengthHintNamesTwoWorkouts(hint: String) {
  val two = Regex("""(?iu)(?<!\p{L})(two|2|две|двух|двум|двумя)(?!\p{L})""")
  val workouts = Regex("""(?iu)(workout|трениров)""")
  assertTrue(two.containsMatchIn(hint), "The Strength hint must name two workouts: '$hint'")
  assertTrue(workouts.containsMatchIn(hint), "The Strength hint must mention workouts: '$hint'")
}
