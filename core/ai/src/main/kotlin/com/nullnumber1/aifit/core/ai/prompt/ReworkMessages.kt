package com.nullnumber1.aifit.core.ai.prompt

import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.ContextSection
import com.nullnumber1.aifit.core.ai.context.EditDigest
import com.nullnumber1.aifit.core.ai.context.digest
import com.nullnumber1.aifit.core.ai.context.digestJson
import com.nullnumber1.aifit.core.ai.context.renderSections
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val CURRENT_WORKOUT_TITLE = "Current workout"
private const val COMPLETED_BLOCKS_TITLE = "Completed blocks"
private const val EDITS_TITLE = "Edits so far"
private const val FEEDBACK_TITLE = "Feedback"
private const val NONE_DONE = "None."

/** Kept as a constant so the prompt and its test speak the same language. */
internal const val NO_RESTORE_RULE = "do not bring back an exercise that an earlier edit removed"

internal const val METCON_REBUILD_RULE =
  "Then check the metcon composition rules for every block that is not done, including the " +
    "earlier edits listed above, and rebuild a block if the change broke its balance."

internal const val TIME_BUDGET_RULE =
  "Keep the total duration within the time budget unless the athlete asks for a longer or " +
    "shorter session."

internal const val REWORK_INSTRUCTION =
  "Rework the workout according to the feedback. Change only blocks that are not done. " +
    "Every earlier edit and its feedback stay in force: $NO_RESTORE_RULE, and keep every " +
    "earlier constraint unless the new feedback explicitly asks to change it. $METCON_REBUILD_RULE " +
    "$TIME_BUDGET_RULE"

/**
 * The two messages of a feedback rework request (F6). The system instructions and the bounded
 * context are the same as for generation; the user message adds the current plan, the locked block
 * indices, every earlier edit of this workout and the one feedback line. Like the current workout,
 * these sections are added after the bounded context and are not part of
 * `GenerationMessages.contextBudget`. The response-language line comes first, so it reaches every
 * request that returns text the athlete reads.
 */
object ReworkMessages {
  fun build(
    context: CoachContext,
    record: WorkoutRecord,
    frozen: Set<Int>,
    feedback: String,
    today: LocalDate,
    language: TextLanguage = TextLanguage.EN,
  ): List<ChatMessage> =
    listOf(
      ChatMessage(ChatRole.SYSTEM, SystemPrompts.generation(PromptVersion.CURRENT)),
      ChatMessage(
        ChatRole.USER,
        responseLanguageLine(language) +
          "\n\n" +
          buildList {
            add(ContextSection(TODAY_TITLE, today.toString()))
            addAll(context.sections)
            add(ContextSection(CHECKIN_TITLE, checkinBody(record.checkin)))
            add(ContextSection(CURRENT_WORKOUT_TITLE, Json.encodeToString(record.plan)))
            add(ContextSection(COMPLETED_BLOCKS_TITLE, completedBody(frozen)))
            add(ContextSection(EDITS_TITLE, editsBody(record.edits)))
            add(ContextSection(FEEDBACK_TITLE, feedback))
          }
            .renderSections() +
          "\n\n" +
          REWORK_INSTRUCTION,
      ),
    )
}

private fun completedBody(frozen: Set<Int>): String =
  if (frozen.isEmpty()) NONE_DONE
  else
    "Blocks ${frozen.sorted().joinToString(", ")} are done. " +
      "Return them unchanged at the same positions."

/** One compact JSON line per edit, in time order, in the same format as a history digest. */
private fun editsBody(edits: List<Edit>): String =
  edits
    .sortedBy { it.at }
    .joinToString("\n") { digestJson.encodeToString(EditDigest.serializer(), it.digest()) }
    .ifEmpty { NONE_DONE }
