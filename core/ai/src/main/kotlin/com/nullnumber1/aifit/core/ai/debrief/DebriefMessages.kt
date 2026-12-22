package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.prompt.SystemPrompts
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.isRun
import com.nullnumber1.aifit.core.model.history.runRepeats

/** Added to both messages when the follow-up budget is spent (F19). */
internal const val NO_QUESTION_INSTRUCTION = "Do not ask a question: set question to null."

private const val PLAN_TITLE = "## Plan with zero-based indices"
private const val DRAFTS_TITLE = "## Timer drafts"
private const val RUN_TITLE = "## Run"
private const val EXCHANGE_TITLE = "## Exchange"
private const val LANGUAGE_TITLE = "## Language"
private const val NONE = "None."

/** The system and user messages of one debrief extraction request. */
internal object DebriefMessages {
  fun build(input: DebriefInput, forbidQuestion: Boolean): List<ChatMessage> =
    listOf(
      ChatMessage(
        ChatRole.SYSTEM,
        buildString {
          append(SystemPrompts.debrief())
          append('\n')
          append(
            if (input.language == TextLanguage.RU) "Write the question in Russian."
            else "Write the question in English.",
          )
          if (forbidQuestion) {
            append('\n')
            append(NO_QUESTION_INSTRUCTION)
          }
        },
      ),
      ChatMessage(
        ChatRole.USER,
        buildString {
          append(LANGUAGE_TITLE).append('\n').append(input.language.name).append("\n\n")
          append(PLAN_TITLE).append('\n').append(planBody(input)).append("\n\n")
          append(DRAFTS_TITLE).append('\n').append(draftsBody(input)).append("\n\n")
          append(RUN_TITLE).append('\n').append(runBody(input)).append("\n\n")
          append(EXCHANGE_TITLE).append('\n').append(exchangeBody(input.exchange))
          if (forbidQuestion) {
            append("\n\n")
            append(NO_QUESTION_INSTRUCTION)
          }
        },
      ),
    )
}

private fun planBody(input: DebriefInput): String =
  input.plan.blocks.indices
    .joinToString("\n") { blockIndex ->
      val block = input.plan.blocks[blockIndex]
      buildString {
        append("Block ").append(blockIndex).append(": ").append(block.kind.name).append(' ')
        append(block.format.name).append('\n')
        val timer = plannedTimer(block.timer)
        if (timer.isNotEmpty()) append("  Timer: ").append(timer).append('\n')
        block.items.indices.forEach { itemIndex ->
          val item = block.items[itemIndex]
          val dose = plannedDose(item)
          append("  Item ")
            .append(itemIndex)
            .append(": \"")
            .append(itemName(input, item))
            .append("\"")
          val planned = listOf(plannedRepeats(item, block.timer), dose).filter { it.isNotEmpty() }
          if (planned.isNotEmpty()) append(" planned ").append(planned.joinToString(" "))
          append('\n')
          repeat(item.sets ?: 0) { setIndex ->
            append("    Set ").append(setIndex).append(": planned")
            if (dose.isNotEmpty()) append(' ').append(dose)
            append('\n')
          }
        }
      }
        .trimEnd()
    }
    .ifEmpty { NONE }

private fun itemName(input: DebriefInput, item: Item): String =
  input.exerciseNames[item.exerciseId] ?: item.newExercise?.name ?: item.exerciseId ?: "unnamed"

/** Every value of the block timer that the plan has; empty for a block without a timer. */
private fun plannedTimer(timer: TimerSpec): String = buildList {
  timer.durationSec?.let { add("duration=${it}s") }
  timer.timeCapSec?.let { add("timeCap=${it}s") }
  timer.intervalSec?.let { add("interval=${it}s") }
  timer.workSec?.let { add("work=${it}s") }
  timer.restSec?.let { add("rest=${it}s") }
  timer.rounds?.let { add("rounds=$it") }
}
  .joinToString(" ")

/** The sets of an item, and for a run the repeats behind its planned total. */
private fun plannedRepeats(item: Item, timer: TimerSpec): String = buildList {
  item.sets?.let { add("sets=$it") }
  if (item.isRun()) add("repeats=${item.runRepeats(timer)}")
}
  .joinToString(" ")

/** Every dose the plan prescribes, including a load that is RPE or percent of one-rep max. */
private fun plannedDose(item: Item): String = buildList {
  item.reps?.let { add("reps=$it") }
  item.timeSec?.let { add("time=${it}s") }
  item.distanceM?.let { add("distance=${it}m") }
  val load = item.load
  load?.kg?.let { add("kg=$it") }
  load?.rpe?.let { add("rpe=$it") }
  load?.percent1rm?.let { add("percent1rm=$it") }
}
  .joinToString(" ")

private fun draftsBody(input: DebriefInput): String =
  input.metconDrafts
    .joinToString("\n") { draft ->
      buildList {
          draft.rounds?.let { add("rounds=$it") }
          draft.extraReps?.let { add("extraReps=$it") }
          draft.timeSec?.let { add("time=${it}s") }
          add("cappedOut=${draft.cappedOut}")
        }
        .joinToString(" ")
        .let { "Block ${draft.blockIndex}: $it" }
    }
    .ifEmpty { NONE }

private fun runBody(input: DebriefInput): String =
  if (input.runElapsedSec == null) NONE else "Elapsed time: ${input.runElapsedSec}s"

private fun exchangeBody(exchange: DebriefExchange): String = buildString {
  append("Debrief: ").append(exchange.text)
  exchange.turns.forEachIndexed { index, turn ->
    append("\nFollow-up ").append(index + 1).append(":\n")
    append("  Question: ").append(turn.question).append('\n')
    append("  Answer: ").append(turn.answer)
  }
}

/** Blocks with a score instead of plain sets. */
internal val Block.hasScore: Boolean
  get() =
    format in
      setOf(
        BlockFormat.Amrap,
        BlockFormat.Emom,
        BlockFormat.ForTime,
        BlockFormat.Intervals,
        BlockFormat.Tabata,
      )
