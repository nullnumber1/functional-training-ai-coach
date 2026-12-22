package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.today.RUN_PLACE_CONFIRM_TAG
import com.nullnumber1.aifit.features.checkin.vm.FakeGenerator
import com.nullnumber1.aifit.features.checkin.vm.FakeSettings
import com.nullnumber1.aifit.features.checkin.vm.FakeWorkouts
import com.nullnumber1.aifit.features.checkin.vm.FixedClock
import com.nullnumber1.aifit.features.checkin.vm.TodayRoute
import com.nullnumber1.aifit.features.checkin.vm.TodayViewModel
import java.time.ZoneId
import kotlin.time.Instant
import org.robolectric.shadows.ShadowDialog

internal val syntheticPark = runPlace("park", "Synthetic park")
internal val syntheticTrack = runPlace("track", "Synthetic track")

private fun runPlace(id: String, name: String) =
  Place(
    id = id,
    name = name,
    type = PlaceType.Outdoors,
    inventory = mapOf(EquipmentRef.BuiltIn(Equipment.RunningRoute) to EquipmentStatus.Available),
  )

/** The connected Today with synthetic storage; [visible] is false while it is covered. */
internal class TodayStage(
  private val compose: ComposeContentTestRule,
  val generator: FakeGenerator = FakeGenerator(),
  places: List<Place> = listOf(syntheticPark),
) {
  /** The next workout of the store; the real repository derives it from the rows. */
  val store = FakeWorkouts()
  private val workouts = RecordedRuns(store)
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val restoration = StateRestorationTester(compose)

  val runPlaces: List<String>
    get() = workouts.places

  val openedRuns = mutableListOf<String>()
  var checkins = 0
    private set

  var visible by mutableStateOf(true)

  /** Not a state: only a new composition takes the view model of a new process. */
  var viewModel = newViewModel()
    private set

  init {
    offer(places)
  }

  /** The places that the next opened sheet reads. */
  fun offer(places: List<Place>) {
    generator.options = CheckinOptions(places = places)
  }

  fun show() {
    restoration.setContent {
      AppTheme {
        Surface {
          if (visible) {
            TodayRoute(
              viewModel = viewModel,
              onOpenPreview = { _, _ -> },
              onOpenRun = { openedRuns += it },
              onCheckin = { checkins++ },
              onOpenSettings = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  /** Changes the store or the covering screen and waits for Today to follow. */
  fun change(action: () -> Unit) {
    compose.runOnIdle(action)
    compose.waitForIdle()
  }

  /** The process is killed: the saved state of the screen survives, the view model does not. */
  fun killProcess() {
    viewModel = newViewModel()
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
  }

  /** Only a placed node counts: Today also measures a copy of its actions. */
  fun reveal(matcher: SemanticsMatcher): SemanticsNodeInteraction {
    val node = compose.onNode(matcher and placed)
    if (hasAnyAncestor(scrolls).matches(node.fetchSemanticsNode())) node.performScrollTo()
    return node.assertIsDisplayed()
  }

  fun action(label: Int): SemanticsNodeInteraction =
    reveal(hasClickAction() and hasText(text(label)))

  fun openRunSheet() {
    action(R.string.today_start_run).performClick()
    compose.waitForIdle()
    confirm().assertIsDisplayed()
  }

  fun confirm(): SemanticsNodeInteraction = compose.onNodeWithTag(RUN_PLACE_CONFIRM_TAG)

  /** System Back inside the window of the open sheet. */
  fun pressBackInSheet() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "setup: the sheet is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "setup: the sheet has no back dispatcher"
      }
    compose.runOnUiThread { owner.onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()
    confirm().assertDoesNotExist()
  }

  fun text(id: Int): String = context.getString(id)

  private fun newViewModel() =
    TodayViewModel(
      workouts = workouts,
      settings = FakeSettings(),
      generator = generator,
      clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z")),
      zone = ZoneId.of("UTC"),
    )

  private companion object {
    val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }
    val scrolls = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)
  }
}

/** Accepts run sessions and remembers the place of each one. */
private class RecordedRuns(store: FakeWorkouts) : WorkoutRepository by store {
  val places = mutableListOf<String>()

  override suspend fun createRunSession(plan: WorkoutPlan, placeId: String, at: Instant): String {
    places += placeId
    return "created-run"
  }
}
