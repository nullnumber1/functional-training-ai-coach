package com.nullnumber1.aifit

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.navigation3.runtime.NavKey
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.R as CheckinR
import com.nullnumber1.aifit.features.workout.R as WorkoutR
import com.nullnumber1.aifit.navigation.Destination
import com.nullnumber1.aifit.widget.WidgetIntents
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WidgetIntentRoutingTest {

  @get:Rule val compose = createEmptyComposeRule()

  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  @Before
  fun completeOnboarding() = runBlocking {
    app.widgetUpdaterOverride = WidgetUpdater {}
    app.graph.settings.setOnboardingCompleted()
  }

  @Test
  fun `parseWidgetLaunch extracts workout id or generate flag and ignores blank intents`() {
    assertNull(parseWidgetLaunch(null))
    assertNull(parseWidgetLaunch(Intent(Intent.ACTION_MAIN)))
    assertNull(parseWidgetLaunch(Intent().putExtra(WidgetIntents.EXTRA_WORKOUT_ID, "  ")))
    assertEquals(
      WidgetLaunch.OpenWorkout("w-1"),
      parseWidgetLaunch(Intent().putExtra(WidgetIntents.EXTRA_WORKOUT_ID, "w-1")),
    )
    assertEquals(
      WidgetLaunch.Generate,
      parseWidgetLaunch(Intent().putExtra(WidgetIntents.EXTRA_GENERATE, true)),
    )
  }

  @Test
  fun `resolveWidgetDestination routes by status and ignores missing or finished workouts`() =
    runTest {
      val generated = sampleWorkout(id = "w-gen", status = WorkoutStatus.Generated)
      val running = sampleWorkout(id = "w-run", status = WorkoutStatus.InProgress)
      val completed =
        sampleWorkout(
          id = "w-done",
          status = WorkoutStatus.Completed,
          completedAt = "2026-12-06T09:00:00Z",
        )
      val cancelled = sampleWorkout(id = "w-cancel", status = WorkoutStatus.Cancelled)
      val workouts = FakeWorkoutQueries(listOf(generated, running, completed, cancelled))

      assertEquals(
        Destination.Checkin,
        resolveWidgetDestination(WidgetLaunch.Generate, workouts),
      )
      assertEquals(
        Destination.WorkoutPreview("w-gen"),
        resolveWidgetDestination(WidgetLaunch.OpenWorkout("w-gen"), workouts),
      )
      assertEquals(
        Destination.WorkoutRun("w-run"),
        resolveWidgetDestination(WidgetLaunch.OpenWorkout("w-run"), workouts),
      )
      assertNull(resolveWidgetDestination(WidgetLaunch.OpenWorkout("w-done"), workouts))
      assertNull(resolveWidgetDestination(WidgetLaunch.OpenWorkout("w-cancel"), workouts))
      assertNull(resolveWidgetDestination(WidgetLaunch.OpenWorkout("unknown-id"), workouts))
    }

  @Test
  fun `navigateFromWidget avoids duplicates collapses tabs and preserves onboarding`() {
    val onboarding = mutableListOf<NavKey>(Destination.Onboarding)
    navigateFromWidget(onboarding, Destination.Checkin)
    assertEquals(listOf<NavKey>(Destination.Onboarding), onboarding)

    val stack = mutableListOf<NavKey>(Destination.Home)
    navigateFromWidget(stack, Destination.Checkin)
    assertEquals(listOf<NavKey>(Destination.Home, Destination.Checkin), stack)

    // Repeated identical intent does not duplicate the top screen.
    navigateFromWidget(stack, Destination.Checkin)
    assertEquals(listOf<NavKey>(Destination.Home, Destination.Checkin), stack)

    // Navigating from another tab collapses back to Home without duplicating.
    val fromTab =
      mutableListOf<NavKey>(
        Destination.Home,
        Destination.History,
        Destination.HistoryDetail("old"),
      )
    navigateFromWidget(fromTab, Destination.WorkoutPreview("w-1"))
    assertEquals(listOf<NavKey>(Destination.Home, Destination.WorkoutPreview("w-1")), fromTab)
  }

  @Test
  fun `MainActivity onCreate opens WorkoutPreview for a generated workout extra`() {
    val record = sampleWorkout(id = "w-preview", title = "Widget preview session")
    runBlocking { app.graph.workouts.replaceAll(listOf(record)) }

    val intent =
      Intent(app, MainActivity::class.java).putExtra(WidgetIntents.EXTRA_WORKOUT_ID, record.id)
    ActivityScenario.launch<MainActivity>(intent).use {
      waitForText("Widget preview session")
      waitForText(app.getString(WorkoutR.string.preview_start_workout))
    }
  }

  @Test
  fun `MainActivity onCreate opens WorkoutRun for an in-progress workout extra`() {
    val record =
      sampleWorkout(
        id = "w-run",
        title = "Widget active session",
        status = WorkoutStatus.InProgress,
      )
    runBlocking { app.graph.workouts.replaceAll(listOf(record)) }

    val intent =
      Intent(app, MainActivity::class.java).putExtra(WidgetIntents.EXTRA_WORKOUT_ID, record.id)
    ActivityScenario.launch<MainActivity>(intent).use {
      waitForText("Widget active session")
      waitForText(app.getString(WorkoutR.string.run_finish_workout))
    }
  }

  @Test
  fun `MainActivity onCreate opens Checkin for generate extra`() {
    val intent = Intent(app, MainActivity::class.java).putExtra(WidgetIntents.EXTRA_GENERATE, true)
    ActivityScenario.launch<MainActivity>(intent).use {
      waitForText(app.getString(CheckinR.string.checkin_title))
    }
  }

  @Test
  fun `MainActivity onCreate ignores unknown workout id without crashing`() {
    runBlocking { app.graph.workouts.replaceAll(emptyList()) }

    val intent =
      Intent(app, MainActivity::class.java).putExtra(WidgetIntents.EXTRA_WORKOUT_ID, "missing-id")
    ActivityScenario.launch<MainActivity>(intent).use {
      waitForText(app.getString(R.string.tab_today))
    }
  }

  @Test
  fun `MainActivity onNewIntent routes to Checkin and repeated intent does not duplicate stack`() {
    val generated = sampleWorkout(id = "w-warm", title = "Warm intent workout")
    runBlocking { app.graph.workouts.replaceAll(listOf(generated)) }

    ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { scenario ->
      waitForText(app.getString(R.string.tab_today))

      val generateIntent =
        Intent(app, MainActivity::class.java).putExtra(WidgetIntents.EXTRA_GENERATE, true)
      scenario.onActivity { activity -> deliverNewIntent(activity, generateIntent) }
      waitForText(app.getString(CheckinR.string.checkin_title))

      // Deliver the same intent again; Checkin must appear only once on the back stack.
      scenario.onActivity { activity -> deliverNewIntent(activity, generateIntent) }
      compose.waitForIdle()
      compose.onNode(hasText(app.getString(CheckinR.string.checkin_title))).assertIsDisplayed()

      // A single Back press must return straight to Today.
      scenario.onActivity { activity -> activity.onBackPressedDispatcher.onBackPressed() }
      waitForText(app.getString(R.string.tab_today))

      // Switching to a workout intent from Today opens WorkoutPreview.
      val workoutIntent =
        Intent(app, MainActivity::class.java).putExtra(WidgetIntents.EXTRA_WORKOUT_ID, generated.id)
      scenario.onActivity { activity -> deliverNewIntent(activity, workoutIntent) }
      waitForText("Warm intent workout")
      waitForText(app.getString(WorkoutR.string.preview_start_workout))
    }
  }

  private fun deliverNewIntent(activity: MainActivity, intent: Intent) {
    InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, intent)
  }

  private fun waitForText(text: String) {
    compose.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
      compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }
    compose.onAllNodes(hasText(text))[0].assertIsDisplayed()
  }

  private companion object {
    const val WAIT_TIMEOUT_MS = 5_000L
  }
}
