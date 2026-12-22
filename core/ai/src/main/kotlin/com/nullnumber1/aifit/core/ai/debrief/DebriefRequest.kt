package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.MAX_OUTPUT_TOKENS
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.ai.structured.StructuredFailureReason
import com.nullnumber1.aifit.core.ai.structured.extractJsonObject
import com.nullnumber1.aifit.core.ai.structured.isSchemaUnsupported
import com.nullnumber1.aifit.core.ai.structured.schemaDialectFor
import com.nullnumber1.aifit.core.ai.structured.withSchemaInPrompt
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.JsonSchema
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.isRun
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val SCHEMA_NAME = "debrief"
private const val MAX_RETRIES = 2

/** No more than three follow-up questions in one debrief (F19). */
const val MAX_FOLLOW_UPS = 3

// Actuals may exceed the plan limits: a hard set can overshoot reps or a capped run can pass its
// target. These are sanity bounds on what a debrief can plausibly state, not dosage limits.
private const val MAX_REPS = 500
private const val MAX_KG = 500.0
private const val MAX_TIME_SEC = 86_400
private const val MAX_DISTANCE_M = 100_000.0
private const val MAX_ROUNDS = 200
private const val MAX_EXTRA_REPS = 2_000

private val MISSING_FIELDS =
  setOf("done", "reps", "kg", "timeSec", "distanceM", "rounds", "extraReps", "cappedOut")

private val RUN_FIELDS = setOf("distanceM", "timeSec")
private val BLOCK_SCORE_FIELDS = setOf("rounds", "extraReps", "timeSec", "cappedOut")

/**
 * One field of one planned set, block item or block; facts and missing references share this key.
 */
private data class FieldKey(val block: Int, val item: Int?, val set: Int?, val field: String)

/**
 * The distance or time of one repeat of a run is a missing value of the whole run, because the run
 * is stored as a total (#658). Every other reference stays as it is.
 */
private fun MissingField.ofWholeRun(item: Item?): MissingField =
  if (item?.isRun() == true && field in RUN_FIELDS) copy(setIndex = null) else this

/** Outcome of a debrief extraction, including every completion attempt that was made. */
sealed interface DebriefOutcome {
  data class Success(
    val result: DebriefResult,
    val attempts: Int,
    val usage: Usage,
  ) : DebriefOutcome

  data class Failure(
    val errors: List<String>,
    val reason: StructuredFailureReason,
    val attempts: Int,
    val usage: Usage,
  ) : DebriefOutcome
}

private data class Checked(val result: DebriefResult?, val errors: List<String>)

/**
 * Turns the whole debrief exchange into facts and the next follow-up question (F19). Uses the same
 * client, generated schema, provider dialect, schema-in-prompt fallback, support cache and two
 * repair attempts as workout generation; the answer is decoded from a schema generated out of
 * [DebriefResult], never from a hand-written one.
 */
class DebriefRequest(
  private val client: ChatClient,
  private val baseUrl: String = "",
  private val model: String = "",
  private val schemaSupport: SchemaSupportCache = SchemaSupportCache.processWide,
) {
  private val schema = JsonSchema.of(DebriefResult.serializer(), schemaDialectFor(baseUrl))
  private val json = Json {
    ignoreUnknownKeys = false
    explicitNulls = false
  }

  /**
   * Extracts facts from [input]. With [noFollowUp] the model is told not to ask: an automatic
   * extraction has no UI to put a question in, so unknown fields simply stay missing (F19).
   */
  suspend operator fun invoke(input: DebriefInput, noFollowUp: Boolean = false): DebriefOutcome {
    val forbidQuestion = noFollowUp || input.exchange.turns.size >= MAX_FOLLOW_UPS
    val messages = DebriefMessages.build(input, forbidQuestion)
    var withResponseFormat = !schemaSupport.isUnsupported(baseUrl, model)
    var requestMessages = if (withResponseFormat) messages else messages.withSchemaInPrompt(schema)
    var maxAttempts = MAX_RETRIES + 1
    var lastErrors = emptyList<String>()
    var promptTokens = 0
    var completionTokens = 0
    var attempt = 0
    var outcome: DebriefOutcome? = null

    while (outcome == null && attempt < maxAttempts) {
      attempt++
      val answer =
        if (withResponseFormat) {
          client.completeStream(requestMessages, schema, SCHEMA_NAME, MAX_OUTPUT_TOKENS)
        } else {
          client.completeTextStream(requestMessages, MAX_OUTPUT_TOKENS)
        }
      when (answer) {
        is AiResult.Failure ->
          if (schemaRejected(answer.error, withResponseFormat)) {
            schemaSupport.markUnsupported(baseUrl, model)
            withResponseFormat = false
            maxAttempts++
            requestMessages = requestMessages.withSchemaInPrompt(schema)
          } else {
            outcome = clientFailure(answer.error, attempt, promptTokens, completionTokens)
          }
        is AiResult.Success -> {
          val used = answer.value.usage ?: Usage(0, 0)
          promptTokens += used.promptTokens
          completionTokens += used.completionTokens
          val parsed = parse(answer.value.content, withResponseFormat)
          val checked =
            if (parsed.result == null) parsed
            else validate(input.plan, parsed.result, forbidQuestion)
          if (checked.result != null && checked.errors.isEmpty()) {
            outcome =
              DebriefOutcome.Success(checked.result, attempt, Usage(promptTokens, completionTokens))
          } else {
            lastErrors = checked.errors
            requestMessages = requestMessages + repairMessages(answer.value.content, lastErrors)
          }
        }
      }
    }
    return outcome
      ?: DebriefOutcome.Failure(
        errors = lastErrors,
        reason = StructuredFailureReason.RetriesExhausted,
        attempts = attempt,
        usage = Usage(promptTokens, completionTokens),
      )
  }

  private fun schemaRejected(error: AiError, withResponseFormat: Boolean): Boolean =
    withResponseFormat && isSchemaUnsupported(error)

  private fun clientFailure(
    error: AiError,
    attempt: Int,
    promptTokens: Int,
    completionTokens: Int,
  ) =
    DebriefOutcome.Failure(
      errors = emptyList(),
      reason = StructuredFailureReason.ClientError(error),
      attempts = attempt,
      usage = Usage(promptTokens, completionTokens),
    )

  private fun parse(content: String, withResponseFormat: Boolean): Checked =
    try {
      val text = if (withResponseFormat) content else extractJsonObject(content)
      Checked(json.decodeFromString<DebriefResult>(text), emptyList())
    } catch (e: SerializationException) {
      Checked(
        null,
        listOf(client.errorDetail("invalid debrief JSON: ${e.message ?: "unknown parsing error"}")),
      )
    }

  private fun repairMessages(rejected: String, errors: List<String>) =
    listOf(
      ChatMessage(role = ChatRole.ASSISTANT, content = rejected),
      ChatMessage(
        role = ChatRole.USER,
        content =
          buildString {
            append(
              "The previous debrief extraction was rejected. Return only a corrected JSON result.",
            )
            append("\nProblems to fix:")
            errors.forEach { append("\n- ").append(it) }
          },
      ),
    )

  private fun validate(plan: WorkoutPlan, result: DebriefResult, forbidQuestion: Boolean): Checked {
    val errors = mutableListOf<String>()
    val sets = validateSets(plan, result.sets, errors)
    val blocks = validateBlocks(plan, result.blocks, errors)
    val runs = validateRuns(plan, result.runs, errors)
    val provided = providedFields(sets, blocks, runs) + runTotalKeys(plan, sets, runs)
    val missing = validateMissing(plan, result.missing, provided, errors)
    addRequiredKg(plan, sets, provided, missing)
    val question =
      when {
        forbidQuestion || missing.isEmpty() -> null
        result.question.isNullOrBlank() -> {
          errors +=
            "missing fields require one short question about " +
              missing.joinToString { it.describe() }
          null
        }
        else -> result.question
      }
    return Checked(DebriefResult(sets, blocks, runs, missing, question), errors)
  }

  /** Non-null fact fields are the references already answered by the model. */
  private fun providedFields(
    sets: List<SetFact>,
    blocks: List<BlockFact>,
    runs: List<RunFact>,
  ): Set<FieldKey> = setKeys(sets) + blockKeys(blocks) + runKeys(runs)

  private fun setKeys(facts: List<SetFact>): Set<FieldKey> = buildSet {
    facts.forEach { fact ->
      val key = { field: String -> FieldKey(fact.blockIndex, fact.itemIndex, fact.setIndex, field) }
      if (fact.done) add(key("done"))
      fact.reps?.let { add(key("reps")) }
      fact.kg?.let { add(key("kg")) }
      fact.timeSec?.let { add(key("timeSec")) }
      fact.distanceM?.let { add(key("distanceM")) }
    }
  }

  private fun blockKeys(facts: List<BlockFact>): Set<FieldKey> = buildSet {
    facts.forEach { fact ->
      val key = { field: String -> FieldKey(fact.blockIndex, null, null, field) }
      fact.rounds?.let { add(key("rounds")) }
      fact.extraReps?.let { add(key("extraReps")) }
      fact.timeSec?.let { add(key("timeSec")) }
      fact.cappedOut?.let { add(key("cappedOut")) }
    }
  }

  private fun runKeys(facts: List<RunFact>): Set<FieldKey> = buildSet {
    facts.forEach { fact ->
      val key = { field: String -> FieldKey(fact.blockIndex, fact.itemIndex, null, field) }
      fact.distanceM?.let { add(key("distanceM")) }
      fact.timeSec?.let { add(key("timeSec")) }
    }
  }

  /** Totals of the run items that the set facts and the run fact give together (#658). */
  private fun runTotalKeys(
    plan: WorkoutPlan,
    sets: List<SetFact>,
    runs: List<RunFact>,
  ): Set<FieldKey> = buildSet {
    plan.blocks.forEachIndexed { blockIndex, block ->
      block.items.forEachIndexed { itemIndex, item ->
        if (!item.isRun()) return@forEachIndexed
        val run = runs.find { it.blockIndex == blockIndex && it.itemIndex == itemIndex }
        val repeats = sets.filter { it.blockIndex == blockIndex && it.itemIndex == itemIndex }
        val key = { field: String -> FieldKey(blockIndex, itemIndex, null, field) }
        totalDistanceM(run, repeats)?.let { add(key("distanceM")) }
        totalTimeSec(run, repeats)?.let { add(key("timeSec")) }
      }
    }
  }

  private fun validateSets(
    plan: WorkoutPlan,
    facts: List<SetFact>,
    errors: MutableList<String>,
  ): List<SetFact> = buildList {
    val seen = HashSet<Triple<Int, Int, Int>>()
    facts.forEach { fact ->
      val block = plan.blocks.getOrNull(fact.blockIndex)
      if (block == null) {
        errors += "set fact references unknown block ${fact.blockIndex}"
        return@forEach
      }
      val item = block.items.getOrNull(fact.itemIndex)
      if (item == null) {
        errors += "set fact references unknown item ${fact.itemIndex} in block ${fact.blockIndex}"
        return@forEach
      }
      if (fact.setIndex !in 0 until (item.sets ?: 0)) {
        errors +=
          "set fact references unknown set ${fact.setIndex} in block ${fact.blockIndex} item ${fact.itemIndex}"
        return@forEach
      }
      if (!seen.add(Triple(fact.blockIndex, fact.itemIndex, fact.setIndex))) {
        errors +=
          "duplicate set fact for block ${fact.blockIndex} item ${fact.itemIndex} set ${fact.setIndex}"
        return@forEach
      }
      bounds("reps", fact.reps, 0, MAX_REPS, errors)
      bounds("kg", fact.kg, 0.0, MAX_KG, errors)
      bounds("timeSec", fact.timeSec, 0, MAX_TIME_SEC, errors)
      bounds("distanceM", fact.distanceM, 0.0, MAX_DISTANCE_M, errors)
      // A run may have no planned distance or time: what the athlete ran is still its result.
      val isRun = item.isRun()
      // An athlete can add weight even when the plan prescribes bodyweight, RPE or percent; keep
      // it.
      add(
        fact.copy(
          reps = fact.reps?.takeIf { item.reps != null },
          kg = fact.kg,
          timeSec = fact.timeSec?.takeIf { isRun || item.timeSec != null },
          distanceM = fact.distanceM?.takeIf { isRun || item.distanceM != null },
        ),
      )
    }
  }

  private fun validateBlocks(
    plan: WorkoutPlan,
    facts: List<BlockFact>,
    errors: MutableList<String>,
  ): List<BlockFact> = buildList {
    val seen = HashSet<Int>()
    facts.forEach { fact ->
      val block = plan.blocks.getOrNull(fact.blockIndex)
      if (block == null) {
        errors += "block fact references unknown block ${fact.blockIndex}"
        return@forEach
      }
      if (!block.hasScore) return@forEach
      if (!seen.add(fact.blockIndex)) {
        errors += "duplicate block fact for block ${fact.blockIndex}"
        return@forEach
      }
      bounds("rounds", fact.rounds, 0, MAX_ROUNDS, errors)
      bounds("extraReps", fact.extraReps, 0, MAX_EXTRA_REPS, errors)
      bounds("timeSec", fact.timeSec, 0, MAX_TIME_SEC, errors)
      add(fact)
    }
  }

  private fun validateRuns(
    plan: WorkoutPlan,
    facts: List<RunFact>,
    errors: MutableList<String>,
  ): List<RunFact> = buildList {
    val seen = HashSet<Pair<Int, Int>>()
    facts.forEach { fact ->
      val item = plan.blocks.getOrNull(fact.blockIndex)?.items?.getOrNull(fact.itemIndex)
      if (item == null) {
        errors += "run fact references unknown item ${fact.itemIndex} in block ${fact.blockIndex}"
        return@forEach
      }
      // A timed plank has a time but is not a run; a run fact on it has no field to fill.
      if (!item.isRun()) return@forEach
      if (!seen.add(fact.blockIndex to fact.itemIndex)) {
        errors += "duplicate run fact for block ${fact.blockIndex} item ${fact.itemIndex}"
        return@forEach
      }
      bounds("distanceM", fact.distanceM, 0.0, MAX_DISTANCE_M, errors)
      bounds("timeSec", fact.timeSec, 0, MAX_TIME_SEC, errors)
      add(fact)
    }
  }

  /** Names the exact field in repair messages, including references added by validation. */
  private fun MissingField.describe(): String = buildString {
    append(field).append(" for block ").append(blockIndex)
    itemIndex?.let { append(" item ").append(it) }
    setIndex?.let { append(" set ").append(it) }
  }

  /**
   * A missing reference is useful only when the plan has that field and no returned fact already
   * answers it. Fields the plan does not have are dropped, like their facts.
   */
  private fun validateMissing(
    plan: WorkoutPlan,
    refs: List<MissingField>,
    provided: Set<FieldKey>,
    errors: MutableList<String>,
  ): MutableList<MissingField> {
    val kept = mutableListOf<MissingField>()
    refs.forEach { ref ->
      val block = plan.blocks.getOrNull(ref.blockIndex)
      if (block == null) {
        errors += "missing reference points to unknown block ${ref.blockIndex}"
        return@forEach
      }
      val item = ref.itemIndex?.let { block.items.getOrNull(it) }
      if (ref.itemIndex != null && item == null) {
        errors +=
          "missing reference points to unknown item ${ref.itemIndex} in block ${ref.blockIndex}"
        return@forEach
      }
      if (ref.setIndex != null && (item == null || ref.setIndex !in 0 until (item.sets ?: 0))) {
        errors += "missing reference points to unknown set ${ref.setIndex}"
        return@forEach
      }
      if (ref.field !in MISSING_FIELDS) {
        errors += "unknown missing field ${ref.field}"
        return@forEach
      }
      val target = ref.ofWholeRun(item)
      val key = FieldKey(target.blockIndex, target.itemIndex, target.setIndex, target.field)
      if (key in provided || target in kept || !applicable(target, block, item)) return@forEach
      kept += target
    }
    return kept
  }

  private fun applicable(ref: MissingField, block: Block, item: Item?): Boolean =
    when {
      ref.setIndex != null && item != null -> applicableSetField(item, ref.field)
      ref.itemIndex == null && ref.setIndex == null -> block.hasScore && blockField(ref.field)
      item != null && ref.setIndex == null -> ref.field in RUN_FIELDS && item.isRun()
      else -> false
    }

  private fun applicableSetField(item: Item, field: String): Boolean =
    when (field) {
      "done" -> true
      "reps" -> item.reps != null
      "timeSec" -> item.timeSec != null
      "distanceM" -> item.distanceM != null
      "kg" -> item.load != null
      else -> false
    }

  private fun blockField(field: String): Boolean = field in BLOCK_SCORE_FIELDS

  /**
   * An RPE or percent load cannot be answered with "as planned": its kg must be asked for. A set
   * the athlete reported as skipped has no weight to ask about.
   */
  private fun addRequiredKg(
    plan: WorkoutPlan,
    sets: List<SetFact>,
    provided: Set<FieldKey>,
    missing: MutableList<MissingField>,
  ) {
    val skipped =
      sets
        .filterNot { it.done }
        .map { Triple(it.blockIndex, it.itemIndex, it.setIndex) }
        .toHashSet()
    plan.blocks.forEachIndexed { blockIndex, block ->
      block.items.forEachIndexed { itemIndex, item ->
        val load = item.load
        if (load?.kg != null || (load?.rpe == null && load?.percent1rm == null)) {
          return@forEachIndexed
        }
        repeat(item.sets ?: 0) { setIndex ->
          if (Triple(blockIndex, itemIndex, setIndex) in skipped) return@repeat
          val ref = MissingField(blockIndex, itemIndex, setIndex, "kg")
          if (FieldKey(blockIndex, itemIndex, setIndex, "kg") !in provided && ref !in missing) {
            missing += ref
          }
        }
      }
    }
  }

  private fun bounds(name: String, value: Int?, min: Int, max: Int, errors: MutableList<String>) {
    if (value != null && value !in min..max) {
      errors += "$name must be between $min and $max, got $value"
    }
  }

  private fun bounds(
    name: String,
    value: Double?,
    min: Double,
    max: Double,
    errors: MutableList<String>,
  ) {
    if (value != null && (value.isNaN() || value !in min..max)) {
      errors += "$name must be between $min and $max, got $value"
    }
  }
}
