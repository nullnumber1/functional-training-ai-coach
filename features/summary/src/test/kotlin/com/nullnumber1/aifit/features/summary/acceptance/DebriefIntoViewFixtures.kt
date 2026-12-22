package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.ExtractDebriefFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import java.lang.reflect.Proxy
import java.time.ZoneId
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject

/** Enough blocks to push the debrief below the window at any font scale. */
internal const val LONG_SUMMARY_BLOCKS = 8

/** Provider answer that ends the debrief: the plan of [IntoViewDebrief] has no missing facts. */
internal const val INTO_VIEW_FACTS =
  """{"sets":[],"blocks":[],"runs":[],"missing":[],"question":null}"""

/**
 * A long Summary on the real path from Continue to the provider. Only the provider, the settings
 * and the storage are synthetic. A null answer is a lost connection.
 */
internal class IntoViewDebrief(
  appScope: CoroutineScope,
  vararg answers: String?,
  val savedState: SavedStateHandle = SavedStateHandle(),
) {
  val provider = GatedProvider(answers.toList())

  val viewModel =
    SummaryViewModel(
      workoutId = longRecord.id,
      workouts = LongWorkouts,
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      debriefRunnerFactory =
        ExtractDebriefFactory(intoViewSettings(), ChatClientProvider { provider }),
    )

  fun describe() {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged("Synthetic note."))
  }
}

/** Every request waits for [release], so the loading phase stays on the screen. */
internal class GatedProvider(private val answers: List<String?>) : ChatClient {
  private var gate = CompletableDeferred<Unit>()

  var requests = 0
    private set

  /** Lets the current request finish; the next one waits again. */
  fun release() {
    val current = gate
    gate = CompletableDeferred()
    current.complete(Unit)
  }

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    val answer = answers.getOrNull(requests)
    requests++
    gate.await()
    return if (answer == null) AiResult.Failure(AiError.Timeout)
    else AiResult.Success(ChatCompletion(answer, null, "stop"))
  }

  override fun close() = Unit
}

private val longRecord: WorkoutRecord =
  SummaryPreviewFixtures.record.copy(
    plan =
      WorkoutPlan(
        title = "Synthetic session",
        rationale = "",
        estimatedMinutes = 60,
        blocks =
          List(LONG_SUMMARY_BLOCKS) {
            Block(
              kind = BlockKind.Strength,
              format = BlockFormat.Sets,
              timer = TimerSpec(null, null, null, null, null, null),
              items = emptyList(),
              note = null,
            )
          },
      ),
  )

private object LongWorkouts : WorkoutRepository by SummaryPreviewFixtures.workouts {
  override suspend fun get(id: String): WorkoutRecord? = longRecord.takeIf { it.id == id }
}

private fun intoViewSettings(): SettingsRepository {
  val unused =
    Proxy.newProxyInstance(
      SettingsRepository::class.java.classLoader,
      arrayOf(SettingsRepository::class.java),
    ) { _, method, _ ->
      error("${method.name} is not used by the debrief")
    } as SettingsRepository
  return object : SettingsRepository by unused {
    override val ai: Flow<AiSettings> =
      flowOf(AiSettings("https://example.test/v1/", "synthetic-model", 20_000, true))

    override suspend fun apiKey(): String = "synthetic-key"
  }
}

/** The loading indicator of the debrief: the only indeterminate progress on this Summary. */
internal fun ComposeContentTestRule.loadingIndicator(): SemanticsNodeInteraction =
  onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true)

private fun ComposeContentTestRule.summaryScroll(): SemanticsNode =
  onNodeWithTag(SummaryTags.SCROLL, useUnmergedTree = true).fetchSemanticsNode()

/** Current position of the Summary scroll in pixels. */
internal fun ComposeContentTestRule.scrollPosition(): Float =
  summaryScroll().config[SemanticsProperties.VerticalScrollAxisRange].value()

/** Moves the Summary scroll as the user does, to [position] pixels from the top. */
internal fun ComposeContentTestRule.scrollSummaryTo(position: Float) {
  val delta = position - scrollPosition()
  onNodeWithTag(SummaryTags.SCROLL, useUnmergedTree = true).performSemanticsAction(
    SemanticsActions.ScrollBy,
  ) { scrollBy ->
    assertTrue(scrollBy(0f, delta), "the scroll was rejected")
  }
  waitForIdle()
}

/** The whole [node] lies inside the visible part of the Summary scroll. */
internal fun ComposeContentTestRule.assertInView(what: String, node: SemanticsNodeInteraction) {
  waitForIdle()
  val target = node.fetchSemanticsNode("$what is not on the screen")
  val bounds = Rect(target.positionInRoot, target.size.toSize())
  val viewport = summaryScroll().boundsInRoot
  assertTrue(
    bounds.top >= viewport.top - 1f && bounds.bottom <= viewport.bottom + 1f,
    "$what is out of view: $bounds, visible part $viewport",
  )
}

/** Some live region, smaller than the whole scroll, speaks [text]. */
internal fun ComposeContentTestRule.assertAnnounced(root: SemanticsNode, text: String) {
  waitForIdle()
  val regions =
    root.withDescendants().filter { node ->
      SemanticsProperties.LiveRegion in node.config &&
        SemanticsProperties.VerticalScrollAxisRange !in node.config
    }
  assertTrue(
    regions.any { region -> region.withDescendants().any { text in it.spoken() } },
    "no live region speaks \"$text\"; live regions: ${regions.size}",
  )
}

private fun SemanticsNode.withDescendants(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.withDescendants() }

private fun SemanticsNode.spoken(): String {
  val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
  val descriptions = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
  return (texts + descriptions).joinToString(" ")
}
