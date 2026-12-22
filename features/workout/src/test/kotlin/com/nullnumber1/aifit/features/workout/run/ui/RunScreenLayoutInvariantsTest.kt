package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetContent
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustSheetContent
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustments
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The run screen group keeps its layout invariants across the worst font, locale and width mix.
 * Each case uses the longest Russian name in the catalog and a three-digit load, so a wrap inside a
 * word or a clipped dose is caught instead of being hidden by short sample data. The states come
 * from the screenshot fixtures; no new golden is recorded.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunScreenLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun heroCard() {
    renderRun(longState())
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = EXERCISE_NAMES)
  }

  /** A hyphenated Russian compound in the hero title breaks after its hyphens. */
  @Test
  fun heroCardHyphenatedTitle() {
    renderRun(longState().copy(title = HYPHENATED_RU_TITLE))
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = EXERCISE_NAMES)
  }

  @Test
  fun amrapHeroCard() {
    renderRun(longAmrap())
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = EXERCISE_NAMES)
  }

  @Test
  fun pausedHeroCard() {
    val state = longAmrap()
    renderRun(state.copy(timer = state.timer?.copy(paused = true)))
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = EXERCISE_NAMES)
  }

  @Test
  fun forTimeHeroCard() {
    renderRun(longForTime())
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = EXERCISE_NAMES)
  }

  @Test
  fun blockList() {
    val state = longState()
    renderRun(state, logContent = { RunPlanList(state.block.items) })
    scrollToEnd(RUN_SCROLL_VIEW_TAG)
    compose.assertLayoutInvariants(
      compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG),
      exerciseNames = EXERCISE_NAMES,
    )
  }

  @Test
  fun restBar() {
    compose.setContent {
      matrix.Content {
        AppTheme { Surface { RestBar(sampleRestState().timer, visible = true) } }
      }
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onNodeWithTag(REST_BAR_TAG))
  }

  @Test
  fun techniqueSheet() {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            TechniqueSheetContent(
              name = LONGEST_RU_NAME,
              images = emptyList(),
              instructions = INSTRUCTIONS,
              note = LONG_NOTE,
            )
          }
        }
      }
    }
    scrollToEnd(TECHNIQUE_SCROLL_TAG)
    compose.assertLayoutInvariants(compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG))
  }

  @Test
  fun adjustSheets() {
    compose.setContent {
      matrix.Content {
        AppTheme { Surface { RunAdjustSheetContent(longDraft(), {}, SnackbarHostState()) } }
      }
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = EXERCISE_NAMES)
  }

  private fun renderRun(state: RunUiState, logContent: @Composable () -> Unit = {}) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            WorkoutRunScreen(
              RunScreenState.Ready(state),
              {},
              {},
              {},
              {},
              {},
              {},
              {},
              logContent = logContent,
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun scrollToEnd(tag: String) {
    compose.waitForIdle()
    compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.ScrollBy) {
      check(it(0f, FAR_PX))
    }
    compose.waitForIdle()
  }

  private fun longState(): RunUiState {
    val base = sampleRunState()
    return base.copy(
      title = LONG_TITLE,
      block = base.block.copy(items = listOf(longItem(0), longItem(1))),
    )
  }

  private fun longAmrap(): RunUiState {
    val base = sampleAmrapState()
    return base.copy(
      title = LONG_TITLE,
      block = base.block.copy(items = listOf(longItem(0), longItem(1))),
    )
  }

  /** The last For Time block with an elapsed clock, as the Russian run golden builds it. */
  private fun longForTime(): RunUiState {
    val amrap = longAmrap()
    return amrap.copy(
      blockIndex = amrap.blockCount - 1,
      block = amrap.block.copy(format = BlockFormat.ForTime),
      timer =
        amrap.timer?.copy(
          remaining = FOR_TIME_ELAPSED.seconds,
          progress = FOR_TIME_PROGRESS,
          round = null,
          totalRounds = null,
          countUp = true,
        ),
      remainingMinutes = FOR_TIME_MINUTES_LEFT,
      isLastBlock = true,
      canFinishEarly = true,
    )
  }

  private fun longDraft(): RunAdjustments =
    RunAdjustments(
      blocks =
        listOf(
          BlockUi(
            index = 0,
            kind = BlockKind.Strength,
            format = BlockFormat.Sets,
            timer = TimerSpec(null, null, null, null, null, null),
            items = listOf(longItem(0), longItem(1)),
            note = LONG_NOTE,
            completed = false,
            locked = false,
          ),
        ),
      feedback = LONG_FEEDBACK,
      dictationButton = DictationButtonState.Idle,
    )

  private fun longItem(index: Int) =
    ItemUi(
      index = index,
      name = if (index == 0) LONGEST_RU_NAME else SECOND_RU_NAME,
      item =
        Item(
          exerciseId = "synthetic-$index",
          newExercise = null,
          sets = 3,
          reps = 10 + index,
          timeSec = null,
          distanceM = null,
          calories = null,
          load = Load(THREE_DIGIT_KG + index, null, null),
          restSec = 90,
          note = null,
        ),
      suggestion = false,
    )

  companion object {
    /**
     * The points the #538 exception used to skip. They stay in the list in every matrix mode, so a
     * fast gate still exercises the removal of the exception.
     */
    private val RETIRED_EXCEPTION_POINTS: List<Array<Any>> =
      listOf(
        arrayOf<Any>(1.5f, "en-XA", 320),
        arrayOf<Any>(1.75f, "en-XA", 320),
        arrayOf<Any>(2.0f, "en-XA", 320),
      )

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> =
      (LayoutMatrix.cases() + RETIRED_EXCEPTION_POINTS).distinctBy { it.toList() }

    // Longest name in catalog/i18n/ru.json (Iron_Crosses_stretch), 73 characters.
    const val LONGEST_RU_NAME =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    const val SECOND_RU_NAME =
      "Подъём одной руки с гантелью в сторону лёжа на боку на наклонной скамье"
    val EXERCISE_NAMES = setOf(LONGEST_RU_NAME, SECOND_RU_NAME)
    const val LONG_TITLE =
      "Интервальная тренировка на беговой дорожке с гантелями и длинным названием"
    // The Pixel 7 report title (#525): at fontScale 1 its last part split inside the word.
    const val HYPHENATED_RU_TITLE = "Приседания, жим стоя и связка гребля-махи-подтягивания"
    const val LONG_NOTE = "Keep the shoulder blade down and control the whole range of motion."
    const val LONG_FEEDBACK = "Less pressing today, more time on the single leg movements."
    const val THREE_DIGIT_KG = 123.0
    const val FAR_PX = 1_000_000f
    const val FOR_TIME_ELAPSED = 95
    const val FOR_TIME_PROGRESS = 0.4f
    const val FOR_TIME_MINUTES_LEFT = 2

    val INSTRUCTIONS =
      listOf(
        "Исходное положение: положение седа, руки удерживают мяч с внешней стороны на груди.",
        "Выполнение: удерживая мяч на груди, присесть ниже параллели, затем мощно вставая из седа.",
        "После отскока мяча от мишени поймать его и плавно уйти в исходное положение.",
        "Держите корпус стабильным, не разводите колени в стороны и контролируйте дыхание.",
      )
  }
}
