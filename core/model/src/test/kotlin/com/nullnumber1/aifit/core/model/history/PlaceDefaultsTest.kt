package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class PlaceDefaultsTest {

  private val zone = ZoneId.of("UTC")
  private val monday = Instant.parse("2026-12-14T10:00:00Z")
  private val places =
    listOf(
      Place("home", "Home", PlaceType.Home),
      Place("gym", "Gym", PlaceType.Gym),
      Place("park", "Park", PlaceType.OutdoorPark),
    )

  @Test
  fun `most recent completed workout on the same weekday wins`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("older-same-day", "2026-12-07T10:00:00Z", "gym", completed = true),
            record("newer-other-day", "2026-12-13T10:00:00Z", "park", completed = true),
            record("same-day", "2026-12-14T09:00:00Z", "home", completed = true),
          ),
      )
    assertEquals("home", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `same weekday completed workout wins over a more recent workout on another weekday`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("monday", "2026-12-07T09:00:00Z", "gym", completed = true),
            record("sunday", "2026-12-13T09:00:00Z", "park"),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  // WorkoutRecord forbids completedAt on a non-completed record, so removing the
  // `status == Completed` guard cannot change the result on valid data: that mutant is
  // equivalent. These records still kill the negated and the always-false variants, both of
  // which fall back to the cancelled workout's place instead of the completed one.
  @Test
  fun `generated and cancelled workouts on the same weekday are ignored`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("cancelled", "2026-12-14T12:00:00Z", "park", status = WorkoutStatus.Cancelled),
            record("generated", "2026-12-14T11:00:00Z", "home", status = WorkoutStatus.Generated),
            record("completed-newest", "2026-12-14T10:00:00Z", "gym", completed = true),
            record("completed-older", "2026-12-07T10:00:00Z", "home", completed = true),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `the weekday is read in the given zone`() {
    val tuesday = Instant.parse("2026-12-15T10:00:00Z")
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("late-monday", "2026-12-14T23:30:00Z", "gym", completed = true),
            record("tuesday", "2026-12-15T09:00:00Z", "park"),
          ),
      )
    // 23:30 UTC on Monday is already Tuesday in UTC+3.
    assertEquals("gym", defaultPlaceId(options, tuesday, ZoneId.of("UTC+3")))
    assertEquals("park", defaultPlaceId(options, tuesday, zone))
  }

  @Test
  fun `a deleted place on the same weekday is skipped for the next candidate`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("deleted", "2026-12-14T09:00:00Z", "removed-place", completed = true),
            record("kept", "2026-12-07T09:00:00Z", "gym", completed = true),
            record("fallback", "2026-12-13T09:00:00Z", "park"),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `the most recent same weekday workout wins over the first in the list`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("first-older", "2026-12-07T09:00:00Z", "gym", completed = true),
            record("second-newer", "2026-12-14T09:00:00Z", "park", completed = true),
          ),
      )
    assertEquals("park", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `the newer first same weekday workout wins over an older second one`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record(
              "first-newer",
              "2026-12-01T09:00:00Z",
              "gym",
              completed = true,
              completedAt = "2026-12-14T09:00:00Z",
            ),
            record(
              "second-older",
              "2026-12-13T09:00:00Z",
              "park",
              completed = true,
              completedAt = "2026-12-14T08:00:00Z",
            ),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  // Exact boundary of the maxByOrNull comparison: on equal times it keeps the first element.
  @Test
  fun `an equal completion time keeps the first same weekday workout`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("first", "2026-12-14T09:00:00Z", "gym", completed = true),
            record("second", "2026-12-14T09:00:00Z", "park", completed = true),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `the completion time orders the same weekday history`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record(
              "created-earlier-completed-later",
              "2026-12-01T09:00:00Z",
              "gym",
              completed = true,
              completedAt = "2026-12-14T09:00:00Z",
            ),
            record(
              "created-later-completed-earlier",
              "2026-12-13T09:00:00Z",
              "park",
              completed = true,
              completedAt = "2026-12-14T08:00:00Z",
            ),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `falls back to the most recent workout place`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("old", "2026-12-01T10:00:00Z", "gym"),
            record("recent", "2026-12-13T10:00:00Z", "park"),
            record("no-place", "2026-12-14T10:00:00Z", null),
          ),
      )
    assertEquals("park", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `falls back to the first configured place`() {
    val options =
      CheckinOptions(
        places = places,
        workouts = listOf(record("no-place", "2026-12-13T10:00:00Z", null)),
      )
    assertEquals("home", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `ids of deleted places are ignored`() {
    val options =
      CheckinOptions(
        places = places,
        workouts = listOf(record("deleted", "2026-12-13T10:00:00Z", "removed-place")),
      )
    assertEquals("home", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `a deleted place is skipped and the next fallback candidate is used`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("deleted", "2026-12-14T09:00:00Z", "removed-place"),
            record("kept", "2026-12-13T09:00:00Z", "park"),
          ),
      )
    assertEquals("park", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `the newer first fallback workout wins over an older second one`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("first-newer", "2026-12-14T09:00:00Z", "gym"),
            record("second-older", "2026-12-07T09:00:00Z", "park"),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  // Exact boundary of the fallback maxByOrNull comparison: on equal times it keeps the first.
  @Test
  fun `an equal creation time keeps the first fallback workout`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record("first", "2026-12-13T09:00:00Z", "gym"),
            record("second", "2026-12-13T09:00:00Z", "park"),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `an old record with a place only inside the checkin counts`() {
    val options =
      CheckinOptions(
        places = places,
        workouts = listOf(record("old", "2026-12-13T10:00:00Z", "park", omitColumn = true)),
      )
    assertEquals("park", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `the place column wins over the checkin place`() {
    val options =
      CheckinOptions(
        places = places,
        workouts = listOf(record("mixed", "2026-12-13T10:00:00Z", "park", columnPlaceId = "gym")),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `the place column wins in the same weekday history`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record(
              "mixed",
              "2026-12-14T09:00:00Z",
              "park",
              completed = true,
              columnPlaceId = "gym",
            ),
          ),
      )
    assertEquals("gym", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `no places and no history have no default`() {
    assertNull(defaultPlaceId(CheckinOptions(), monday, zone))
  }

  @Test
  fun `last carried items come from the latest workout at that place`() {
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val workouts =
      listOf(
        record("older", "2026-12-01T10:00:00Z", "park", setOf(kettlebell)),
        record("newer", "2026-12-13T10:00:00Z", "park", setOf(bands)),
        record("other", "2026-12-14T10:00:00Z", "home", setOf(kettlebell)),
      )
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
    assertEquals(emptySet(), lastCarriedAt(workouts, "gym"))
    assertEquals(emptySet(), lastCarriedAt(workouts, null))
  }

  @Test
  fun `a cancelled checkin does not replace the carried items`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    val workouts =
      listOf(
        record("kept", "2026-12-10T10:00:00Z", "park", setOf(bands)),
        record(
          "cancelled",
          "2026-12-13T10:00:00Z",
          "park",
          setOf(kettlebell),
          status = WorkoutStatus.Cancelled,
        ),
      )
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
  }

  @Test
  fun `the newer first carried set wins over an older second one`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    val workouts =
      listOf(
        record("first-newer", "2026-12-14T10:00:00Z", "park", setOf(bands)),
        record("second-older", "2026-12-01T10:00:00Z", "park", setOf(kettlebell)),
      )
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
  }

  // Exact boundary of the maxByOrNull comparison: on equal times it keeps the first element.
  @Test
  fun `an equal creation time keeps the first carried set`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    val workouts =
      listOf(
        record("first", "2026-12-13T10:00:00Z", "park", setOf(bands)),
        record("second", "2026-12-13T10:00:00Z", "park", setOf(kettlebell)),
      )
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
  }

  @Test
  fun `a null place has no carried items even when a workout without a place carried some`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val workouts = listOf(record("no-place", "2026-12-13T10:00:00Z", null, setOf(bands)))
    assertEquals(emptySet(), lastCarriedAt(workouts, null))
  }

  @Test
  fun `carried items use the place column when it disagrees with the checkin`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val workouts =
      listOf(record("mixed", "2026-12-13T10:00:00Z", "home", setOf(bands), columnPlaceId = "park"))
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
    assertEquals(emptySet(), lastCarriedAt(workouts, "home"))
  }

  @Test
  fun `an old checkin with a place only inside it contributes carried items`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val workouts =
      listOf(record("old", "2026-12-13T10:00:00Z", "park", setOf(bands), omitColumn = true))
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
  }

  @Test
  fun `pre generated workouts contribute their place column`() {
    val options =
      CheckinOptions(
        places = places,
        workouts =
          listOf(
            record(
              "implicit",
              "2026-12-13T10:00:00Z",
              null,
              columnPlaceId = "home",
              omitCheckin = true,
            ),
          ),
      )
    assertEquals("home", defaultPlaceId(options, monday, zone))
  }

  @Test
  fun `carried items use the place column when the checkin has no place`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val workouts =
      listOf(
        record("implicit", "2026-12-13T10:00:00Z", null, setOf(bands), columnPlaceId = "park"),
      )
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
  }

  @Test
  fun `a newer workout without a checkin or a cancelled one keeps the carried default`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val workouts =
      listOf(
        record("checked-in", "2026-12-10T10:00:00Z", "park", setOf(bands)),
        record("no-checkin", "2026-12-12T10:00:00Z", "park", omitCheckin = true),
        record("cancelled", "2026-12-13T10:00:00Z", "park", status = WorkoutStatus.Cancelled),
      )
    assertEquals(setOf(bands), lastCarriedAt(workouts, "park"))
  }

  private fun record(
    id: String,
    at: String,
    placeId: String?,
    carried: Set<EquipmentRef> = emptySet(),
    completed: Boolean = false,
    columnPlaceId: String? = null,
    omitCheckin: Boolean = false,
    omitColumn: Boolean = false,
    status: WorkoutStatus? = null,
    completedAt: String? = null,
  ): WorkoutRecord {
    val instant = Instant.parse(at)
    val completedInstant =
      completedAt?.let { Instant.parse(it) } ?: if (completed) instant else null
    return WorkoutRecord(
      id = id,
      createdAt = instant,
      status = status ?: if (completed) WorkoutStatus.Completed else WorkoutStatus.Generated,
      checkin = if (omitCheckin) null else Checkin(60, null, emptyList(), null, placeId, carried),
      plan = samplePlan("Synthetic session"),
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = if (completed) Feedback(5, null, emptyMap()) else null,
      completedAt = completedInstant,
      placeId = if (omitColumn) null else columnPlaceId ?: placeId,
    )
  }
}
