package com.nullnumber1.aifit.core.ai.prompt

import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val DEBRIEF_VERSION_1_SHA256 =
  "6f008ba4463bb7272ae49376f63b1a4e4b200d593f7b656df65b24817d3099cc"

private const val DEBRIEF_VERSION_2_SHA256 =
  "97274214f6f1775d4e9960cc5f6e432a8bebf186eaad963295c99c2de5ef8f6c"

private const val DEBRIEF_VERSION_3_SHA256 =
  "656c0b9641d5dfc3c12383512fde871eb2d27d306b2e20cea4454a52a47cee16"

class DebriefPromptTest {

  @Test
  fun `debrief prompt version 1 is pinned by its hash`() {
    assertEquals(DEBRIEF_VERSION_1_SHA256, sha256(SystemPrompts.debrief(1)))
  }

  @Test
  fun `debrief prompt version 2 is pinned by its hash`() {
    assertEquals(DEBRIEF_VERSION_2_SHA256, sha256(SystemPrompts.debrief(2)))
  }

  @Test
  fun `debrief prompt version 3 is pinned by its hash`() {
    assertEquals(DEBRIEF_VERSION_3_SHA256, sha256(SystemPrompts.debrief(3)))
  }

  @Test
  fun `debrief prompt version 1 states the extraction rules`() {
    val text = SystemPrompts.debrief(1)
    assertTrue("Never invent a value." in text)
    assertTrue("As planned" in text)
    assertTrue("ask exactly one short question in the user's language" in text)
    assertTrue("Give no advice and no chat." in text)
    assertTrue(text.all { it.code < 128 })
  }

  @Test
  fun `debrief prompt version 2 keeps version 1 and adds load and run rules`() {
    val v1 = SystemPrompts.debrief(1)
    val v2 = SystemPrompts.debrief(2)
    assertTrue(v2.startsWith(v1))
    assertTrue("A plan load may be kilograms, RPE or percent of one-rep max" in v2)
    assertTrue("As planned\" cannot fill a kg for an RPE or percent load" in v2)
    assertTrue("Record a run fact only for a run item" in v2)
    assertTrue(v2.all { it.code < 128 })
  }

  @Test
  fun `debrief prompt version 3 is the default and calls the run fact a total`() {
    val v3 = SystemPrompts.debrief()
    assertEquals(SystemPrompts.debrief(3), v3)
    assertTrue(v3.startsWith(SystemPrompts.debrief(2)))
    assertTrue("the total distance and the total time over all repeats" in v3)
    assertTrue(v3.all { it.code < 128 })
  }

  @Test
  fun `unknown debrief version is rejected`() {
    assertFailsWith<IllegalArgumentException> { SystemPrompts.debrief(0) }
    assertFailsWith<IllegalArgumentException> { SystemPrompts.debrief(4) }
  }
}

private fun sha256(text: String): String =
  HexFormat.of()
    .formatHex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)))
