package com.nullnumber1.aifit.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Movement pattern used to balance whole-body sessions. */
@Serializable
enum class MovementPattern {
  @SerialName("squat") Squat,
  @SerialName("hinge") Hinge,
  @SerialName("push_horizontal") PushHorizontal,
  @SerialName("push_vertical") PushVertical,
  @SerialName("pull_horizontal") PullHorizontal,
  @SerialName("pull_vertical") PullVertical,
  @SerialName("carry") Carry,
  @SerialName("core") Core,
  @SerialName("locomotion") Locomotion,
  @SerialName("cardio") Cardio,
  @SerialName("mobility") Mobility,
  @SerialName("olympic") Olympic,
}

/** Gym equipment the AI may plan with. Availability is tracked separately ([EquipmentStatus]). */
@Serializable
enum class Equipment {
  @SerialName("bodyweight") Bodyweight,
  @SerialName("barbell") Barbell,
  @SerialName("dumbbell") Dumbbell,
  @SerialName("kettlebell") Kettlebell,
  @SerialName("pull_up_bar") PullUpBar,
  @SerialName("box") Box,
  @SerialName("medicine_ball") MedicineBall,
  @SerialName("wall_ball") WallBall,
  @SerialName("rings") Rings,
  @SerialName("rower") Rower,
  @SerialName("ski_erg") SkiErg,
  @SerialName("air_bike") AirBike,
  @SerialName("air_runner") AirRunner,
  @SerialName("jump_rope") JumpRope,
  @SerialName("bench") Bench,
  @SerialName("cable") Cable,
  @SerialName("band") Band,
  @SerialName("parallel_bars") ParallelBars,
  @SerialName("monkey_bars") MonkeyBars,
  @SerialName("low_bar") LowBar,
  @SerialName("treadmill") Treadmill,
  @SerialName("running_route") RunningRoute,
}

/** Readable name of a built-in item in the prompt, e.g. `RunningRoute` becomes `Running Route`. */
fun Equipment.displayName(): String =
  name.replace(Regex("([a-z])([A-Z])"), "$1 $2").replaceFirstChar { it.uppercase() }

@Serializable
enum class EquipmentStatus {
  @SerialName("available") Available,
  @SerialName("missing") Missing,
  @SerialName("unverified") Unverified,
}

/** Difficulty of a catalog exercise as recorded by its source; absent for handwritten movements. */
@Serializable
enum class ExerciseLevel {
  @SerialName("beginner") Beginner,
  @SerialName("intermediate") Intermediate,
  @SerialName("expert") Expert,
}

/** Stable identifier of a catalog exercise, e.g. `barbell_back_squat`. */
@JvmInline
@Serializable
value class ExerciseId(val value: String) {
  /** Ids of owner-confirmed exercises always carry the reserved [CUSTOM_PREFIX]. */
  fun isCustom(): Boolean = value.startsWith(CUSTOM_PREFIX)

  companion object {
    /** Reserved for owner-confirmed exercises; bundled catalog assets never use it. */
    const val CUSTOM_PREFIX = "custom_"
  }
}

/**
 * The generated catalog writes `partner: "required"` for exercises that cannot be done alone. The
 * field is absent everywhere else, including custom movements, which decodes as false.
 */
object PartnerRequirementSerializer : KSerializer<Boolean> {
  override val descriptor: SerialDescriptor =
    PrimitiveSerialDescriptor("PartnerRequirement", PrimitiveKind.STRING)

  override fun deserialize(decoder: Decoder): Boolean = decoder.decodeString() == "required"

  override fun serialize(encoder: Encoder, value: Boolean) {
    encoder.encodeString(if (value) "required" else "optional")
  }
}

@Serializable
data class Exercise(
  val id: ExerciseId,
  val name: String,
  val pattern: MovementPattern,
  val equipment: List<Equipment>,
  /**
   * Alternative equipment sets: the exercise is usable when every item of any one set is available.
   * A flat asset entry has no field and decodes as one set containing [equipment]; an explicit
   * field wins over the flat list, which is kept for storage and `newExercise`.
   */
  val equipmentOptions: List<List<Equipment>> = listOf(equipment),
  val primaryMuscles: List<String> = emptyList(),
  val instructions: List<String> = emptyList(),
  /** Asset paths of technique images; empty for custom movements. */
  val images: List<String> = emptyList(),
  /** Difficulty from the source; null for handwritten, custom and legacy entries. */
  val level: ExerciseLevel? = null,
  /**
   * True when the source instructions need a partner; such exercises are not planned by default.
   */
  @Serializable(with = PartnerRequirementSerializer::class)
  @SerialName("partner")
  val requiresPartner: Boolean = false,
)
