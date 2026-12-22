package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.displayName
import com.nullnumber1.aifit.core.model.isOutdoors

private const val RECENT_WORKOUTS = "Recent workouts"
private const val PLACE = "Place"
private const val NONE = "none"
private const val NO_WORKOUTS = "No workouts yet."
private const val TRIMMED = "Trimmed to fit the token budget."
/** Hard cap on the catalog section, independent of the total context budget (issue #161). */
private const val CATALOG_TOKEN_LIMIT = 10_000

/**
 * Assembles the prompt context in a fixed order: untrimmed profile, inventory, catalog and layers
 * 2–3, then as many layer-1 digests as the token budget allows, newest first (§5.3). The catalog is
 * trimmed first, so the history digest always sees what is left of the budget.
 */
object ContextBuilder {
  fun build(input: CoachContextInput): CoachContext {
    val fallbackBody = if (input.recentWorkouts.isEmpty()) NO_WORKOUTS else TRIMMED
    val athlete = ContextSection("Athlete", athlete(input.seed, input.frequencyPerWeek))
    val place = ContextSection(PLACE, place(input))
    val journal = ContextSection("Coach journal", input.journal ?: "No journal yet.")
    val summary = ContextSection("History summary", HistorySummaryRenderer.render(input.summary))
    val history = ContextSection(RECENT_WORKOUTS, fallbackBody)
    // An empty catalog body contributes no characters, so rendering this skeleton measures exactly
    // the overhead around the catalog. One token absorbs the estimator's ceiling when the body is
    // appended to the skeleton.
    val overhead =
      TokenEstimator.estimate(
        listOf(athlete, place, ContextSection("Catalog", ""), journal, summary, history)
          .renderSections(),
      )
    // The catalog never gives way entirely: a prompt without an exercise id cannot produce a valid
    // plan. History is the layer that shrinks first (§5.3).
    val catalogBudget =
      maxOf(
        minOf(input.tokenBudget - overhead - 1, CATALOG_TOKEN_LIMIT),
        minimumCatalogTokens(input),
      )
    val catalog =
      ContextSection(
        "Catalog",
        CatalogTrimmer.render(
          CatalogTrimmer.select(input.catalog, input.usedExerciseIds, catalogBudget),
        ),
      )
    val fixed = listOf(athlete, place, catalog, journal, summary)
    val prefix = listOf(fixed.renderSections(), "", "## $RECENT_WORKOUTS", "").joinToString("\n")
    // The budget check must use the same fallback body that render() uses when no digest fits:
    // an empty history is shorter than the trimming stub. Otherwise a rendered context that
    // exceeds the budget could be reported as within it.
    val fitsWithoutWorkouts = TokenEstimator.estimate(prefix + fallbackBody) <= input.tokenBudget

    val digests = mutableListOf<String>()
    val includedIds = mutableListOf<String>()
    if (fitsWithoutWorkouts) {
      for (record in input.recentWorkouts) {
        val digest =
          WorkoutDigestRenderer.render(record, input.zone, input.placeNames, input.customNames)
        val candidate = (digests + digest).joinToString("\n")
        if (TokenEstimator.estimate(prefix + candidate) > input.tokenBudget) break
        digests += digest
        includedIds += record.id
      }
    }

    val body = if (digests.isEmpty()) fallbackBody else digests.joinToString("\n")
    val sections = fixed + ContextSection(RECENT_WORKOUTS, body)
    val tokens = TokenEstimator.estimate(sections.renderSections())
    return CoachContext(
      sections,
      includedIds,
      tokens,
      !fitsWithoutWorkouts,
      catalogUnavailable = input.catalog.isEmpty(),
    )
  }

  /**
   * Cost of the shortest compact line in the group [CatalogTrimmer] starts with, including the
   * separator before a second line. Keeping the budget at or above it guarantees at least one
   * exercise survives trimming, however long the seed or the check-in note is.
   */
  private fun minimumCatalogTokens(input: CoachContextInput): Int {
    val candidates =
      input.catalog.filter { it.id.value in input.usedExerciseIds }.ifEmpty { input.catalog }
    return candidates.minOfOrNull {
      TokenEstimator.estimateLength(CatalogTrimmer.render(it).length + 1)
    } ?: 0
  }

  private fun athlete(seed: String, frequency: Int): String =
    "$seed\nTarget frequency: $frequency sessions per week"

  /** The chosen place, its environment, available and carried items, and the other places. */
  private fun place(input: CoachContextInput): String {
    fun label(ref: EquipmentRef): String =
      when (ref) {
        is EquipmentRef.BuiltIn -> ref.equipment.displayName()
        is EquipmentRef.Custom -> input.customNames[ref.id] ?: ref.id
      }
    fun known(ref: EquipmentRef): Boolean =
      when (ref) {
        is EquipmentRef.BuiltIn -> ref.equipment != Equipment.Bodyweight
        is EquipmentRef.Custom -> ref.id in input.customNames
      }
    fun render(refs: Set<EquipmentRef>): String =
      refs.filter(::known).sortedBy(::label).joinToString(", ", transform = ::label).ifEmpty {
        NONE
      }

    val type = input.place.type
    val environment = if (type.isOutdoors) "outdoors" else "indoors"
    val typeLine =
      if (type.displayName == environment) "Type: $environment"
      else "Type: ${type.displayName} ($environment)"
    val available =
      input.place.inventory.filterValues { it == EquipmentStatus.Available }.keys + input.carried
    val others =
      input.places
        .filter { it.id != input.place.id }
        .sortedBy { it.name }
        .joinToString(", ") { "${it.name} (${it.type.displayName})" }
        .ifEmpty { NONE }
    // Only the chosen place sends its note; the other places stay a name and a type.
    val note = input.place.inventoryNote?.takeIf { it.isNotBlank() }
    val lines = buildList {
      add("Name: ${input.place.name}")
      add(typeLine)
      add("Available: ${render(available)}")
      if (note != null) add("Equipment notes: $note")
      add("Carried: ${render(input.carried)}")
      add("Other places: $others")
    }
    val weather = input.weatherLine
    return if (weather == null) lines.joinToString("\n") else (lines + weather).joinToString("\n")
  }
}
