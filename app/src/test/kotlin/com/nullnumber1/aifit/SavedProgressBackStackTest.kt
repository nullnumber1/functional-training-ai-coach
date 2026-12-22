package com.nullnumber1.aifit

import android.content.Context
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.R as HistoryR
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A back stack that an older version saved with its Progress screen opens History (#619). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SavedProgressBackStackTest {
  @get:Rule val compose = createComposeRule()

  // Plain fields, not snapshot state: the new version is composed only from the saved state.
  private var updated = false
  private lateinit var backStack: NavBackStack<NavKey>

  @Test
  fun `a restored Progress lands on History with the Progress view`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      backStack = rememberNavBackStack(Destination.Home, Destination.Progress)
      if (updated) AppTheme { AppNavHost(backStack) }
    }
    compose.waitForIdle()

    updated = true
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(listOf<NavKey>(Destination.Home, Destination.History), backStack.toList())
    val progress =
      ApplicationProvider.getApplicationContext<Context>()
        .getString(HistoryR.string.history_view_progress)
    compose.onNodeWithText(progress, substring = true).assertIsSelected()
  }

  @Test
  fun `Progress above History leaves one History and keeps the screens around it`() {
    val detail = Destination.HistoryDetail("synthetic-workout")
    val stack =
      mutableListOf<NavKey>(
        Destination.Home,
        Destination.History,
        Destination.Progress,
        detail,
      )

    assertTrue(replaceSavedProgress(stack))

    assertEquals(listOf<NavKey>(Destination.Home, Destination.History, detail), stack)
  }

  @Test
  fun `a stack without Progress does not change`() {
    val stack = mutableListOf<NavKey>(Destination.Home, Destination.History)

    assertFalse(replaceSavedProgress(stack))

    assertEquals(listOf<NavKey>(Destination.Home, Destination.History), stack)
  }
}
