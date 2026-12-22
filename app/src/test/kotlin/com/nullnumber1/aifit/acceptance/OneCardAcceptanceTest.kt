package com.nullnumber1.aifit.acceptance

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.AppNavHost
import com.nullnumber1.aifit.WidgetUpdater
import com.nullnumber1.aifit.addIfNotTop
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val CARD_WAIT_MS = 20_000L
private const val CARD_QUERY = "squat"
private const val CARD_SCROLLED_TO = 9

/**
 * Acceptance tests of #723 in the real navigation of the app: rows tapped together open one card.
 * The taps are sent in one task of the main thread, before the first of them can change the screen.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OneCardAcceptanceTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val app = ApplicationProvider.getApplicationContext<Application>() as AifitApp
  private val restoration by lazy { StateRestorationTester(compose) }
  private lateinit var stack: NavBackStack<NavKey>

  @Before
  fun setUp() {
    app.widgetUpdaterOverride = WidgetUpdater {}
  }

  @Test
  fun `two different exercises tapped together open the first one`() =
    assertFirstTapWins(Destination.Catalog, 0, 1)

  @Test
  fun `three exercises tapped together open the first one`() =
    assertFirstTapWins(Destination.Catalog, 2, 0, 1)

  @Test
  fun `one exercise tapped twice opens one card`() = assertFirstTapWins(Destination.Catalog, 1, 1)

  @Test
  fun `two different workouts of History tapped together open the first one`() {
    storeWorkouts()

    assertFirstTapWins(Destination.History, 0, 1)
  }

  @Test
  fun `one workout of History tapped twice opens one card`() {
    storeWorkouts()

    assertFirstTapWins(Destination.History, 1, 1)
  }

  @Test
  fun `after Back another exercise opens its own card`() {
    open(Destination.Home, Destination.Catalog)
    awaitRows()
    tapTogether(0, 1)

    assertNotEquals(cardOf(0), cardOf(1))
  }

  @Test
  fun `after Back another workout of History opens its own card`() {
    storeWorkouts()
    open(Destination.Home, Destination.History)
    awaitRows()
    tapTogether(0, 1)

    assertNotEquals(cardOf(0), cardOf(1))
  }

  @Test
  fun `one Back after two taps returns to the same place of the found exercises`() {
    open(Destination.Home, Destination.Catalog)
    awaitRows()
    val everything = rowTexts()
    compose.onNode(hasSetTextAction()).performTextReplacement(CARD_QUERY)
    compose.waitUntil(CARD_WAIT_MS) { rowTexts().let { it.size > 2 && it != everything } }
    compose.onNode(hasScrollToIndexAction()).performScrollToIndex(CARD_SCROLLED_TO)
    compose.waitForIdle()
    val place = listPlace()
    assertTrue(place > 0f, "setup: the list is scrolled")

    tapTogether(0, 1)
    back()

    assertEquals(listOf<NavKey>(Destination.Home, Destination.Catalog), stack.toList())
    awaitRows()
    compose.onNode(hasSetTextAction()).assertTextContains(CARD_QUERY)
    assertEquals(place, listPlace(), "the scroll position of the list")
  }

  @Test
  fun `a back stack restored after two taps has one card`() {
    open(Destination.Home, Destination.Catalog)
    awaitRows()
    val first = cardOf(0)
    back()
    awaitRows()
    tapTogether(0, 1)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(listOf(Destination.Home, Destination.Catalog, first), stack.toList())
  }

  @Test
  fun `a saved stack with two cards still opens and leads back to the list`() {
    val saved =
      arrayOf<NavKey>(
        Destination.Home,
        Destination.Catalog,
        Destination.ExerciseDetail("Barbell_Squat"),
        Destination.ExerciseDetail("Air_Bike"),
      )
    open(*saved)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    assertEquals(saved.toList(), stack.toList())
    repeat(2) { back() }

    assertEquals(listOf<NavKey>(Destination.Home, Destination.Catalog), stack.toList())
    awaitRows()
  }

  @Test
  fun `screens that follow each other open as before`() {
    val flow =
      listOf<NavKey>(
        Destination.Checkin,
        Destination.WorkoutPreview("synthetic-workout"),
        Destination.WorkoutRun("synthetic-workout"),
        Destination.HistoryDetail("synthetic-workout"),
        Destination.ExerciseDetail("Barbell_Squat"),
      )
    val opened = mutableListOf<NavKey>(Destination.Home)

    flow.forEach { addIfNotTop(opened, it) }

    assertEquals(listOf<NavKey>(Destination.Home) + flow, opened)
  }

  /** The card that [rows] open together is the one that the first of them opens alone. */
  private fun assertFirstTapWins(list: Destination, vararg rows: Int) {
    open(Destination.Home, list)
    awaitRows()
    val expected = cardOf(rows.first())
    back()
    awaitRows()

    tapTogether(*rows)

    assertEquals(listOf(Destination.Home, list, expected), stack.toList())
    back()
    assertEquals(listOf<NavKey>(Destination.Home, list), stack.toList())
  }

  /** Goes back to the list, if a card is open, and opens [row] alone. */
  private fun cardOf(row: Int): NavKey {
    if (stack.size > 2) {
      back()
      awaitRows()
    }
    assertEquals(2, stack.size, "one Back leaves the list on top: ${stack.toList()}")
    tapTogether(row)
    assertEquals(3, stack.size, "one tap opens one card: ${stack.toList()}")
    val card = stack.last()
    if (stack[1] == Destination.Catalog) assertIs<Destination.ExerciseDetail>(card)
    else assertIs<Destination.HistoryDetail>(card)
    return card
  }

  private fun open(vararg screens: NavKey) {
    restoration.setContent {
      stack = rememberNavBackStack(*screens)
      AppTheme { AppNavHost(stack) }
    }
    compose.waitForIdle()
  }

  private fun tapTogether(vararg rows: Int) {
    val shown = rowNodes()
    val taps = rows.map { checkNotNull(shown[it].config[SemanticsActions.OnClick].action) }
    val sent = compose.runOnUiThread { taps.map { it() } }
    assertTrue(sent.all { it }, "setup: the rows take the taps")
    compose.waitUntil(CARD_WAIT_MS) { stack.size > 2 }
    compose.waitForIdle()
  }

  private fun back() {
    compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()
  }

  /** At least three exercises or two workouts; both lists are read in the background. */
  private fun awaitRows() {
    val needed = if (stack.last() == Destination.History) 2 else 3
    compose.waitUntil(CARD_WAIT_MS) { rowNodes().size >= needed }
    compose.waitForIdle()
  }

  /** The tappable rows of the only list on the screen, from top to bottom. */
  private fun rowNodes(): List<SemanticsNode> =
    compose
      .onAllNodes(hasClickAction() and hasAnyAncestor(hasScrollToIndexAction()))
      .fetchSemanticsNodes()
      .sortedBy { it.positionInRoot.y }

  private fun rowTexts(): List<String> =
    rowNodes().map {
      it.config[SemanticsProperties.Text].joinToString()
    }

  private fun listPlace(): Float =
    compose
      .onNode(hasScrollToIndexAction())
      .fetchSemanticsNode()
      .config[SemanticsProperties.VerticalScrollAxisRange]
      .value()

  private fun storeWorkouts() = runBlocking {
    listOf(RULE_FIRST, RULE_SECOND).forEachIndexed { index, title ->
      val id = app.graph.workouts.generateForRule(title, minute = index)
      app.graph.workouts.start(id)
      app.graph.workouts.finishForRule(id)
    }
  }
}
