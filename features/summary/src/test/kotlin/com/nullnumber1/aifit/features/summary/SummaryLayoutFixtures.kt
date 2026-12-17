package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog

/**
 * Long, synthetic states shared by the layout-invariant matrix tests. The shapes follow the
 * screenshot fixtures: a filled summary, a coach follow-up and a plan-versus-actual review.
 */
internal object SummaryLayoutFixtures {
  /** Longest name in catalog/i18n/ru.json (iron_crosses_stretch), 73 characters. */
  const val LONGEST_RU_NAME =
    "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
  const val LONGEST_EN_NAME =
    "Lying prone stretch with the bent leg pulled towards the opposite shoulder"
  const val LONG_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
  const val THREE_DIGIT_KG = 123.0
  const val FAR_PX = 1_000_000f

  /** Both languages of the longest catalog name, so the review title follows the matrix locale. */
  val reviewNames =
    mapOf(
      "iron_crosses_stretch" to
        ExerciseText(LONGEST_RU_NAME, LONGEST_EN_NAME, emptyList(), TextLanguage.RU),
    )

  /** The same filled state as the summary screenshot fixtures, without new long literals here. */
  fun filledSummary(): SummaryUiState =
    SummaryUiState(
      workoutTitle = "Morning strength",
      blocks =
        listOf(
          BlockSummary("Warm-up", BlockRating.Easy, BlockKind.Warmup),
          BlockSummary("Strength", BlockRating.Hard, BlockKind.Strength),
        ),
      effort = 8,
      howItWent = "Felt strong, squats were heavy.",
    )

  fun question(): DebriefUiState.Question =
    DebriefUiState.Question(
      text = "How many reps did you do in the long set at the training hall?",
      turns =
        listOf(
          DebriefTurn("How was the metcon?", "Five rounds at $LONG_PLACE with 123 kg on the bar."),
          DebriefTurn("Anything sore?", "Shoulders and hips felt fine after the finisher."),
        ),
      answer = "One hundred and twenty three kg in the last set",
      followUps = 2,
    )

  /** Extraction failure with the same fixed Retry and Save labels as the screenshot fixture. */
  fun failed(): DebriefUiState.Failed = DebriefUiState.Failed(AiFailureKind.Offline)

  fun review(): DebriefUiState.Review =
    DebriefUiState.Review(
      buildReviewRows(
        WorkoutPlan(
          "Voice session",
          "Synthetic rationale.",
          40,
          listOf(
            Block(
              BlockKind.Strength,
              BlockFormat.Sets,
              TimerSpec(null, null, null, null, null, null),
              listOf(
                Item(
                  "iron_crosses_stretch",
                  null,
                  3,
                  8,
                  null,
                  null,
                  null,
                  Load(THREE_DIGIT_KG, null, null),
                  null,
                  null,
                ),
              ),
              null,
            ),
            Block(
              BlockKind.Metcon,
              BlockFormat.Amrap,
              TimerSpec(300, null, null, null, null, 5),
              emptyList(),
              null,
            ),
          ),
        ),
        DebriefFacts(
          setLogs =
            listOf(
              SetLog(0, 0, 0, THREE_DIGIT_KG, 6, null, true),
              SetLog(0, 0, 1, 187.5, 5, null, true),
              SetLog(0, 0, 2, 245.0, 4, null, false),
            ),
          metconResults = listOf(MetconResult(1, 4, 7, 312, true)),
        ),
        mapOf("iron_crosses_stretch" to LONGEST_EN_NAME),
      ),
    )
}
