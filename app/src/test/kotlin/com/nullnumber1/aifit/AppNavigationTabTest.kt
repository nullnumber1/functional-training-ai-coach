package com.nullnumber1.aifit

import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Child screens must keep their parent tab selected; other screens have no bottom bar. */
class AppNavigationTabTest {

  @Test
  fun `history children stay on the history tab`() {
    assertEquals(Destination.History, tabFor(Destination.History))
    assertEquals(Destination.History, tabFor(Destination.HistoryDetail("synthetic-workout")))
    assertEquals(Destination.History, tabFor(Destination.Progress))
  }

  @Test
  fun `reselecting the History tab returns to the workouts view`() {
    assertEquals(
      HistoryView.Workouts,
      historyViewAfterTabSelect(Destination.History, Destination.History, HistoryView.Progress),
    )
    assertEquals(
      HistoryView.Progress,
      historyViewAfterTabSelect(Destination.Home, Destination.Home, HistoryView.Progress),
    )
  }

  @Test
  fun `exercise detail stays on the exercises tab`() {
    assertEquals(Destination.Catalog, tabFor(Destination.Catalog))
    assertEquals(Destination.Catalog, tabFor(Destination.ExerciseDetail("synthetic-exercise")))
  }

  @Test
  fun `screens outside the tabs have no selection`() {
    assertEquals(Destination.Home, tabFor(Destination.Home))
    assertEquals(Destination.Settings, tabFor(Destination.Settings))
    listOf(
        Destination.Onboarding,
        Destination.Checkin,
        Destination.WorkoutPreview("1"),
        Destination.WorkoutRun("1"),
        Destination.Summary("1"),
      )
      .forEach { assertNull(tabFor(it)) }
  }
}
