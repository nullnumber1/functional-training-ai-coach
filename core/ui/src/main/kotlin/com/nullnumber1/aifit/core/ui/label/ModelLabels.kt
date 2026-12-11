package com.nullnumber1.aifit.core.ui.label

import androidx.annotation.StringRes
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.ExerciseLevel
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.R

// A table keeps the 22-entry mapping below detekt's cyclomatic limit; ModelLabelsTest iterates
// Equipment.entries, so a missing value fails a test rather than waiting for a runtime lookup.
private val equipmentLabels =
  mapOf(
    Equipment.Bodyweight to R.string.label_equipment_bodyweight,
    Equipment.Barbell to R.string.label_equipment_barbell,
    Equipment.Dumbbell to R.string.label_equipment_dumbbell,
    Equipment.Kettlebell to R.string.label_equipment_kettlebell,
    Equipment.PullUpBar to R.string.label_equipment_pull_up_bar,
    Equipment.Box to R.string.label_equipment_box,
    Equipment.MedicineBall to R.string.label_equipment_medicine_ball,
    Equipment.WallBall to R.string.label_equipment_wall_ball,
    Equipment.Rings to R.string.label_equipment_rings,
    Equipment.Rower to R.string.label_equipment_rower,
    Equipment.SkiErg to R.string.label_equipment_ski_erg,
    Equipment.AirBike to R.string.label_equipment_air_bike,
    Equipment.AirRunner to R.string.label_equipment_air_runner,
    Equipment.JumpRope to R.string.label_equipment_jump_rope,
    Equipment.Bench to R.string.label_equipment_bench,
    Equipment.Cable to R.string.label_equipment_cable,
    Equipment.Band to R.string.label_equipment_band,
    Equipment.ParallelBars to R.string.label_equipment_parallel_bars,
    Equipment.MonkeyBars to R.string.label_equipment_monkey_bars,
    Equipment.LowBar to R.string.label_equipment_low_bar,
    Equipment.Treadmill to R.string.label_equipment_treadmill,
    Equipment.RunningRoute to R.string.label_equipment_running_route,
  )

/** Resource id of the user-facing name; resolve it with `stringResource(labelRes())`. */
@StringRes fun Equipment.labelRes(): Int = equipmentLabels.getValue(this)

/** Resource id of the availability name used in the inventory and equipment filters. */
@StringRes
fun EquipmentStatus.labelRes(): Int =
  when (this) {
    EquipmentStatus.Available -> R.string.label_equipment_status_available
    EquipmentStatus.Missing -> R.string.label_equipment_status_missing
    EquipmentStatus.Unverified -> R.string.label_equipment_status_not_checked
  }

/** Resource id of the movement pattern name used in the catalog filters and history. */
@StringRes
fun MovementPattern.labelRes(): Int =
  when (this) {
    MovementPattern.Squat -> R.string.label_pattern_squat
    MovementPattern.Hinge -> R.string.label_pattern_hinge
    MovementPattern.PushHorizontal -> R.string.label_pattern_push_horizontal
    MovementPattern.PushVertical -> R.string.label_pattern_push_vertical
    MovementPattern.PullHorizontal -> R.string.label_pattern_pull_horizontal
    MovementPattern.PullVertical -> R.string.label_pattern_pull_vertical
    MovementPattern.Carry -> R.string.label_pattern_carry
    MovementPattern.Core -> R.string.label_pattern_core
    MovementPattern.Locomotion -> R.string.label_pattern_locomotion
    MovementPattern.Cardio -> R.string.label_pattern_cardio
    MovementPattern.Mobility -> R.string.label_pattern_mobility
    MovementPattern.Olympic -> R.string.label_pattern_olympic
  }

/** Resource id of the exercise difficulty name used on the detail screen. */
@StringRes
fun ExerciseLevel.labelRes(): Int =
  when (this) {
    ExerciseLevel.Beginner -> R.string.exercise_level_beginner
    ExerciseLevel.Intermediate -> R.string.exercise_level_intermediate
    ExerciseLevel.Expert -> R.string.exercise_level_expert
  }

/** Resource id of the block kind name. */
@StringRes
fun BlockKind.labelRes(): Int =
  when (this) {
    BlockKind.Warmup -> R.string.label_block_kind_warmup
    BlockKind.Strength -> R.string.label_block_kind_strength
    BlockKind.Metcon -> R.string.label_block_kind_metcon
    BlockKind.Mobility -> R.string.label_block_kind_mobility
  }

/** Resource id of the block format name. */
@StringRes
fun BlockFormat.labelRes(): Int =
  when (this) {
    BlockFormat.Sets -> R.string.label_block_format_sets
    BlockFormat.Amrap -> R.string.label_block_format_amrap
    BlockFormat.Emom -> R.string.label_block_format_emom
    BlockFormat.ForTime -> R.string.label_block_format_for_time
    BlockFormat.Intervals -> R.string.label_block_format_intervals
    BlockFormat.Tabata -> R.string.label_block_format_tabata
    BlockFormat.Flow -> R.string.label_block_format_flow
  }

/** Resource id of the sore body area name. */
@StringRes
fun BodyArea.labelRes(): Int =
  when (this) {
    BodyArea.Shoulders -> R.string.label_body_area_shoulders
    BodyArea.Elbows -> R.string.label_body_area_elbows
    BodyArea.Wrists -> R.string.label_body_area_wrists
    BodyArea.UpperBack -> R.string.label_body_area_upper_back
    BodyArea.LowerBack -> R.string.label_body_area_lower_back
    BodyArea.Hips -> R.string.label_body_area_hips
    BodyArea.Knees -> R.string.label_body_area_knees
    BodyArea.Ankles -> R.string.label_body_area_ankles
    BodyArea.Neck -> R.string.label_body_area_neck
  }
