package com.nullnumber1.aifit.acceptance

import android.Manifest
import android.app.Application
import android.app.job.JobScheduler
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.AppGraph
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingRoute
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsRoute
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import dev.zacsweers.metro.createGraphFactory
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val WAIT_MS = 5_000L

/**
 * Acceptance tests of #624 on the real app graph and the platform scheduler. The test scheduler
 * never runs a job, exactly like a phone without a connection, so no request leaves the test.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SpeechWaitingForConnectionAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val app = ApplicationProvider.getApplicationContext<Application>() as AifitApp
  private val graph = app.graph
  private val scheduler = checkNotNull(app.getSystemService(JobScheduler::class.java))
  private var shown by mutableStateOf(true)

  @Before
  fun setUp() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
  }

  @After
  fun tearDown() {
    SpeechDownloads.cancel(graph.speechModels)
    scheduler.cancelAll()
  }

  @Test
  fun `a start whose job has not run is observable as waiting`() {
    start()

    assertEquals(1, pendingJobs())
    assertWaiting(graph.speechModels)
  }

  @Test
  fun `cancel while waiting removes the job and returns to not installed`() {
    start()
    assertWaiting(graph.speechModels)

    SpeechDownloads.cancel(graph.speechModels)

    assertEquals(0, pendingJobs())
    assertNotInstalled(graph.speechModels)
  }

  @Test
  fun `two starts leave one waiting job`() {
    start()
    start()

    assertEquals(1, pendingJobs())
    assertWaiting(graph.speechModels)
  }

  @Test
  fun `two cancels end in not installed`() {
    start()
    assertWaiting(graph.speechModels)

    SpeechDownloads.cancel(graph.speechModels)
    SpeechDownloads.cancel(graph.speechModels)

    assertEquals(0, pendingJobs())
    assertNotInstalled(graph.speechModels)
  }

  @Test
  fun `cancel followed at once by a start ends in waiting`() {
    start()

    SpeechDownloads.cancel(graph.speechModels)
    start()

    assertEquals(1, pendingJobs())
    assertWaiting(graph.speechModels)
  }

  @Test
  fun `after process death a job that is still scheduled is shown as waiting`() {
    start()

    val restarted = newProcess()

    assertEquals(1, pendingJobs())
    assertWaiting(restarted.speechModels)
  }

  @Test
  fun `after process death without a scheduled job the model is not installed`() {
    start()
    scheduler.cancelAll()

    val restarted = newProcess()

    assertNotInstalled(restarted.speechModels)
  }

  @Test
  fun `an installed model stays ready while an old job is still scheduled`() {
    start()
    installModelFiles()

    val restarted = newProcess()

    assertEquals(1, pendingJobs())
    assertTrue(
      eventually { restarted.speechModels.state.value is SpeechModelState.Ready },
      "${restarted.speechModels.state.value}",
    )
  }

  @Test
  fun `settings shows the waiting text and Cancel after a tap on Download`() {
    showSettings()
    val before = texts()

    tap("Download")

    assertEquals(1, pendingJobs())
    assertWaitingTextAppeared(before)
    assertTrue(eventually { button("Cancel") == 1 }, "Cancel is not shown: ${texts() - before}")
    assertEquals(0, button("Download"))
  }

  @Test
  fun `a tap on Cancel in settings removes the job and offers the download again`() {
    showSettings()
    tap("Download")
    assertTrue(eventually { button("Cancel") == 1 }, "Cancel is not shown while waiting")

    tap("Cancel")

    assertTrue(eventually { button("Download") == 1 }, "Download is not offered again")
    assertEquals(0, button("Cancel"))
    assertEquals(0, pendingJobs())
  }

  @Test
  fun `leaving settings and returning keeps the waiting text and Cancel`() {
    showSettings()
    val before = texts()
    tap("Download")

    compose.runOnIdle { shown = false }
    compose.waitForIdle()
    assertEquals(0, button("Cancel"))
    compose.runOnIdle { shown = true }
    compose.waitForIdle()

    assertWaitingTextAppeared(before)
    assertTrue(eventually { button("Cancel") == 1 }, "Cancel is not shown after the return")
    assertEquals(1, pendingJobs())
  }

  @Test
  fun `deleting the model removes a scheduled job`() {
    val settings = settingsViewModel()
    start()

    settings.onEvent(SettingsEvent.SpeechDelete)
    settings.onEvent(SettingsEvent.SpeechDeleteConfirm)

    assertEquals(0, pendingJobs())
    assertNotInstalled(graph.speechModels)
  }

  @Test
  fun `onboarding shows the waiting text under the seed field`() {
    val onboarding = onboardingViewModel()
    compose.setContent { AppTheme { Surface { OnboardingRoute(onboarding, onDone = {}) } } }
    assertTrue(eventually { !onboarding.state.value.loading }, "onboarding did not load")
    compose.waitForIdle()
    val before = texts()

    compose.runOnIdle { onboarding.downloadModel() }

    assertEquals(1, pendingJobs())
    assertWaitingTextAppeared(before)
  }

  private fun start() = SpeechDownloads.start(graph.speechModels, graph.applicationScope)

  private fun pendingJobs(): Int =
    scheduler.allPendingJobs.count { it.service.className.endsWith("SpeechDownloadJobService") }

  /** A new graph reads the files and the scheduler again, as the next process does. */
  private fun newProcess(): AppGraph = createGraphFactory<AppGraph.Factory>().create(app)

  private fun installModelFiles() {
    val directory = File(File(app.filesDir, "speech"), SpeechModel.GigaAmV4.id)
    assertTrue(directory.mkdirs())
    SpeechModel.GigaAmV4.files.forEach { File(directory, it.name).writeText("synthetic") }
  }

  private fun showSettings() {
    compose.setContent {
      AppTheme {
        // Every visit builds a view model of its own, as the back stack does.
        Surface { if (shown) SettingsRoute(remember { settingsViewModel() }) }
      }
    }
    assertTrue(eventually { button("Download") == 1 }, "the speech row did not load: ${texts()}")
  }

  private fun settingsViewModel() =
    SettingsViewModel(
      settings = graph.settings,
      profile = graph.profile,
      equipment = graph.equipment,
      backup = graph.backup,
      checker = graph.connectionChecker,
      clients = graph.chatClients,
      documents = graph.documentIo,
      clock = graph.clock(),
      zone = graph.zone(),
      speechModels = graph.speechModels,
      appScope = graph.applicationScope,
      speechDownloads = graph.speechDownloads,
      places = graph.places,
      pool = graph.equipmentPool,
      carried = graph.carriedEquipment,
    )

  private fun onboardingViewModel() =
    OnboardingViewModel(
      defaultSeed = "Synthetic seed",
      profile = graph.profile,
      places = graph.places,
      settings = graph.settings,
      equipmentPool = graph.equipmentPool,
      checker = graph.connectionChecker,
      clients = graph.chatClients,
      clock = graph.clock(),
      zone = graph.zone(),
      speechModels = graph.speechModels,
    )

  /** The ticket does not name the new state, so it is recognized as none of the known ones. */
  private fun assertWaiting(models: SpeechModelManager) {
    val known =
      setOf(
        SpeechModelState.NotInstalled::class,
        SpeechModelState.Downloading::class,
        SpeechModelState.Installing::class,
        SpeechModelState.Ready::class,
        SpeechModelState.Failed::class,
      )
    assertTrue(
      eventually { models.state.value::class !in known },
      "expected a waiting state, but was ${models.state.value}",
    )
  }

  private fun assertNotInstalled(models: SpeechModelManager) {
    eventually { models.state.value is SpeechModelState.NotInstalled }
    assertIs<SpeechModelState.NotInstalled>(models.state.value)
  }

  /** The wording is free, but it must be new on the screen and name the connection. */
  private fun assertWaitingTextAppeared(before: Set<String>) {
    assertTrue(
      eventually { (texts() - before).any { it.contains("connection", ignoreCase = true) } },
      "no text about waiting for a connection, new texts: ${texts() - before}",
    )
  }

  private fun texts(): Set<String> =
    compose
      .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
      .fetchSemanticsNodes()
      .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
      .map { it.text }
      .toSet()

  private fun button(text: String): Int =
    compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().size

  private fun tap(text: String) {
    compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
    compose.waitForIdle()
  }

  /** Turns a timeout into `false`, so that a missing state fails on an assertion. */
  private fun eventually(condition: () -> Boolean): Boolean =
    try {
      compose.waitUntil(WAIT_MS) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
      }
      true
    } catch (_: ComposeTimeoutException) {
      false
    }
}
