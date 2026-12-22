package com.nullnumber1.aifit.core.model.history

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class WorkoutRecordTest {

  private val json = Json

  private fun record(): WorkoutRecord =
    WorkoutRecord(
      id = "workout-1",
      createdAt = Instant.parse("2026-12-05T09:00:00Z"),
      status = WorkoutStatus.Completed,
      checkin = Checkin(60, 4, listOf(BodyArea.Knees), null),
      plan = samplePlan("today"),
      promptVersion = 7,
      edits =
        listOf(
          Edit(
            at = Instant.parse("2026-12-05T09:10:00Z"),
            source = EditSource.Manual,
            feedbackText = null,
            before = samplePlan("before"),
            after = samplePlan("after"),
          ),
        ),
      setLogs = listOf(SetLog(0, 0, 0, 40.0, 5, null, true)),
      metconResults = listOf(MetconResult(1, 4, 2, null, false)),
      feedback = Feedback(9, "good session", mapOf(0 to BlockRating.Ok)),
      completedAt = Instant.parse("2026-12-05T10:00:00Z"),
    )

  @Test
  fun `round trip keeps the whole history record`() {
    val record = record()

    val encoded = json.encodeToString(record)

    assertEquals(record, json.decodeFromString<WorkoutRecord>(encoded))
  }

  @Test
  fun `status values and multi word fields use snake case`() {
    val encoded = Json.parseToJsonElement(json.encodeToString(record())).jsonObject

    assertEquals(
      listOf("generated", "in_progress", "completed", "cancelled"),
      WorkoutStatus.entries.map {
        Json.parseToJsonElement(json.encodeToString(it)).jsonPrimitive.content
      },
    )
    assertEquals("workout_record", WorkoutRecord.serializer().descriptor.serialName)
    assertEquals("2026-12-05T09:00:00Z", encoded.getValue("created_at").jsonPrimitive.content)
    assertEquals("7", encoded.getValue("prompt_version").jsonPrimitive.content)
    assertTrue(encoded.getValue("set_logs").jsonArray.isNotEmpty())
    assertTrue(encoded.getValue("metcon_results").jsonArray.isNotEmpty())
  }

  @Test
  fun `completion metadata is rejected for every non completed status`() {
    val completed = record()

    WorkoutStatus.entries
      .filter { it != WorkoutStatus.Completed }
      .forEach { status ->
        val withFeedback =
          assertFailsWith<IllegalArgumentException> {
            completed.copy(status = status, completedAt = null)
          }
        assertTrue("feedback" in withFeedback.message.orEmpty())
        val withCompletedAt =
          assertFailsWith<IllegalArgumentException> {
            completed.copy(status = status, feedback = null)
          }
        assertTrue("completedAt" in withCompletedAt.message.orEmpty())
      }
  }

  @Test
  fun `completed status requires both feedback and completion time`() {
    val completed = record()

    val withoutFeedback =
      assertFailsWith<IllegalArgumentException> { completed.copy(feedback = null) }
    assertTrue("feedback" in withoutFeedback.message.orEmpty())
    val withoutCompletedAt =
      assertFailsWith<IllegalArgumentException> { completed.copy(completedAt = null) }
    assertTrue("completedAt" in withoutCompletedAt.message.orEmpty())
  }

  @Test
  fun `completed status accepts both feedback and completion time`() {
    val completed = record()

    assertEquals(WorkoutStatus.Completed, completed.status)
    assertEquals(Instant.parse("2026-12-05T10:00:00Z"), completed.completedAt)
    assertEquals(9, completed.feedback?.effort)
  }

  @Test
  fun `completed status rejects every combination missing feedback or completion time`() {
    val completed = record()

    val withoutFeedback =
      assertFailsWith<IllegalArgumentException> { completed.copy(feedback = null) }
    assertEquals("Completed WorkoutRecord requires feedback", withoutFeedback.message)
    val withoutCompletedAt =
      assertFailsWith<IllegalArgumentException> { completed.copy(completedAt = null) }
    assertEquals("Completed WorkoutRecord requires completedAt", withoutCompletedAt.message)
    val withoutEither =
      assertFailsWith<IllegalArgumentException> {
        completed.copy(feedback = null, completedAt = null)
      }
    assertEquals("Completed WorkoutRecord requires completedAt", withoutEither.message)
  }

  @Test
  fun `every non completed status accepts no metadata and rejects feedback or completion time`() {
    val template = record()
    val feedback = template.feedback
    val completedAt = template.completedAt

    WorkoutStatus.entries
      .filter { it != WorkoutStatus.Completed }
      .forEach { status ->
        val clean = template.copy(status = status, feedback = null, completedAt = null)
        assertEquals(status, clean.status)
        assertNull(clean.feedback)
        assertNull(clean.completedAt)

        val withFeedback =
          assertFailsWith<IllegalArgumentException> { clean.copy(feedback = feedback) }
        assertEquals(
          "WorkoutRecord.feedback is only allowed for completed, got $status",
          withFeedback.message,
        )
        val withCompletedAt =
          assertFailsWith<IllegalArgumentException> { clean.copy(completedAt = completedAt) }
        assertEquals(
          "WorkoutRecord.completedAt is only allowed for completed, got $status",
          withCompletedAt.message,
        )
        val withBoth =
          assertFailsWith<IllegalArgumentException> {
            clean.copy(feedback = feedback, completedAt = completedAt)
          }
        assertEquals(
          "WorkoutRecord.feedback is only allowed for completed, got $status",
          withBoth.message,
        )
      }
  }

  @Test
  fun `completion metadata from a non completed record is rejected on decode`() {
    val valid = json.encodeToString(record())
    val invalid = valid.replace(""""status":"completed"""", """"status":"generated"""")
    assertNotEquals(valid, invalid)

    assertFailsWith<IllegalArgumentException> { json.decodeFromString<WorkoutRecord>(invalid) }
  }

  @Test
  fun `generated record without completion metadata round trips`() {
    val generated =
      record().copy(status = WorkoutStatus.Generated, feedback = null, completedAt = null)

    assertEquals(generated, json.decodeFromString<WorkoutRecord>(json.encodeToString(generated)))
  }

  @Test
  fun `completed blocks round trip under a snake case key`() {
    val record = record().copy(completedBlocks = setOf(0, 2))
    val encoded = Json.parseToJsonElement(json.encodeToString(record)).jsonObject

    assertEquals("[0,2]", encoded.getValue("completed_blocks").toString())
    assertEquals(record, json.decodeFromString<WorkoutRecord>(encoded.toString()))
  }

  @Test
  fun `record without completed blocks decodes to an empty set`() {
    val legacy =
      JsonObject(
        Json.parseToJsonElement(json.encodeToString(record())).jsonObject - "completed_blocks",
      )
    assertTrue("completed_blocks" !in legacy)

    assertEquals(
      emptySet(),
      json.decodeFromString<WorkoutRecord>(legacy.toString()).completedBlocks,
    )
  }

  @Test
  fun `negative completed block index is rejected`() {
    assertFailsWith<IllegalArgumentException> { record().copy(completedBlocks = setOf(-1)) }
  }

  @Test
  fun `started at uses a snake case key and survives a round trip`() {
    val started = Instant.parse("2026-12-05T09:02:00Z")
    val withStart = record().copy(startedAt = started)

    val encoded = Json.parseToJsonElement(json.encodeToString(withStart)).jsonObject
    assertEquals("2026-12-05T09:02:00Z", encoded.getValue("started_at").jsonPrimitive.content)
    assertEquals(withStart, json.decodeFromString<WorkoutRecord>(encoded.toString()))
  }

  @Test
  fun `older records without started at decode to null`() {
    val legacy =
      JsonObject(Json.parseToJsonElement(json.encodeToString(record())).jsonObject - "started_at")

    assertNull(json.decodeFromString<WorkoutRecord>(legacy.toString()).startedAt)
  }

  @Test
  fun `place id uses a snake case key and survives a round trip`() {
    val withPlace = record().copy(placeId = "park")
    val encoded = Json.parseToJsonElement(json.encodeToString(withPlace)).jsonObject

    assertEquals("park", encoded.getValue("place_id").jsonPrimitive.content)
    assertEquals(withPlace, json.decodeFromString<WorkoutRecord>(encoded.toString()))
    assertNull(json.decodeFromString<WorkoutRecord>(json.encodeToString(record())).placeId)
  }

  @Test
  fun `older records without a place id decode to null`() {
    val legacy =
      JsonObject(Json.parseToJsonElement(json.encodeToString(record())).jsonObject - "place_id")

    assertNull(json.decodeFromString<WorkoutRecord>(legacy.toString()).placeId)
  }

  @Test
  fun `measured duration rounds to minutes with a floor of one`() {
    val started = record().copy(startedAt = Instant.parse("2026-12-05T09:00:00Z"))

    assertEquals(
      6,
      started.copy(completedAt = Instant.parse("2026-12-05T09:06:00Z")).actualDurationMinutes(),
    )
    assertEquals(
      1,
      started.copy(completedAt = Instant.parse("2026-12-05T09:00:20Z")).actualDurationMinutes(),
    )
    assertEquals(
      5,
      started.copy(completedAt = Instant.parse("2026-12-05T09:05:25Z")).actualDurationMinutes(),
    )
  }

  @Test
  fun `records without a start or completion have no measured duration`() {
    assertNull(record().actualDurationMinutes())
    assertNull(
      record()
        .copy(
          status = WorkoutStatus.Generated,
          feedback = null,
          completedAt = null,
          startedAt = Instant.parse("2026-12-05T09:00:00Z"),
        )
        .actualDurationMinutes(),
    )
  }
}
