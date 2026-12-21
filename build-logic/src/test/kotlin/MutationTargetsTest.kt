import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MutationTargetsTest {

  @Test
  fun `module path maps to its own package`() {
    assertEquals("com.nullnumber1.aifit.core.model", MutationTargets.packageName(":core:model"))
    assertEquals("com.nullnumber1.aifit.core.timer", MutationTargets.packageName(":core:timer"))
  }

  @Test
  fun `nested feature path maps to a nested package`() {
    assertEquals(
      "com.nullnumber1.aifit.features.workout",
      MutationTargets.packageName(":features:workout"),
    )
  }

  @Test
  fun `generated serializer exclusion matches only the compiler generated suffix`() {
    val pattern = MutationTargets.excludedClasses().single()

    assertTrue(matchesGlob(pattern, "com.nullnumber1.aifit.core.model.WorkoutPlan\$\$serializer"))
    assertTrue(
      matchesGlob(pattern, "com.nullnumber1.aifit.core.model.WorkoutPlan\$Exercise\$\$serializer"),
    )
    assertFalse(matchesGlob(pattern, "com.nullnumber1.aifit.core.model.WorkoutPlanSerializer"))
    assertFalse(matchesGlob(pattern, "com.nullnumber1.aifit.core.model.WorkoutPlan"))
  }
}

/** PIT globs treat '*' as any run of characters and everything else as literal. */
private fun matchesGlob(glob: String, value: String): Boolean {
  val regex = buildString {
    append('^')
    glob.forEach { character ->
      if (character == '*') append(".*") else append(Regex.escape(character.toString()))
    }
    append('$')
  }
  return Regex(regex).matches(value)
}
