import kotlin.test.Test
import kotlin.test.assertEquals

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
}
