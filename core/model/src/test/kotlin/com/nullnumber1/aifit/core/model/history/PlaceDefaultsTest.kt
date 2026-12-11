package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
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
    status: WorkoutStatus? = null,
  ): WorkoutRecord {
    val instant = Instant.parse(at)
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
      completedAt = if (completed) instant else null,
      placeId = columnPlaceId ?: placeId,
    )
  }
}
