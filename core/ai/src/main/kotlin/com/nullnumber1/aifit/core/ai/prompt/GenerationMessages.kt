package com.nullnumber1.aifit.core.ai.prompt

import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.ContextSection
import com.nullnumber1.aifit.core.ai.context.TokenEstimator
import com.nullnumber1.aifit.core.ai.context.renderSections
import com.nullnumber1.aifit.core.model.SchemaDialect
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.workoutPlanSchema
import java.time.LocalDate

internal const val TODAY_TITLE = "Today"
internal const val CHECKIN_TITLE = "Check-in"
internal const val WITH_PARTNER_LINE = "Trains with a partner today"
private const val NO_CHECKIN = "Not given. Plan for 60 minutes and say so in the rationale."
private const val NOT_GIVEN = "not given"
private const val NONE = "none"
private const val MAX_ENERGY = 5
internal const val RESPONSE_LANGUAGE_TITLE = "Response language"

/**
 * The plain language name sent with every request that returns athlete-visible plan text. The
 * mapping is the one of the app language: only ru is Russian, everything else is English.
 */
internal fun responseLanguageLine(language: TextLanguage): String =
  when (language) {
    TextLanguage.RU -> "$RESPONSE_LANGUAGE_TITLE: Russian"
    TextLanguage.EN -> "$RESPONSE_LANGUAGE_TITLE: English"
  }

private val anthropicSchema by lazy { workoutPlanSchema(SchemaDialect.Anthropic).toString() }
private val openAiStrictSchema by lazy { workoutPlanSchema(SchemaDialect.OpenAiStrict).toString() }

private fun workoutPlanSchemaJson(dialect: SchemaDialect): String =
  when (dialect) {
    SchemaDialect.Anthropic -> anthropicSchema
    SchemaDialect.OpenAiStrict -> openAiStrictSchema
  }

/** The two messages of a generation request: system instructions and the bounded user context. */
object GenerationMessages {
  /**
   * Tokens left for the first history layer after the system prompt, the check-in section and the
   * generated JSON Schema sent with the request (§5.3). The schema is the one of the dialect that
   * actually goes into `response_format`, chosen from the provider's base URL. The date header, the
   * response-language line and section separators are deliberately not counted.
   */
  fun contextBudget(
    totalBudget: Int,
    checkin: Checkin?,
    dialect: SchemaDialect,
  ): Int {
    val fixedTokens =
      TokenEstimator.estimate(SystemPrompts.generation()) +
        TokenEstimator.estimate(checkinSection(checkin)) +
        TokenEstimator.estimate(workoutPlanSchemaJson(dialect))
    return (totalBudget - fixedTokens).coerceAtLeast(0)
  }

  fun build(
    context: CoachContext,
    checkin: Checkin?,
    today: LocalDate,
    language: TextLanguage = TextLanguage.EN,
  ): List<ChatMessage> =
    listOf(
      ChatMessage(ChatRole.SYSTEM, SystemPrompts.generation()),
      ChatMessage(
        ChatRole.USER,
        responseLanguageLine(language) +
          "\n\n" +
          buildList {
            add(ContextSection(TODAY_TITLE, today.toString()))
            addAll(context.sections)
            add(ContextSection(CHECKIN_TITLE, checkinBody(checkin)))
          }
            .renderSections(),
      ),
    )
}

private fun checkinSection(checkin: Checkin?): String = "## $CHECKIN_TITLE\n${checkinBody(checkin)}"

internal fun checkinBody(checkin: Checkin?): String = buildList {
  if (checkin == null) {
    add(NO_CHECKIN)
  } else {
    add("Time: ${checkin.minutes} min")
    add(checkin.energy?.let { "Energy: $it/$MAX_ENERGY" } ?: "Energy: $NOT_GIVEN")
    add(
      if (checkin.soreAreas.isEmpty()) "Sore: $NONE"
      else "Sore: ${checkin.soreAreas.joinToString(", ") { it.serialName() }}",
    )
    add(checkin.note?.takeIf { it.isNotBlank() }?.let { "Note: $it" } ?: "Note: $NONE")
    if (checkin.withPartner) add(WITH_PARTNER_LINE)
  }
}
  .joinToString("\n")

/** Use the `@SerialName` value so the prompt and stored check-ins speak the same language. */
private fun BodyArea.serialName(): String = BodyArea.serializer().descriptor.getElementName(ordinal)
