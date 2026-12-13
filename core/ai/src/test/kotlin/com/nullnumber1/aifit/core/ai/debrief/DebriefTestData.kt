package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.MetconResult

/** Synthetic plan with the indices the debrief prompt refers to: block, item, set. */
internal val debriefPlan =
  WorkoutPlan(
    title = "Strength and conditioning",
    rationale = "A balanced session.",
    estimatedMinutes = 50,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Strength,
          format = BlockFormat.Sets,
          timer = TimerSpec(null, null, null, null, null, null),
          items =
            listOf(
              setItem("Barbell_Bench_Press_-_Medium_Grip", 3, reps = 8, kg = 60.0),
              setItem("Pullups", 3, reps = 10),
            ),
          note = null,
        ),
        Block(
          kind = BlockKind.Metcon,
          format = BlockFormat.Amrap,
          timer = TimerSpec(durationSec = 300, null, null, null, null, null),
          items = listOf(setItem("kettlebell_swing_russian", 1, reps = 15)),
          note = null,
        ),
        Block(
          kind = BlockKind.Metcon,
          format = BlockFormat.ForTime,
          timer = TimerSpec(null, timeCapSec = 900, null, null, null, null),
          items = listOf(setItem("outdoor_run", 1, distanceM = 3000)),
          note = null,
        ),
      ),
  )

/** Names from the bundled Russian catalog layer, used in the prompt fixtures. */
internal val russianNames =
  mapOf(
    "Barbell_Bench_Press_-_Medium_Grip" to "Жим штанги лёжа средним хватом",
    "Pullups" to "Подтягивания на перекладине",
    "kettlebell_swing_russian" to "Русские махи гирей двумя руками",
    "outdoor_run" to "Бег на открытом воздухе",
  )

internal val debriefDrafts = listOf(MetconResult(1, 5, 3, null, false))

internal fun debriefInput(
  exchange: DebriefExchange,
  language: TextLanguage = TextLanguage.RU,
  runs: List<MetconResult> = debriefDrafts,
): DebriefInput =
  DebriefInput(
    plan = debriefPlan,
    exchange = exchange,
    metconDrafts = runs,
    runElapsedSec = 870,
    language = language,
    exerciseNames = if (language == TextLanguage.RU) russianNames else emptyMap(),
  )

internal fun completeResult(benchReps: Int = 8): DebriefResult =
  DebriefResult(
    sets =
      listOf(
        SetFact(0, 0, 0, true, reps = benchReps, kg = 60.0),
        SetFact(0, 0, 1, true, reps = benchReps, kg = 60.0),
        SetFact(0, 0, 2, true, reps = benchReps, kg = 60.0),
        SetFact(0, 1, 0, true, reps = 10),
        SetFact(0, 1, 1, true, reps = 10),
        SetFact(0, 1, 2, true, reps = 10),
      ),
    blocks = listOf(BlockFact(1, rounds = 5, extraReps = 3)),
    runs = listOf(RunFact(2, 0, distanceM = 3000.0, timeSec = 870)),
  )

private fun setItem(
  id: String,
  sets: Int,
  reps: Int? = null,
  kg: Double? = null,
  timeSec: Int? = null,
  distanceM: Int? = null,
): Item =
  Item(
    exerciseId = id,
    newExercise = null,
    sets = sets,
    reps = reps,
    timeSec = timeSec,
    distanceM = distanceM,
    calories = null,
    load = kg?.let { Load(kg = it, rpe = null, percent1rm = null) },
    restSec = null,
    note = null,
  )
