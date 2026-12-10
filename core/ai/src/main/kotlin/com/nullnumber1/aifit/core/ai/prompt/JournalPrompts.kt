package com.nullnumber1.aifit.core.ai.prompt

/**
 * Versioned instructions for rewriting the coach journal (layer 3, §5.3). The version follows the
 * same rule as [SystemPrompts]: released text stays addressable by number, and a hash test pins it.
 */
object JournalPrompts {
  const val CURRENT: Int = 1

  fun system(version: Int = CURRENT): String =
    when (version) {
      VERSION_1_NUMBER -> VERSION_1_TEXT
      else -> throw IllegalArgumentException("Unknown journal prompt version: $version")
    }

  /** Builds one request from the previous journal and the already rendered context layers. */
  fun user(previousJournal: String?, historySummary: String, workouts: List<String>): String =
    listOf(
        "## Previous journal",
        previousJournal?.takeIf { it.isNotBlank() } ?: NONE,
        "## History summary",
        historySummary,
        "## Workouts since the last journal",
        workouts.joinToString("\n"),
      )
      .joinToString("\n\n")

  private const val NONE = "None"
  private const val VERSION_1_NUMBER = 1

  private val VERSION_1_TEXT =
    """
    You keep a coach's journal about one athlete. Rewrite the journal so it keeps what matters for planning future sessions: goals, limits and injuries, how the athlete responds to load, preferences, attendance and progress. At most 300 words, plain English, no lists of single workouts. Answer with JSON that matches the schema.
    """
      .trimIndent()
}
