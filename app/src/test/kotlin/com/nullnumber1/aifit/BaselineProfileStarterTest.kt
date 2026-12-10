package com.nullnumber1.aifit

import java.io.File
import kotlin.test.assertTrue
import org.junit.Test

/** Guards the hand-written starter profile until a generated one replaces it. */
class BaselineProfileStarterTest {
  @Test
  fun `starter rules carry art flags and name only app classes`() {
    val rules = File("src/main/baseline-prof.txt").readLines().filter { it.isNotBlank() }

    assertTrue(rules.isNotEmpty(), "starter profile must contain rules")
    rules.forEach { rule ->
      val flags = rule.takeWhile { it in "HSP" }
      assertTrue(flags.isNotEmpty(), "rule needs an H, S or P flag: $rule")
      assertTrue(rule.startsWith("${flags}Lcom/nullnumber1/aifit/"), "wrong package: $rule")
      assertTrue(";->" in rule, "rule must name a method: $rule")
    }
  }
}
