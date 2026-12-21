package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.Checkin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class ContextBuilderTest {
  @Test
  fun `sections have fixed order titles and bodies`() {
    val context = ContextBuilder.build(input())

    assertEquals(
      listOf(
        "Athlete",
        "Place",
        "Catalog",
        "Coach journal",
        "History summary",
        "Recent workouts",
      ),
      context.sections.map { it.title },
    )
    assertEquals("synthetic seed\nTarget frequency: 3 sessions per week", context.sections[0].body)
    assertEquals(
      listOf(
          "Name: Test gym",
          "Type: gym (indoors)",
          "Available: Barbell",
          "Carried: none",
          "Other places: none",
        )
        .joinToString("\n"),
      context.sections[1].body,
    )
    assertEquals(
      "bench_press | Bench press | push_horizontal | barbell, bench",
      context.sections[2].body,
    )
    assertEquals("No journal yet.", context.sections[3].body)
    assertEquals("Completed workouts: 0\nDays since last workout: never", context.sections[4].body)
    assertEquals("No workouts yet.", context.sections[5].body)
    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals(126, context.estimatedTokens)
    assertFalse(context.overBudget)
    assertTrue(
      context
        .render()
        .startsWith(
          """
          ## Athlete
          synthetic seed
          Target frequency: 3 sessions per week

          ## Place
          """
            .trimIndent() + "\n",
        ),
    )
  }

  @Test
  fun `athlete section carries a custom weekly frequency`() {
    val context = ContextBuilder.build(input(frequency = 5))

    assertEquals("synthetic seed\nTarget frequency: 5 sessions per week", context.sections[0].body)
  }

  @Test
  fun `journal text replaces the placeholder`() {
    val context = ContextBuilder.build(input(journal = "Coach note line."))

    assertEquals("Coach note line.", context.sections[3].body)
  }

  @Test
  fun `layer one is trimmed from the oldest while other layers stay whole`() {
    val workouts =
      listOf(
        record("newest", "2026-12-05T23:30:00Z"),
        record("middle", "2026-12-04T23:30:00Z"),
        record("oldest", "2026-12-03T23:30:00Z"),
      )
    val base = ContextBuilder.build(input(journal = "coach note"))
    val digests = workouts.map { WorkoutDigestRenderer.render(it, testZone) }
    // Two digests cost 437 tokens, one costs 278.
    val budget = 437

    val context =
      ContextBuilder.build(input(workouts = workouts, budget = budget, journal = "coach note"))

    assertEquals(listOf("newest", "middle"), context.includedWorkoutIds)
    assertEquals(listOf(digests[0], digests[1]).joinToString("\n"), context.sections.last().body)
    assertEquals(base.sections.dropLast(1), context.sections.dropLast(1))
    assertEquals(437, context.estimatedTokens)
    assertFalse(context.overBudget)
  }

  @Test
  fun `only the newest workout fits one token below the two-digest boundary`() {
    val workouts =
      listOf(
        record("newest", "2026-12-05T23:30:00Z"),
        record("middle", "2026-12-04T23:30:00Z"),
        record("oldest", "2026-12-03T23:30:00Z"),
      )

    val context =
      ContextBuilder.build(input(workouts = workouts, budget = 436, journal = "coach note"))

    assertEquals(listOf("newest"), context.includedWorkoutIds)
    assertEquals(1, context.sections.last().body.lines().size)
    assertEquals(278, context.estimatedTokens)
    assertFalse(context.overBudget)
  }

  @Test
  fun `fixed sections over budget drop every workout and set overBudget`() {
    val context =
      ContextBuilder.build(
        input(workouts = listOf(record("w1", "2026-12-05T23:30:00Z")), budget = 5),
      )

    assertTrue(context.overBudget)
    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals("Trimmed to fit the token budget.", context.sections.last().body)
    // The catalog keeps its one-line floor; history is the layer that gives way.
    assertEquals(131, context.estimatedTokens)
    assertTrue(context.sections[2].body.isNotBlank())
  }

  @Test
  fun `workout that does not fit leaves the trimmed context within its budget`() {
    // The fixed sections, the one-line catalog and the trimming stub cost exactly 131 tokens.
    val budget = 131

    val context =
      ContextBuilder.build(
        input(workouts = listOf(record("w1", "2026-12-05T23:30:00Z")), budget = budget),
      )

    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals("Trimmed to fit the token budget.", context.sections.last().body)
    assertEquals(131, context.estimatedTokens)
    assertFalse(context.overBudget)
    assertTrue(context.estimatedTokens <= budget)
  }

  @Test
  fun `workout that does not fit one token below the boundary sets overBudget`() {
    // The same trimmed context costs 131 tokens, one more than the budget.
    val budget = 130

    val context =
      ContextBuilder.build(
        input(workouts = listOf(record("w1", "2026-12-05T23:30:00Z")), budget = budget),
      )

    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals("Trimmed to fit the token budget.", context.sections.last().body)
    assertEquals(131, context.estimatedTokens)
    assertTrue(context.overBudget)
    assertTrue(context.estimatedTokens > budget)
  }

  @Test
  fun `no workouts and fixed sections over budget keep the no-workouts body`() {
    // Fixed sections with the one-line catalog cost 126 tokens, one more than the budget.
    val context = ContextBuilder.build(input(budget = 125))

    assertEquals("No workouts yet.", context.sections.last().body)
    assertEquals(126, context.estimatedTokens)
    assertTrue(context.overBudget)
  }

  @Test
  fun `an empty catalog is marked unavailable for the caller`() {
    val context = ContextBuilder.build(input(catalog = emptyList()))

    assertTrue(context.catalogUnavailable)
    assertEquals("", context.sections.first { it.title == "Catalog" }.body)
  }

  @Test
  fun `a long seed does not empty the catalog section`() {
    val context = ContextBuilder.build(input(seed = "synthetic seed".repeat(1_000), budget = 2_000))

    val catalog = context.sections.first { it.title == "Catalog" }
    assertTrue(catalog.body.isNotBlank(), "The catalog was emptied by a long seed")
    assertTrue(catalog.body.lines().any { it.contains(" | ") })
    assertTrue(context.overBudget)
  }

  @Test
  fun `place section carries name type environment and equipment by name`() {
    val gym =
      Place(
        "gym",
        "Main gym",
        PlaceType.Gym,
        mapOf(
          EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
          EquipmentRef.BuiltIn(Equipment.Dumbbell) to EquipmentStatus.Missing,
          EquipmentRef.Custom("outdoor_press") to EquipmentStatus.Available,
        ),
      )
    val context =
      ContextBuilder.build(
        input(
          place = gym,
          places = listOf(gym, Place("park", "Riverside", PlaceType.OutdoorPark)),
          customNames = mapOf("outdoor_press" to "Outdoor leg press"),
          carried = setOf(EquipmentRef.BuiltIn(Equipment.Dumbbell), EquipmentRef.Custom("bands")),
        ),
      )

    assertEquals(
      listOf(
          "Name: Main gym",
          "Type: gym (indoors)",
          "Available: Barbell, Dumbbell, Outdoor leg press",
          "Carried: Dumbbell",
          "Other places: Riverside (outdoor park)",
        )
        .joinToString("\n"),
      context.sections.first { it.title == "Place" }.body,
    )
  }

  @Test
  fun `equipment notes follow the available items of the chosen place only`() {
    val gym = testPlace.copy(inventoryNote = "One 28 kg kettlebell")
    val park = Place("park", "Riverside", PlaceType.OutdoorPark, inventoryNote = "Low ceiling")
    val context = ContextBuilder.build(input(place = gym, places = listOf(gym, park)))

    assertEquals(
      listOf(
          "Name: Test gym",
          "Type: gym (indoors)",
          "Available: Barbell",
          "Equipment notes: One 28 kg kettlebell",
          "Carried: none",
          "Other places: Riverside (outdoor park)",
        )
        .joinToString("\n"),
      context.sections.first { it.title == "Place" }.body,
    )
    assertFalse("Low ceiling" in context.render(), "Another place's note reached the context")
  }

  @Test
  fun `a blank equipment note adds no line`() {
    val gym = testPlace.copy(inventoryNote = "   ")
    val context = ContextBuilder.build(input(place = gym))

    assertFalse("Equipment notes" in context.sections.first { it.title == "Place" }.body)
  }

  @Test
  fun `place section writes none for empty lists and a single place`() {
    val home = Place("home", "Home", PlaceType.Home)
    val context = ContextBuilder.build(input(place = home, places = listOf(home)))

    assertEquals(
      listOf(
          "Name: Home",
          "Type: home (indoors)",
          "Available: none",
          "Carried: none",
          "Other places: none",
        )
        .joinToString("\n"),
      context.sections.first { it.title == "Place" }.body,
    )
  }

  @Test
  fun `outdoor place is marked outdoors and unknown custom ids are dropped`() {
    val park =
      Place(
        "park",
        "Riverside",
        PlaceType.Outdoors,
        mapOf(EquipmentRef.Custom("gone") to EquipmentStatus.Available),
      )
    val context = ContextBuilder.build(input(place = park, places = listOf(park)))

    assertEquals(
      listOf(
          "Name: Riverside",
          "Type: outdoors",
          "Available: none",
          "Carried: none",
          "Other places: none",
        )
        .joinToString("\n"),
      context.sections.first { it.title == "Place" }.body,
    )
  }

  @Test
  fun `layer one uses the place name of each workout and never a raw id`() {
    val byPlace = record("by_place", "2026-12-05T23:30:00Z").copy(placeId = "gym", checkin = null)
    val byCheckin =
      record("by_checkin", "2026-12-04T23:30:00Z")
        .copy(
          placeId = null,
          checkin =
            Checkin(
              40,
              null,
              emptyList(),
              null,
              placeId = "home",
              carried =
                setOf(
                  EquipmentRef.BuiltIn(Equipment.PullUpBar),
                  EquipmentRef.Custom("portable_ring"),
                  EquipmentRef.Custom("unknown_id"),
                ),
            ),
        )
    val unknown = record("unknown", "2026-12-03T23:30:00Z").copy(placeId = "deleted")
    val names = mapOf("gym" to "Main gym", "home" to "Home")
    val context =
      ContextBuilder.build(
        input(
          workouts = listOf(byPlace, byCheckin, unknown),
          placeNames = names,
          customNames = mapOf("portable_ring" to "Portable rings"),
          budget = Int.MAX_VALUE,
        ),
      )

    val rendered = context.render()
    val lines = context.sections.last().body.lines().map { Json.parseToJsonElement(it).jsonObject }
    assertEquals("Main gym", lines[0]["place"]?.toString()?.trim('"'))
    assertEquals("Home", lines[1]["place"]?.toString()?.trim('"'))
    assertFalse("place" in lines[2], "A deleted place id must not leak into the digest")
    // Check the whole rendered context, not just the history section.
    listOf("checkin", "place_id", "portable_ring", "unknown_id").forEach { token ->
      assertFalse(token in rendered, "$token reached the context:\n$rendered")
    }
    listOf("gym", "home", "deleted").forEach { id ->
      assertFalse("\"$id\"" in rendered, "Raw place id $id reached the context")
    }
    assertEquals(
      listOf("Portable rings", "Pull Up Bar"),
      lines[1]["brought"]!!.jsonArray.map { it.toString().trim('"') },
    )
  }
}
