package com.nullnumber1.aifit.core.ai.prompt

import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val DEBRIEF_VERSION_1_SHA256 =
  "6f008ba4463bb7272ae49376f63b1a4e4b200d593f7b656df65b24817d3099cc"

class DebriefPromptTest {

  @Test
  fun `debrief prompt version 1 is pinned by its hash`() {
    assertEquals(DEBRIEF_VERSION_1_SHA256, sha256(SystemPrompts.debrief(1)))
  }

  @Test
  fun `debrief prompt version 1 states the extraction rules`() {
    val text = SystemPrompts.debrief()
    assertEquals(SystemPrompts.debrief(1), text)
    assertTrue("Never invent a value." in text)
    assertTrue("As planned" in text)
    assertTrue("ask exactly one short question in the user's language" in text)
    assertTrue("Give no advice and no chat." in text)
    assertTrue(text.all { it.code < 128 })
  }

  @Test
  fun `unknown debrief version is rejected`() {
    assertFailsWith<IllegalArgumentException> { SystemPrompts.debrief(0) }
    assertFailsWith<IllegalArgumentException> { SystemPrompts.debrief(2) }
  }
}

private fun sha256(text: String): String =
  HexFormat.of()
    .formatHex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)))
