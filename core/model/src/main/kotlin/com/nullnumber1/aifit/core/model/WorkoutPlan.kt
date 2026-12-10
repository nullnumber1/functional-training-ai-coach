package com.nullnumber1.aifit.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The workout the AI returns. These classes ARE the response contract: the JSON Schema sent to the
 * model is generated from them (see JsonSchema), and the app validates every response with
 * WorkoutValidator before showing it.
 *
 * Schema rules (see JsonSchema for the two provider dialects):
 * - a nullable property decodes as null whether the answer omits it or sends an explicit null; its
 *   schema form (optional for Anthropic, required with a null branch for OpenAI strict) is chosen
 *   by the dialect;
 * - no polymorphism: alternatives are separate optional fields;
 * - numeric limits are NOT expressed as JSON Schema keywords (unsupported by some providers) — the
 *   validator checks them, while @SchemaDescription gives the model the units and rules in prose.
 */

@Serializable
data class WorkoutPlan(
  val title: String,
  /** 2–3 lines: why this session looks like this. Required by docs/requirements.md F4. */
  val rationale: String,
  @SchemaDescription("Whole workout, close to the check-in time") val estimatedMinutes: Int,
  val blocks: List<Block>,
)

@Serializable
enum class BlockKind {
  @SerialName("warmup") Warmup,
  @SerialName("strength") Strength,
  @SerialName("metcon") Metcon,
  @SerialName("mobility") Mobility,
}

@Serializable
enum class BlockFormat {
  /** Classic sets × reps with rest between sets. */
  @SerialName("sets") Sets,
  @SerialName("amrap") Amrap,
  @SerialName("emom") Emom,
  @SerialName("for_time") ForTime,
  @SerialName("intervals") Intervals,
  @SerialName("tabata") Tabata,
  /** Untimed sequence: warm-up or stretching flow. */
  @SerialName("flow") Flow,
}

@Serializable
data class Block(
  val kind: BlockKind,
  @SchemaDescription(
    "amrap: durationSec; emom: intervalSec, rounds; for_time: timeCapSec; sets, flow: none",
  )
  val format: BlockFormat,
  val timer: TimerSpec,
  val items: List<Item>,
  val note: String?,
)

/** Timer parameters. Which fields are required depends on [BlockFormat]; see WorkoutValidator. */
@Serializable
@SchemaDescription(
  "Seconds except rounds (a count); intervals and tabata need workSec, restSec, rounds",
)
data class TimerSpec(
  @SchemaDescription("Duration in seconds (amrap)") val durationSec: Int?,
  @SchemaDescription("Time cap in seconds (for_time)") val timeCapSec: Int?,
  @SchemaDescription("Interval in seconds (emom)") val intervalSec: Int?,
  @SchemaDescription("Work interval in seconds (intervals, tabata)") val workSec: Int?,
  @SchemaDescription("Rest between rounds in seconds; 0 allowed (intervals, tabata)")
  val restSec: Int?,
  @SchemaDescription("Number of rounds (a count, not seconds); emom, intervals, tabata")
  val rounds: Int?,
)

@Serializable
@SchemaDescription("Exactly one of exerciseId (from the catalog) or newExercise")
data class Item(
  /** Catalog exercise. Exactly one of [exerciseId] and [newExercise] is set. */
  val exerciseId: String?,
  val newExercise: NewExercise?,
  @SchemaDescription("Number of sets; required for format sets") val sets: Int?,
  @SchemaDescription("At least one of reps, timeSec, distanceM, calories") val reps: Int?,
  @SchemaDescription("Duration in seconds") val timeSec: Int?,
  @SchemaDescription("Distance in meters") val distanceM: Int?,
  @SchemaDescription("Calories (kcal)") val calories: Int?,
  val load: Load?,
  @SchemaDescription("Rest between sets in seconds; 0 allowed") val restSec: Int?,
  val note: String?,
)

/** Prescribed load: one of absolute kg, RPE (1–10) or percent of 1RM. */
@Serializable
@SchemaDescription("Exactly one of kg, rpe, percent1rm")
data class Load(
  @SchemaDescription("Total load in kg, up to 400") val kg: Double?,
  @SchemaDescription("Rate of perceived exertion, 1–10") val rpe: Double?,
  @SchemaDescription("Percent of one-rep max, 1–100") val percent1rm: Double?,
)

/** A movement the catalog lacks. Added to the catalog only after the owner confirms it (F5). */
@Serializable
data class NewExercise(
  val name: String,
  val pattern: MovementPattern,
  val equipment: List<Equipment>,
  val description: String,
)
