package com.nullnumber1.aifit.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.time.Instant

/*
 * Schema v1 (decision D17): the plan is one JSON column, facts point into it by index. Every child
 * table is deleted with its workout (ON DELETE CASCADE).
 */

@Entity(tableName = "workout", indices = [Index("status"), Index("created_at")])
data class WorkoutEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "created_at") val createdAt: Instant,
  val status: WorkoutStatus,
  @ColumnInfo(name = "checkin_json") val checkin: Checkin?,
  @ColumnInfo(name = "plan_json") val plan: WorkoutPlan,
  @ColumnInfo(name = "prompt_version") val promptVersion: Int,
  @ColumnInfo(name = "completed_at") val completedAt: Instant?,
  @ColumnInfo(name = "completed_blocks_json") val completedBlocks: Set<Int>,
  @ColumnInfo(name = "started_at") val startedAt: Instant? = null,
  @ColumnInfo(name = "place_id") val placeId: String? = null,
  @ColumnInfo(name = "debrief_pending") val debriefPending: Boolean = false,
)

@Entity(
  tableName = "workout_edit",
  foreignKeys =
    [
      ForeignKey(
        entity = WorkoutEntity::class,
        parentColumns = ["id"],
        childColumns = ["workout_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
  indices = [Index("workout_id")],
)
data class WorkoutEditEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "workout_id") val workoutId: String,
  val at: Instant,
  val source: EditSource,
  @ColumnInfo(name = "feedback_text") val feedbackText: String?,
  @ColumnInfo(name = "before_json") val before: WorkoutPlan,
  @ColumnInfo(name = "after_json") val after: WorkoutPlan,
)

@Entity(
  tableName = "set_log",
  primaryKeys = ["workout_id", "block_index", "item_index", "set_index"],
  foreignKeys =
    [
      ForeignKey(
        entity = WorkoutEntity::class,
        parentColumns = ["id"],
        childColumns = ["workout_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
)
data class SetLogEntity(
  @ColumnInfo(name = "workout_id") val workoutId: String,
  @ColumnInfo(name = "block_index") val blockIndex: Int,
  @ColumnInfo(name = "item_index") val itemIndex: Int,
  @ColumnInfo(name = "set_index") val setIndex: Int,
  val kg: Double?,
  val reps: Int?,
  @ColumnInfo(name = "time_sec") val timeSec: Int?,
  val done: Boolean,
  @ColumnInfo(name = "distance_m") val distanceM: Double? = null,
  /** Who wrote the fact: a run is a set log with a distance or a time (v4, F19). */
  val source: FactSource = FactSource.Manual,
)

@Entity(
  tableName = "metcon_result",
  primaryKeys = ["workout_id", "block_index"],
  foreignKeys =
    [
      ForeignKey(
        entity = WorkoutEntity::class,
        parentColumns = ["id"],
        childColumns = ["workout_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
)
data class MetconResultEntity(
  @ColumnInfo(name = "workout_id") val workoutId: String,
  @ColumnInfo(name = "block_index") val blockIndex: Int,
  val rounds: Int?,
  @ColumnInfo(name = "extra_reps") val extraReps: Int?,
  @ColumnInfo(name = "time_sec") val timeSec: Int?,
  @ColumnInfo(name = "capped_out") val cappedOut: Boolean,
  /** Who wrote the result: an automatic timer draft or a debrief result (v4, F19). */
  val source: FactSource = FactSource.Manual,
)

@Entity(
  tableName = "feedback",
  foreignKeys =
    [
      ForeignKey(
        entity = WorkoutEntity::class,
        parentColumns = ["id"],
        childColumns = ["workout_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
)
data class FeedbackEntity(
  @PrimaryKey @ColumnInfo(name = "workout_id") val workoutId: String,
  val effort: Int,
  @ColumnInfo(name = "how_it_went") val howItWent: String?,
  @ColumnInfo(name = "block_ratings_json") val blockRatings: Map<Int, BlockRating>,
  /** Follow-up turns as JSON; `[]` for rows written before the debrief stored them (F19). */
  @ColumnInfo(name = "follow_up_json", defaultValue = "'[]'")
  val followUp: List<FollowUpTurn> = emptyList(),
)

/**
 * The summary form of a workout in progress, before it is saved as [FeedbackEntity] (v8, F19). It
 * is not part of [WorkoutWithDetails]: typing a note must not reload the lists of workouts, and a
 * backup does not contain it.
 */
@Entity(
  tableName = "debrief_draft",
  foreignKeys =
    [
      ForeignKey(
        entity = WorkoutEntity::class,
        parentColumns = ["id"],
        childColumns = ["workout_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
)
data class DebriefDraftEntity(
  @PrimaryKey @ColumnInfo(name = "workout_id") val workoutId: String,
  val effort: Int?,
  @ColumnInfo(name = "how_it_went") val howItWent: String,
  @ColumnInfo(name = "block_ratings_json") val blockRatings: Map<Int, BlockRating>,
  val revision: Long,
)

@Entity(tableName = "custom_exercise")
data class CustomExerciseEntity(
  @PrimaryKey val id: String,
  val name: String,
  val pattern: MovementPattern,
  @ColumnInfo(name = "equipment_json") val equipment: List<Equipment>,
  val description: String,
  @ColumnInfo(name = "created_at") val createdAt: Instant,
)

/** A place from F17; [lat] and [lon] are a coarse optional point. */
@Entity(tableName = "place")
data class PlaceEntity(
  @PrimaryKey val id: String,
  val name: String,
  val type: PlaceType,
  val lat: Double? = null,
  val lon: Double? = null,
  @ColumnInfo(name = "weather_matters") val weatherMatters: Boolean = false,
  /** Monotonic creation ordinal: lower means older. The v5 migration seeds it from rowid. */
  @ColumnInfo(name = "created_order", defaultValue = "0") val createdOrder: Long = 0L,
  /** One free-text note about counts, weights and limits of the inventory (F2). */
  @ColumnInfo(name = "inventory_note") val inventoryNote: String? = null,
)

/** One inventory item of one place; [ref] points into the equipment pool. */
@Entity(
  tableName = "place_equipment",
  primaryKeys = ["place_id", "equipment_ref"],
  foreignKeys =
    [
      ForeignKey(
        entity = PlaceEntity::class,
        parentColumns = ["id"],
        childColumns = ["place_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
  indices = [Index("place_id")],
)
data class PlaceEquipmentEntity(
  @ColumnInfo(name = "place_id") val placeId: String,
  @ColumnInfo(name = "equipment_ref") val ref: EquipmentRef,
  val status: EquipmentStatus,
)

/** User-defined pool items (F2). */
@Entity(tableName = "custom_equipment")
data class CustomEquipmentEntity(@PrimaryKey val id: String, val name: String)

/** Portable items selected for a check-in (F3). */
@Entity(tableName = "carried_equipment")
data class CarriedEquipmentEntity(
  @PrimaryKey @ColumnInfo(name = "equipment_ref") val ref: EquipmentRef,
)

/** The single profile row; [id] is always [ProfileEntity.ID]. */
@Entity(tableName = "profile")
data class ProfileEntity(
  @PrimaryKey val id: Int = ID,
  val seed: String,
  @ColumnInfo(name = "frequency_per_week") val frequencyPerWeek: Int,
) {
  companion object {
    const val ID = 1
  }
}

@Entity(tableName = "coach_journal")
data class CoachJournalEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val text: String,
  @ColumnInfo(name = "created_at") val createdAt: Instant,
  @ColumnInfo(name = "covered_completed_count") val coveredCompletedCount: Int,
)

/**
 * A workout row with everything that hangs off it: the whole `WorkoutRecord` in table form.
 *
 * Room does not order the rows of an `@Relation`, so callers must sort them: [edits] by the
 * auto-generated id (insertion order, the edit chain; `at` can go backwards after a clock shift,
 * D19), [setLogs] by `(block_index, item_index, set_index)` and [metconResults] by `block_index`.
 * The mapper in `:core:data` (`WorkoutWithDetails.toRecord`) applies this order.
 */
data class WorkoutWithDetails(
  @Embedded val workout: WorkoutEntity,
  @Relation(parentColumn = "id", entityColumn = "workout_id") val edits: List<WorkoutEditEntity>,
  @Relation(parentColumn = "id", entityColumn = "workout_id") val setLogs: List<SetLogEntity>,
  @Relation(parentColumn = "id", entityColumn = "workout_id")
  val metconResults: List<MetconResultEntity>,
  @Relation(parentColumn = "id", entityColumn = "workout_id") val feedback: FeedbackEntity?,
)
