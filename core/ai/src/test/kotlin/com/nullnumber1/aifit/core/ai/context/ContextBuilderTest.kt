package com.nullnumber1.aifit.core.ai.context

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContextBuilderTest {
  @Test
  fun `sections have fixed order titles and bodies`() {
    val context = ContextBuilder.build(input())

    assertEquals(
      listOf(
        "Athlete",
        "Equipment",
        "Catalog",
        "Coach journal",
        "History summary",
        "Recent workouts",
      ),
      context.sections.map { it.title },
    )
    assertEquals("synthetic seed\nTarget frequency: 3 sessions per week", context.sections[0].body)
    assertEquals(
      "barbell: available\nbodyweight: missing\nrower: missing",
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
    assertEquals(116, context.estimatedTokens)
    assertFalse(context.overBudget)
    assertTrue(
      context
        .render()
        .startsWith(
          """
          ## Athlete
          synthetic seed
          Target frequency: 3 sessions per week

          ## Equipment
          """
            .trimIndent() + "\n",
        ),
    )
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
    // Two digests cost 427 tokens, one costs 268.
    val budget = 427

    val context =
      ContextBuilder.build(input(workouts = workouts, budget = budget, journal = "coach note"))

    assertEquals(listOf("newest", "middle"), context.includedWorkoutIds)
    assertEquals(listOf(digests[0], digests[1]).joinToString("\n"), context.sections.last().body)
    assertEquals(base.sections.dropLast(1), context.sections.dropLast(1))
    assertEquals(427, context.estimatedTokens)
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
      ContextBuilder.build(input(workouts = workouts, budget = 426, journal = "coach note"))

    assertEquals(listOf("newest"), context.includedWorkoutIds)
    assertEquals(1, context.sections.last().body.lines().size)
    assertEquals(268, context.estimatedTokens)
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
    assertEquals(122, context.estimatedTokens)
    assertTrue(context.sections[2].body.isNotBlank())
  }

  @Test
  fun `workout that does not fit leaves the trimmed context within its budget`() {
    // The fixed sections, the one-line catalog and the trimming stub cost exactly 122 tokens.
    val budget = 122

    val context =
      ContextBuilder.build(
        input(workouts = listOf(record("w1", "2026-12-05T23:30:00Z")), budget = budget),
      )

    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals("Trimmed to fit the token budget.", context.sections.last().body)
    assertEquals(122, context.estimatedTokens)
    assertFalse(context.overBudget)
    assertTrue(context.estimatedTokens <= budget)
  }

  @Test
  fun `workout that does not fit one token below the boundary sets overBudget`() {
    // The same trimmed context costs 122 tokens, one more than the budget.
    val budget = 121

    val context =
      ContextBuilder.build(
        input(workouts = listOf(record("w1", "2026-12-05T23:30:00Z")), budget = budget),
      )

    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals("Trimmed to fit the token budget.", context.sections.last().body)
    assertEquals(122, context.estimatedTokens)
    assertTrue(context.overBudget)
    assertTrue(context.estimatedTokens > budget)
  }

  @Test
  fun `no workouts and fixed sections over budget keep the no-workouts body`() {
    // Fixed sections with the one-line catalog cost 116 tokens, one more than the budget.
    val context = ContextBuilder.build(input(budget = 115))

    assertEquals("No workouts yet.", context.sections.last().body)
    assertEquals(116, context.estimatedTokens)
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
}
