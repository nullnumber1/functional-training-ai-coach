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
    assertEquals("Completed workouts: 0", context.sections[4].body)
    assertEquals("No workouts yet.", context.sections[5].body)
    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals(106, context.estimatedTokens)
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
    // Two digests cost 417 tokens, one costs 258.
    val budget = 417

    val context =
      ContextBuilder.build(input(workouts = workouts, budget = budget, journal = "coach note"))

    assertEquals(listOf("newest", "middle"), context.includedWorkoutIds)
    assertEquals(listOf(digests[0], digests[1]).joinToString("\n"), context.sections.last().body)
    assertEquals(base.sections.dropLast(1), context.sections.dropLast(1))
    assertEquals(417, context.estimatedTokens)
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
      ContextBuilder.build(input(workouts = workouts, budget = 416, journal = "coach note"))

    assertEquals(listOf("newest"), context.includedWorkoutIds)
    assertEquals(1, context.sections.last().body.lines().size)
    assertEquals(258, context.estimatedTokens)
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
    // The catalog does not fit the budget, so only the fixed sections remain.
    assertEquals(91, context.estimatedTokens)
  }

  @Test
  fun `workout that does not fit leaves the trimmed context within its budget`() {
    // The fixed sections with the trimming stub cost exactly 91 tokens without the catalog.
    val budget = 111

    val context =
      ContextBuilder.build(
        input(workouts = listOf(record("w1", "2026-12-05T23:30:00Z")), budget = budget),
      )

    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals("Trimmed to fit the token budget.", context.sections.last().body)
    assertEquals(91, context.estimatedTokens)
    assertFalse(context.overBudget)
    assertTrue(context.estimatedTokens <= budget)
  }

  @Test
  fun `workout that does not fit one token below the boundary sets overBudget`() {
    // The same trimmed context costs 91 tokens, one more than the budget.
    val budget = 90

    val context =
      ContextBuilder.build(
        input(workouts = listOf(record("w1", "2026-12-05T23:30:00Z")), budget = budget),
      )

    assertEquals(emptyList<String>(), context.includedWorkoutIds)
    assertEquals("Trimmed to fit the token budget.", context.sections.last().body)
    assertEquals(91, context.estimatedTokens)
    assertTrue(context.overBudget)
    assertTrue(context.estimatedTokens > budget)
  }

  @Test
  fun `no workouts and fixed sections over budget keep the no-workouts body`() {
    // Fixed sections without a catalog cost 86 tokens, one more than the budget.
    val context = ContextBuilder.build(input(budget = 85))

    assertEquals("No workouts yet.", context.sections.last().body)
    assertEquals(86, context.estimatedTokens)
    assertTrue(context.overBudget)
  }
}
