package com.nullnumber1.aifit.core.ai.prompt

import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.ContextBuilder
import com.nullnumber1.aifit.core.ai.context.ContextSection
import com.nullnumber1.aifit.core.ai.context.TokenEstimator
import com.nullnumber1.aifit.core.ai.context.input
import com.nullnumber1.aifit.core.ai.context.record
import com.nullnumber1.aifit.core.ai.context.testZone
import com.nullnumber1.aifit.core.catalog.appTextLanguage
import com.nullnumber1.aifit.core.model.JsonSchema
import com.nullnumber1.aifit.core.model.SchemaDialect
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.summary.HistorySummaryCalculator
import com.nullnumber1.aifit.core.model.workoutPlanSchema
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val TODAY: LocalDate = LocalDate.parse("2026-12-06")

private val context =
  CoachContext(
    sections =
      listOf(
        ContextSection("Seed", "synthetic seed"),
        ContextSection("Inventory", "barbell, rower"),
      ),
    includedWorkoutIds = listOf("w1"),
    estimatedTokens = 12,
    overBudget = false,
  )

private val fullCheckin =
  Checkin(
    minutes = 60,
    energy = 3,
    soreAreas = listOf(BodyArea.Shoulders, BodyArea.Knees),
    note = "rack is busy",
  )

class GenerationMessagesTest {
  @Test
  fun `build returns system message followed by user message`() {
    val messages = GenerationMessages.build(context, fullCheckin, TODAY)
    assertEquals(2, messages.size)
    assertEquals(ChatRole.SYSTEM, messages[0].role)
    assertEquals(SystemPrompts.generation(PromptVersion.CURRENT), messages[0].content)
    assertEquals(SystemPrompts.generation(), messages[0].content)
    assertEquals(ChatRole.USER, messages[1].role)
  }

  @Test
  fun `user message renders date, context sections and full check-in`() {
    val expected =
      """
      Response language: English

      ## Today
      2026-12-06

      ## Seed
      synthetic seed

      ## Inventory
      barbell, rower

      ## Check-in
      Time: 60 min
      Energy: 3/5
      Sore: shoulders, knees
      Note: rack is busy
      """
        .trimIndent()
    assertEquals(expected, GenerationMessages.build(context, fullCheckin, TODAY)[1].content)
  }

  @Test
  fun `a partner check-in states the partner line and a solo one does not`() {
    val withPartner =
      GenerationMessages.build(context, fullCheckin.copy(withPartner = true), TODAY)[1].content
    val solo = GenerationMessages.build(context, fullCheckin, TODAY)[1].content

    assertTrue(WITH_PARTNER_LINE in withPartner)
    assertFalse(WITH_PARTNER_LINE in solo)
    assertTrue("Note: rack is busy\n$WITH_PARTNER_LINE" in withPartner)
  }

  @Test
  fun `empty check-in fields render fallback labels`() {
    val empty = fullCheckin.copy(minutes = 40, energy = null, soreAreas = emptyList(), note = null)
    val content = GenerationMessages.build(context, empty, TODAY)[1].content
    assertTrue(
      content.endsWith(
        """
        ## Check-in
        Time: 40 min
        Energy: not given
        Sore: none
        Note: none
        """
          .trimIndent(),
      ),
    )
  }

  @Test
  fun `blank note renders as none`() {
    for (note in listOf("", "   ")) {
      val content =
        GenerationMessages.build(context, fullCheckin.copy(note = note), TODAY)[1].content
      assertTrue(content.endsWith("Note: none"))
    }
  }

  @Test
  fun `sore areas use their serial names`() {
    val sore = fullCheckin.copy(soreAreas = listOf(BodyArea.UpperBack, BodyArea.LowerBack))
    val content = GenerationMessages.build(context, sore, TODAY)[1].content
    assertTrue(content.contains("Sore: upper_back, lower_back\n"))
  }

  @Test
  fun `missing check-in asks for a 60 minute plan in the rationale`() {
    val content = GenerationMessages.build(context, null, TODAY)[1].content
    assertTrue(
      content.endsWith(
        "## Check-in\nNot given. Plan for 60 minutes and say so in the rationale.",
      ),
    )
  }

  @Test
  fun `checkin body does not repeat the place carried by the context`() {
    val content = GenerationMessages.build(context, null, TODAY)[1].content
    assertTrue(content.contains("Not given. Plan for 60 minutes and say so in the rationale."))
    assertTrue("Place:" !in content)
  }

  @Test
  fun `history summary reports days since the last completed workout`() {
    val workouts = listOf(record("w1", "2026-10-07T10:00:00Z"))
    val summary = HistorySummaryCalculator.calculate(workouts, emptyMap(), testZone, TODAY)
    val context = ContextBuilder.build(input(workouts = workouts, summary = summary))

    val body = context.sections.first { it.title == "History summary" }.body
    assertTrue(body.lines().take(2).contains("Days since last workout: 60"))
    assertTrue(
      "Days since last workout: 60" in GenerationMessages.build(context, null, TODAY)[1].content,
    )
  }

  @Test
  fun `context budget subtracts prompt, check-in section and generated schema`() {
    val total = 5_000
    val expected =
      total -
        TokenEstimator.estimate(SystemPrompts.generation(PromptVersion.CURRENT)) -
        TokenEstimator.estimate(
          """
          ## Check-in
          Time: 60 min
          Energy: 3/5
          Sore: shoulders, knees
          Note: rack is busy
          """
            .trimIndent(),
        ) -
        TokenEstimator.estimate(JsonSchema.of(WorkoutPlan.serializer()).toString())
    assertEquals(
      expected,
      GenerationMessages.contextBudget(total, fullCheckin, SchemaDialect.Anthropic),
    )
  }

  @Test
  fun `openai strict budget is smaller by exactly the difference between schema estimates`() {
    val total = 5_000
    val anthropic = GenerationMessages.contextBudget(total, fullCheckin, SchemaDialect.Anthropic)
    val strict = GenerationMessages.contextBudget(total, fullCheckin, SchemaDialect.OpenAiStrict)
    val schemaDifference =
      TokenEstimator.estimate(workoutPlanSchema(SchemaDialect.OpenAiStrict).toString()) -
        TokenEstimator.estimate(workoutPlanSchema(SchemaDialect.Anthropic).toString())
    assertTrue(schemaDifference > 0, "the strict schema must be larger")
    assertTrue(strict < anthropic)
    assertEquals(anthropic - schemaDifference, strict)
  }

  @Test
  fun `fallback prompt schema is the same text reserved by the context budget`() {
    val total = 5_000
    for (dialect in SchemaDialect.entries) {
      val schemaText = workoutPlanSchema(dialect).toString()
      // The fallback appends this schema text to the user message (asserted in
      // StructuredWorkoutRequestTest); the budget already reserves exactly this text for
      // response_format, so no second deduction is needed. The short instruction prefix is
      // deliberately not reserved, just like section separators.
      assertEquals(
        total -
          TokenEstimator.estimate(SystemPrompts.generation()) -
          TokenEstimator.estimate("## $CHECKIN_TITLE\n${checkinBody(fullCheckin)}") -
          TokenEstimator.estimate(schemaText),
        GenerationMessages.contextBudget(total, fullCheckin, dialect),
        dialect.name,
      )
    }
  }

  @Test
  fun `context budget is never negative`() {
    assertEquals(0, GenerationMessages.contextBudget(0, null, SchemaDialect.Anthropic))
    assertEquals(0, GenerationMessages.contextBudget(10, null, SchemaDialect.Anthropic))
    assertEquals(0, GenerationMessages.contextBudget(10, fullCheckin, SchemaDialect.Anthropic))
    assertEquals(0, GenerationMessages.contextBudget(10, fullCheckin, SchemaDialect.OpenAiStrict))
  }

  @Test
  fun `longer note leaves a smaller context budget`() {
    val total = 10_000
    val short =
      GenerationMessages.contextBudget(
        total,
        fullCheckin.copy(note = "short"),
        SchemaDialect.Anthropic,
      )
    val long =
      GenerationMessages.contextBudget(
        total,
        fullCheckin.copy(note = "short" + " and longer".repeat(50)),
        SchemaDialect.Anthropic,
      )
    assertTrue(long < short)
  }

  @Test
  fun `russian app language asks for a russian answer`() {
    val messages = GenerationMessages.build(context, fullCheckin, TODAY, TextLanguage.RU)

    assertEquals("Response language: Russian", messages[1].content.lines().first())
    assertTrue(
      messages[1]
        .content
        .startsWith(
          """
          Response language: Russian

          ## Today
          """
            .trimIndent() + "\n",
        ),
    )
  }

  @Test
  fun `english app language asks for an english answer`() {
    val messages = GenerationMessages.build(context, fullCheckin, TODAY, TextLanguage.EN)

    assertEquals("Response language: English", messages[1].content.lines().first())
  }

  @Test
  fun `an unknown locale asks for an english answer`() {
    val language = appTextLanguage(listOf(Locale.forLanguageTag("de")), Locale.forLanguageTag("ru"))

    assertEquals(TextLanguage.EN, language)
    assertEquals(
      "Response language: English",
      GenerationMessages.build(context, fullCheckin, TODAY, language)[1].content.lines().first(),
    )
  }
}
