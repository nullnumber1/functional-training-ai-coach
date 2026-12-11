package com.nullnumber1.aifit.core.ai.prompt

import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.ContextSection
import com.nullnumber1.aifit.core.ai.context.TokenEstimator
import com.nullnumber1.aifit.core.ai.context.renderSections
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.SchemaDialect
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.workoutPlanSchema
import java.time.LocalDate

internal const val TODAY_TITLE = "Today"
internal const val CHECKIN_TITLE = "Check-in"
private const val NO_CHECKIN = "Not given. Plan for 60 minutes and say so in the rationale."
private const val NOT_GIVEN = "not given"
private const val NONE = "none"
private const val MAX_ENERGY = 5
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
   * actually goes into `response_format`, chosen from the provider's base URL. The date header and
   * section separators are deliberately not counted.
   */
  fun contextBudget(
    totalBudget: Int,
    checkin: Checkin?,
    dialect: SchemaDialect,
    place: Place? = null,
  ): Int {
    val fixedTokens =
      TokenEstimator.estimate(SystemPrompts.generation()) +
        TokenEstimator.estimate(checkinSection(checkin, place)) +
        TokenEstimator.estimate(workoutPlanSchemaJson(dialect))
    return (totalBudget - fixedTokens).coerceAtLeast(0)
  }

  fun build(
    context: CoachContext,
    checkin: Checkin?,
    today: LocalDate,
    place: Place? = null,
  ): List<ChatMessage> =
    listOf(
      ChatMessage(ChatRole.SYSTEM, SystemPrompts.generation()),
      ChatMessage(
        ChatRole.USER,
        buildList {
          add(ContextSection(TODAY_TITLE, today.toString()))
          addAll(context.sections)
          add(ContextSection(CHECKIN_TITLE, checkinBody(checkin, place)))
        }
          .renderSections(),
      ),
    )
}

private fun checkinSection(checkin: Checkin?, place: Place?): String =
  "## $CHECKIN_TITLE\n${checkinBody(checkin, place)}"

internal fun checkinBody(checkin: Checkin?, place: Place? = null): String = buildList {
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
  }
  // Pre-generation has no check-in but still knows where the workout happens (F9).
  place?.let { add("Place: ${it.name}") }
}
  .joinToString("\n")

/** Use the `@SerialName` value so the prompt and stored check-ins speak the same language. */
private fun BodyArea.serialName(): String = BodyArea.serializer().descriptor.getElementName(ordinal)
