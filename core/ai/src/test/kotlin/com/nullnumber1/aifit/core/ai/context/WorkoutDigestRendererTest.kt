package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class WorkoutDigestRendererTest {
  @Test
  fun `completed workout is one compact json line with facts and sorted blocks`() {
    val record =
      record("w1", "2026-12-05T23:30:00Z")
        .copy(
          checkin = Checkin(40, 3, listOf(BodyArea.Knees), null),
          completedBlocks = setOf(3, 1, 2),
        )

    val line = WorkoutDigestRenderer.render(record, testZone)

    assertFalse(line.contains('\n'))
    val json = Json.parseToJsonElement(line).jsonObject
    assertEquals("2026-12-05", json.text("date"))
    assertEquals("completed", json.text("status"))
    assertEquals("synthetic session", json.obj("plan").text("title"))
    assertEquals(40, json.getValue("time_min").jsonPrimitive.int)
    assertFalse("comment" in json)
    assertEquals(1, json.array("set_logs").size)
    assertEquals(0, json.array("metcon_results").size)
    assertEquals(listOf(1, 2, 3), json.array("completed_blocks").ints())
    assertEquals("felt good", json.obj("feedback").text("how_it_went"))
  }

  @Test
  fun `debrief follow-up answers reach the coach context`() {
    val base = record("w11", "2026-12-05T23:30:00Z")
    val record =
      base.copy(
        feedback =
          base.feedback!!.copy(
            followUp =
              listOf(
                FollowUpTurn("How much weight?", "20 kg"),
                FollowUpTurn("Any pain?", "No"),
              ),
          ),
      )

    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject
    val feedback = json.obj("feedback")

    assertEquals("felt good", feedback.text("how_it_went"))
    assertEquals(
      listOf("20 kg", "No"),
      feedback.getValue("follow_up").jsonArray.map { it.jsonObject.text("answer") },
    )
  }

  @Test
  fun `a past workout carries its measured duration, not the plan estimate`() {
    val record =
      record("w4", "2026-12-05T23:30:00Z")
        .copy(
          startedAt = Instant.parse("2026-12-05T23:24:00Z"),
          completedAt = Instant.parse("2026-12-05T23:30:00Z"),
        )

    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject

    assertEquals(6, json.getValue("duration_min").jsonPrimitive.int)
    assertEquals(40, json.obj("plan").getValue("estimatedMinutes").jsonPrimitive.int)
  }

  @Test
  fun `a legacy workout omits the measured duration`() {
    val json =
      Json.parseToJsonElement(
          WorkoutDigestRenderer.render(record("w5", "2026-12-05T23:30:00Z"), testZone),
        )
        .jsonObject

    assertFalse(json.containsKey("duration_min"))
  }

  @Test
  fun `digest carries flattened session facts without model field names or raw ids`() {
    val record =
      record("w6", "2026-12-05T23:30:00Z")
        .copy(
          placeId = "home",
          checkin =
            Checkin(
              40,
              3,
              listOf(BodyArea.Knees),
              "synthetic note",
              placeId = "home",
              carried =
                setOf(
                  EquipmentRef.BuiltIn(Equipment.PullUpBar),
                  EquipmentRef.Custom("portable_ring"),
                  EquipmentRef.Custom("gone"),
                ),
            ),
        )

    val line =
      WorkoutDigestRenderer.render(
        record,
        testZone,
        mapOf("home" to "Home"),
        mapOf("portable_ring" to "Portable rings"),
      )
    val json = Json.parseToJsonElement(line).jsonObject

    assertEquals("Home", json.text("place"))
    listOf("checkin", "place_id", "minutes", "sore_areas", "note", "carried").forEach { key ->
      assertFalse(key in json, "$key key reached the digest: $line")
    }
    listOf("home", "portable_ring", "gone").forEach { id ->
      assertFalse("\"$id\"" in line, "$id reached the digest: $line")
    }
    assertEquals(40, json.getValue("time_min").jsonPrimitive.int)
    assertEquals(3, json.getValue("energy").jsonPrimitive.int)
    assertEquals(listOf("knees"), json.array("sore").map { it.jsonPrimitive.content })
    assertEquals("synthetic note", json.text("comment"))
    assertEquals(
      listOf("Portable rings", "Pull Up Bar"),
      json.array("brought").map { it.jsonPrimitive.content },
    )
  }

  @Test
  fun `unfinished workout uses created date and omits absent fields`() {
    val record = record("w2", "2026-12-04T08:15:00Z", status = WorkoutStatus.Generated)

    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject

    assertEquals("2026-12-04", json.text("date"))
    assertEquals("generated", json.text("status"))
    assertFalse(json.containsKey("checkin"))
    assertFalse(json.containsKey("feedback"))
  }

  @Test
  fun `a run session carries its distance and time caption in layer one`() {
    val record =
      record("w6", "2026-12-05T23:30:00Z")
        .copy(
          plan = runPlan(),
          setLogs = listOf(SetLog(0, 0, 0, null, null, 1_660, true, 5_200.0)),
        )

    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject

    assertEquals("Run 5.2 km, 27:40", json.text("run_session"))
  }

  @Test
  fun `a run with time only gets a caption without distance`() {
    val record =
      record("w7", "2026-12-05T23:30:00Z")
        .copy(
          plan = runPlan(),
          setLogs = listOf(SetLog(0, 0, 0, null, null, 1_660, true, null)),
        )

    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject

    assertEquals("Run 27:40", json.text("run_session"))
  }

  @Test
  fun `an over one hour run gets hours in the layer one caption`() {
    val record =
      record("w8", "2026-12-05T23:30:00Z")
        .copy(
          plan = runPlan(),
          setLogs = listOf(SetLog(0, 0, 0, null, null, 5_260, true, 5_200.0)),
        )

    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject

    assertEquals("Run 5.2 km, 1:27:40", json.text("run_session"))
  }

  @Test
  fun `a generated run session after start reaches the next prompt as a run session`() {
    val generated =
      record("w10", "2026-12-05T23:30:00Z", status = WorkoutStatus.Generated)
        .copy(
          plan = runPlan().copy(title = "Easy Run", rationale = "Cardio week."),
          promptVersion = 6,
        )
    assertFalse(generated.isRunSession())

    val started =
      generated.copy(
        status = WorkoutStatus.InProgress,
        setLogs = listOf(SetLog(0, 0, 0, null, null, 1_660, true, 5_200.0)),
        completedBlocks = setOf(0),
      )

    assertTrue(started.isRunSession())
    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(started, testZone)).jsonObject
    assertEquals("Run 5.2 km, 27:40", json.text("run_session"))
  }

  @Test
  fun `the layer one caption is unchanged under a Russian locale`() {
    val original = Locale.getDefault()
    val record =
      record("w9", "2026-12-05T23:30:00Z")
        .copy(
          plan = runPlan(),
          setLogs = listOf(SetLog(0, 0, 0, null, null, 1_660, true, 5_200.0)),
        )
    try {
      Locale.setDefault(Locale.forLanguageTag("ru-RU"))

      val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject
      assertEquals("Run 5.2 km, 27:40", json.text("run_session"))
    } finally {
      Locale.setDefault(original)
    }
  }

  @Test
  fun `edits carry source feedback and plan diff instead of plan snapshots`() {
    val before = plan("old title")
    val after = plan("new title")
    val at = Instant.parse("2026-12-05T21:00:00Z")
    val record =
      record(
        "w3",
        "2026-12-05T23:30:00Z",
        edits =
          listOf(
            Edit(at, EditSource.AiFeedback, "make it harder", before, after),
            Edit(at, EditSource.Manual, null, before, after),
          ),
      )

    val json = Json.parseToJsonElement(WorkoutDigestRenderer.render(record, testZone)).jsonObject

    val edits = json.array("edits")
    assertEquals(2, edits.size)
    val ai = edits[0].jsonObject
    assertEquals("ai_feedback", ai.text("source"))
    assertEquals("make it harder", ai.text("feedback_text"))
    assertEquals(
      listOf(
        """
        title: "old title" -> "new title"
        """
          .trimIndent(),
      ),
      ai.array("changes").map { it.jsonPrimitive.content },
    )
    assertFalse(ai.containsKey("at"))
    assertFalse(ai.containsKey("before"))
    assertFalse(ai.containsKey("after"))
    val manual = edits[1].jsonObject
    assertEquals("manual", manual.text("source"))
    assertFalse(manual.containsKey("feedback_text"))
  }
}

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

private fun JsonObject.text(key: String): String = get(key)!!.jsonPrimitive.content

private fun JsonObject.obj(key: String): JsonObject = get(key)!!.jsonObject

private fun JsonObject.array(key: String): JsonArray = get(key)!!.jsonArray

private fun JsonArray.ints(): List<Int> = map { it.jsonPrimitive.int }
