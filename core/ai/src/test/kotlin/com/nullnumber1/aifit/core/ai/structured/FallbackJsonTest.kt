package com.nullnumber1.aifit.core.ai.structured

import kotlin.test.Test
import kotlin.test.assertEquals

private const val JSON = """{"title":"A } inside a string","blocks":[]}"""

class FallbackJsonTest {
  @Test
  fun `plain json is unchanged`() {
    assertEquals(JSON, extractJsonObject(JSON))
  }

  @Test
  fun `fence preamble and trailing text are removed`() {
    val answer =
      """
      Here is the plan:
      ```json
      $JSON
      ```
      Hope that helps.
      """
        .trimIndent()
    assertEquals(JSON, extractJsonObject(answer))
  }

  @Test
  fun `unlabelled fence is removed too`() {
    val answer =
      """
      ```
      $JSON
      ```
      """
        .trimIndent()
    assertEquals(JSON, extractJsonObject(answer))
  }

  @Test
  fun `braces inside strings do not end the object`() {
    val answer =
      """
      Preamble text
      $JSON
      trailing } brace
      """
        .trimIndent()
    assertEquals(JSON, extractJsonObject(answer))
  }

  @Test
  fun `unbalanced text is left for the strict decoder to reject`() {
    assertEquals("no object here", extractJsonObject("no object here"))
    val broken = """{"title":"unfinished""""
    assertEquals(broken, extractJsonObject(broken))
  }
}
