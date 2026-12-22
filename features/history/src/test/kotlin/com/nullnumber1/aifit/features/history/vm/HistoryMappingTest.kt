package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.DoseField
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.technique.BlockSheetExercise
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.detail.EditChangeUi
import com.nullnumber1.aifit.features.history.detail.HistoryDetailUiState
import com.nullnumber1.aifit.features.history.detail.SetFact
import com.nullnumber1.aifit.features.history.detail.nameOnlyTechnique
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import org.junit.Test

class HistoryMappingTest {

  @Test
  fun `generated workouts are hidden and rows follow the displayed date`() {
    val rows =
      historyRows(
        listOf(
          generatedWorkout("generated", Instant.parse("2026-10-01T03:00:00Z")),
          completedWorkout,
          generatedWorkout("future", Instant.parse("2026-10-03T03:00:00Z")),
        ),
        historyZone,
      )

    assertEquals(listOf("w1"), rows.map { it.id })
    assertEquals(LocalDate.of(2026, 11, 30), rows.single().date)
  }

  @Test
  fun `a run session row keeps its place and carries the logged distance and time`() {
    val record =
      completedWorkout.copy(
        plan = runPlan(),
        setLogs = listOf(SetLog(0, 0, 0, null, null, 1_660, true, 5_200.0)),
        placeId = "outdoors",
      )

    val row = historyRows(listOf(record), historyZone, mapOf("outdoors" to "Outdoors")).single()

    assertEquals("Run", row.title)
    assertEquals(5_200.0, row.runLog?.distanceM)
    assertEquals(1_660, row.runLog?.timeSec)
    assertEquals(PlaceLabel.Named("Outdoors"), row.place)

    val detail = detail(record)
    assertTrue(detail.title == "Run")
    assertTrue(detail.isRunSession)
  }

  @Test
  fun `a pending debrief reaches the row and the card with its text`() {
    val record = completedWorkout.copy(debriefPending = true)

    val row = historyRows(listOf(record), historyZone).single()
    assertTrue(row.debriefPending)
    assertEquals(record.feedback?.howItWent, row.debriefText)

    val content = detail(record)
    assertTrue(content.debriefPending)
    assertEquals(record.feedback?.howItWent, content.howItWent)
    assertTrue(!historyRows(listOf(completedWorkout), historyZone).single().debriefPending)
    assertNull(historyRows(listOf(completedWorkout), historyZone).single().debriefText)
  }

  @Test
  fun `displayed date uses completion time in the configured zone`() {
    val record =
      completedWorkout.copy(
        createdAt = Instant.parse("2026-10-01T12:00:00Z"),
        completedAt = Instant.parse("2026-10-02T02:00:00Z"),
      )

    assertEquals(
      LocalDate.of(2026, 10, 1),
      historyRows(listOf(record), ZoneId.of("America/Los_Angeles")).single().date,
    )
  }

  @Test
  fun `only completed rows carry the measured duration and logged effort`() {
    val inProgress =
      generatedWorkout("in-progress", Instant.parse("2026-10-01T03:00:00Z"))
        .copy(status = WorkoutStatus.InProgress)

    val rows = historyRows(listOf(completedWorkout, inProgress), historyZone)

    assertEquals(54, rows.first { it.id == "w1" }.durationMinutes)
    assertEquals(7, rows.first { it.id == "w1" }.effort)
    assertNull(rows.first { it.id == "in-progress" }.durationMinutes)
    assertNull(rows.first { it.id == "in-progress" }.effort)
  }

  @Test
  fun `stored place id reaches both the row and the card, not the check-in place`() {
    val record =
      completedWorkout.copy(
        placeId = "outdoors",
        checkin = Checkin(60, 3, emptyList(), null, "gym"),
      )
    val placeNames = mapOf("gym" to "Gym", "outdoors" to "Outdoors")

    assertEquals(
      PlaceLabel.Named("Outdoors"),
      historyRows(listOf(record), historyZone, placeNames).single().place,
    )
    assertEquals(
      PlaceLabel.Named("Outdoors"),
      detailState(record, emptyMap(), historyZone, placeNames).place,
    )
  }

  @Test
  fun `missing blank and unknown place ids are no place`() {
    val placeNames = mapOf("gym" to "Gym")

    for (id in listOf(null, "", "  ", "ghost")) {
      val record = completedWorkout.copy(placeId = id)
      assertEquals(null, historyRows(listOf(record), historyZone, placeNames).single().place)
      assertEquals(null, detailState(record, emptyMap(), historyZone, placeNames).place)
    }
  }

  @Test
  fun `default place keeps its special label until the stored name changes`() {
    val record = completedWorkout.copy(placeId = "gym", checkin = null)

    assertEquals(
      PlaceLabel.DefaultPlace,
      historyRows(listOf(record), historyZone, mapOf("gym" to "Gym")).single().place,
    )
    assertEquals(
      PlaceLabel.DefaultPlace,
      detailState(record, emptyMap(), historyZone, mapOf("gym" to "Gym")).place,
    )
    assertEquals(
      PlaceLabel.Named("Home gym"),
      historyRows(listOf(record), historyZone, mapOf("gym" to "Home gym")).single().place,
    )
    assertEquals(
      PlaceLabel.Named("Home gym"),
      detailState(record, emptyMap(), historyZone, mapOf("gym" to "Home gym")).place,
    )
  }

  @Test
  fun `exercise names come from the catalog, then id, then newExercise name`() {
    assertEquals(
      listOf("Back squat"),
      detailState(completedWorkout, mapOf("squat" to "Back squat"), historyZone)
        .blocks[0]
        .items
        .map { it.name },
    )
    val unnamed = detailState(completedWorkout, emptyMap(), historyZone)
    assertEquals("squat", unnamed.blocks[0].items.single().name)
    assertEquals("Burpee", unnamed.blocks[1].items.single().name)
  }

  @Test
  fun `workout id reaches the card state for the shared title key`() {
    assertEquals(completedWorkout.id, detail(completedWorkout).id)
  }

  @Test
  fun `two completed sets reach the screen as SetFact in setIndex order`() {
    val content = detail(completedWorkout)

    assertEquals(
      listOf(SetFact(60.0, 5, null), SetFact(62.5, 5, null)),
      content.blocks[0].items[0].sets,
    )
  }

  @Test
  fun `a set keeps its raw seconds for core ui to caption`() {
    val record = completedWorkout.copy(setLogs = listOf(SetLog(0, 0, 0, 60.0, 5, 240, true)))

    assertEquals(listOf(SetFact(60.0, 5, 240)), detail(record).blocks[0].items[0].sets)
  }

  @Test
  fun `a done run set reaches the card with its distance and time`() {
    val record =
      completedWorkout.copy(
        plan = runPlan(),
        setLogs = listOf(SetLog(0, 0, 0, null, null, 330, true, 1_000.0)),
      )

    assertEquals(
      listOf(SetFact(null, null, 330, 1_000.0)),
      detail(record).blocks[0].items[0].sets,
    )
  }

  @Test
  fun `a strength set has no run distance in the card`() {
    assertNull(detail(completedWorkout).blocks[0].items[0].sets.first().distanceM)
  }

  @Test
  fun `skipped sets are absent from the fact and do not lift tonnage`() {
    val record =
      completedWorkout.copy(
        setLogs =
          listOf(
            SetLog(0, 0, 0, 60.0, 8, null, true),
            SetLog(0, 0, 1, 100.0, 8, null, false),
          ),
      )

    val content = detail(record)
    assertEquals(listOf(SetFact(60.0, 8, null)), content.blocks[0].items[0].sets)
    assertEquals(480.0, content.tonnageKg)
  }

  @Test
  fun `tonnage sums kg times reps of completed sets`() {
    val record =
      completedWorkout.copy(
        setLogs =
          listOf(
            SetLog(0, 0, 0, 60.0, 8, null, true),
            SetLog(0, 0, 1, 62.5, 6, null, true),
          ),
      )

    assertEquals(855.0, detailState(record, emptyMap(), historyZone).tonnageKg)
  }

  @Test
  fun `a set without kg or reps does not lift tonnage`() {
    val record =
      completedWorkout.copy(
        setLogs =
          listOf(
            SetLog(0, 0, 0, 60.0, null, null, true),
            SetLog(0, 0, 1, null, 5, null, true),
            SetLog(0, 0, 2, 62.5, 6, null, true),
          ),
      )

    assertEquals(375.0, detailState(record, emptyMap(), historyZone).tonnageKg)
  }

  @Test
  fun `tonnage is null without a completed kg and reps pair`() {
    val record =
      completedWorkout.copy(
        setLogs =
          listOf(
            SetLog(0, 0, 0, 60.0, null, null, true),
            SetLog(0, 0, 1, 100.0, 8, null, false),
          ),
      )

    assertNull(detailState(record, emptyMap(), historyZone).tonnageKg)
  }

  @Test
  fun `metcon result reaches the screen as the stored model, not a glued string`() {
    val content = detail(completedWorkout)

    assertEquals(MetconResult(1, 5, 12, null, false), content.blocks[1].metconResult)
    assertNull(content.blocks[0].metconResult)
  }

  @Test
  fun `the last metcon result recorded for a block replaces earlier ones`() {
    val record =
      completedWorkout.copy(
        metconResults =
          listOf(
            MetconResult(0, 4, null, null, false),
            MetconResult(0, 5, 12, null, false),
          ) + completedWorkout.metconResults,
      )

    val content = detail(record)

    assertEquals(MetconResult(0, 5, 12, null, false), content.blocks[0].metconResult)
    // The same rule applies to the metcon block, which already holds a single result.
    assertEquals(MetconResult(1, 5, 12, null, false), content.blocks[1].metconResult)
  }

  @Test
  fun `edits use structural changes with catalog names and the configured zone`() {
    val edit =
      detailState(completedWorkout, mapOf("squat" to "Back squat"), historyZone).edits.single()

    assertEquals(
      listOf(
        EditChangeUi.DoseChanged("Back squat", DoseField.Sets, 3, 4),
        EditChangeUi.DoseChanged("Back squat", DoseField.Reps, 5, 6),
      ),
      edit.changes,
    )
    assertEquals(
      Instant.fromEpochMilliseconds(1_796_000_120_000L)
        .toJavaInstant()
        .atZone(historyZone)
        .toLocalDateTime(),
      edit.at,
    )
  }

  @Test
  fun `a merged id opens the kept exercise in block rows and edit names`() {
    val treadmill = TechniqueContent("Treadmill run", listOf("t.jpg"), listOf("Start slowly"))
    val stored = plainItem("Running_Treadmill")
    val record =
      completedWorkout.copy(
        plan = singleBlockPlan(stored),
        edits = listOf(edit(singleBlockPlan(plainItem("squat")), singleBlockPlan(stored))),
      )

    val content =
      detailState(
        record,
        mapOf("treadmill_run" to "Treadmill run"),
        historyZone,
        techniques = mapOf("treadmill_run" to treadmill),
      )

    assertEquals(treadmill, content.blocks.single().items.single().technique)
    val swap = content.edits.single().changes.single() as EditChangeUi.ExerciseSwapped
    assertEquals(treadmill, swap.toTechnique)
    assertEquals(nameOnlyTechnique("squat"), swap.fromTechnique)
  }

  @Test
  fun `edit names carry the technique and the note of their own side`() {
    val squat = TechniqueContent("Back squat", emptyList(), listOf("Brace"))
    val proposed =
      Item(
        null,
        NewExercise("Sled push", MovementPattern.Locomotion, emptyList(), "Synthetic sled"),
        3,
        8,
        null,
        null,
        null,
        null,
        null,
        null,
      )
    val before = singleBlockPlan(plainItem("squat", note = "Old cue"), plainItem("ghost"))
    val after =
      singleBlockPlan(plainItem("squat", note = "New cue").copy(load = Load(60.0, null, null)))
        .let { it.copy(blocks = it.blocks + it.blocks.single().copy(items = listOf(proposed))) }
    val swapBefore = singleBlockPlan(plainItem("squat", note = "Old cue"))
    val swapAfter = singleBlockPlan(proposed)
    val record =
      completedWorkout.copy(edits = listOf(edit(before, after), edit(swapBefore, swapAfter)))

    val edits =
      detailState(
          record,
          mapOf("squat" to "Back squat"),
          historyZone,
          techniques = mapOf("squat" to squat),
        )
        .edits

    assertEquals(
      listOf(
        EditChangeUi.LoadChanged("Back squat", null, Load(60.0, null, null), squat, "New cue"),
        EditChangeUi.ItemChanged("Back squat", squat, "New cue"),
        EditChangeUi.ItemRemoved("ghost", nameOnlyTechnique("ghost"), null),
        EditChangeUi.BlockAdded(
          BlockSheetTarget(
            BlockKind.Strength,
            BlockFormat.Sets,
            listOf(BlockSheetExercise(nameOnlyTechnique("Sled push"), proposed)),
          ),
        ),
      ),
      edits[0].changes,
    )
    assertEquals(
      EditChangeUi.ExerciseSwapped(
        from = "Back squat",
        to = "Sled push",
        fromTechnique = squat,
        toTechnique = nameOnlyTechnique("Sled push"),
        fromNote = "Old cue",
        toNote = "Synthetic sled",
      ),
      edits[1].changes.first(),
    )
  }

  @Test
  fun `a removed block keeps the exercises it had in its own edit`() {
    val squat = TechniqueContent("Back squat", emptyList(), listOf("Brace"))
    val kept = singleBlockPlan(plainItem("press"))
    val before = kept.copy(blocks = kept.blocks + singleBlockPlan(plainItem("squat")).blocks)
    val record = completedWorkout.copy(plan = kept, edits = listOf(edit(before, kept)))

    val change =
      detailState(
          record,
          mapOf("squat" to "Back squat"),
          historyZone,
          techniques = mapOf("squat" to squat),
        )
        .edits
        .single()
        .changes
        .single() as EditChangeUi.BlockRemoved

    assertEquals(listOf(BlockSheetExercise(squat, plainItem("squat"))), change.block.exercises)
  }

  private fun plainItem(id: String, note: String? = null) =
    Item(id, null, 3, 8, null, null, null, null, null, note)

  private fun singleBlockPlan(vararg items: Item) =
    WorkoutPlan(
      "Synthetic",
      "",
      30,
      listOf(
        Block(
          BlockKind.Strength,
          BlockFormat.Sets,
          TimerSpec(null, null, null, null, null, null),
          items.toList(),
          null,
        ),
      ),
    )

  private fun edit(before: WorkoutPlan, after: WorkoutPlan) =
    Edit(Instant.parse("2026-11-30T10:00:00Z"), EditSource.Manual, null, before, after)

  @Test
  fun `detail card keeps the duration, tonnage, feedback and loading states`() {
    val content = detail(completedWorkout)

    assertEquals(54, content.durationMin)
    assertEquals(612.5, content.tonnageKg)
    assertEquals(7, content.effort)
    assertEquals("Felt strong", content.howItWent)
    assertEquals(BlockRating.Hard, content.blocks[0].rating)
    assertEquals(listOf(true, true), content.blocks.map { it.completed })
    assertEquals(
      HistoryDetailUiState.Loading,
      HistoryDetailVmState.Loading.toUiState(errorText = "Synthetic error text"),
    )
    assertEquals(
      HistoryDetailUiState.NotFound,
      HistoryDetailVmState.NotFound.toUiState(errorText = "Synthetic error text"),
    )
  }

  @Test
  fun `detail card keeps the debrief follow-up turns in order`() {
    val turns = listOf(FollowUpTurn("How much weight?", "20 kg"), FollowUpTurn("Any pain?", "No"))
    val record =
      completedWorkout.copy(feedback = completedWorkout.feedback!!.copy(followUp = turns))

    assertEquals(turns, detail(record).followUp)
  }

  @Test
  fun `list and detail use the measured duration instead of the plan estimate`() {
    val record =
      completedWorkout.copy(
        startedAt = Instant.parse("2026-11-30T10:00:00Z"),
        completedAt = Instant.parse("2026-11-30T10:06:00Z"),
      )

    assertEquals(6, historyRows(listOf(record), historyZone).single().durationMinutes)
    assertEquals(6, detail(record).durationMin)
  }

  @Test
  fun `a record without a start has no duration in either view`() {
    val record = completedWorkout.copy(startedAt = null)

    assertNull(historyRows(listOf(record), historyZone).single().durationMinutes)
    assertNull(detail(record).durationMin)
  }

  @Test
  fun `error state uses the text supplied by the route`() {
    val errorText = "Synthetic error text"

    assertEquals(
      HistoryDetailUiState.Error(errorText),
      HistoryDetailVmState.Error.toUiState(errorText = errorText),
    )
  }

  private fun detail(record: WorkoutRecord) =
    detailState(record, emptyMap(), historyZone).toUiState(errorText = "Synthetic error text")
      as HistoryDetailUiState.Content

  private fun runPlan() =
    WorkoutPlan(
      "Run",
      "",
      60,
      listOf(
        Block(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          TimerSpec(null, null, null, null, null, null),
          listOf(Item("outdoor_run", null, 1, null, null, null, null, null, null, null)),
          null,
        ),
      ),
    )
}
