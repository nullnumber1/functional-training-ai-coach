package com.nullnumber1.aifit.core.ai.prompt

import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The hash is a ratchet: changing version 1's text without a new version fails this test. */
private const val JOURNAL_VERSION_1_SHA256 =
  "750896501c2507cc94892d63abb4bb3e783e81fe54be5a88c9ed49c85215838e"

private const val JOURNAL_EXPECTED_VERSION_1 =
  "You keep a coach's journal about one athlete. Rewrite the journal so it keeps what matters " +
    "for planning future sessions: goals, limits and injuries, how the athlete responds to load, " +
    "preferences, attendance and progress. At most 300 words, plain English, no lists of single " +
    "workouts. Answer with JSON that matches the schema."

class JournalPromptsTest {
  @Test
  fun `current version selects the released text`() {
    assertTrue(JournalPrompts.system(JournalPrompts.CURRENT).isNotBlank())
    assertEquals(JournalPrompts.system(JournalPrompts.CURRENT), JournalPrompts.system())
  }

  @Test
  fun `version 1 text stays exact and is pinned by its hash`() {
    assertEquals(JOURNAL_EXPECTED_VERSION_1, JournalPrompts.system(1))
    assertEquals(JOURNAL_VERSION_1_SHA256, journalSha256(JournalPrompts.system(1)))
  }

  @Test
  fun `unknown version is rejected`() {
    assertFailsWith<IllegalArgumentException> { JournalPrompts.system(0) }
    assertFailsWith<IllegalArgumentException> { JournalPrompts.system(JournalPrompts.CURRENT + 1) }
  }

  @Test
  fun `user message renders all sections in order with the previous journal or None`() {
    val expected =
      """
      ## Previous journal

      None

      ## History summary

      Completed workouts: 5

      ## Workouts since the last journal

      digest-00
      digest-01
      """
        .trimIndent()
    assertEquals(
      expected,
      JournalPrompts.user(null, "Completed workouts: 5", listOf("digest-00", "digest-01")),
    )
    val withPrevious = JournalPrompts.user("Previous synthetic journal", "summary", emptyList())
    assertTrue(
      withPrevious.indexOf("## Previous journal") < withPrevious.indexOf("## History summary"),
    )
    assertTrue("Previous synthetic journal" in withPrevious)
    assertEquals(
      JournalPrompts.user(null, "summary", emptyList()),
      JournalPrompts.user("  ", "summary", emptyList()),
    )
  }
}

private fun journalSha256(text: String): String =
  HexFormat.of()
    .formatHex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)))
