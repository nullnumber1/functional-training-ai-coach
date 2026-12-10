package com.nullnumber1.aifit

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.di.SETTINGS_DATASTORE
import dev.zacsweers.metro.createGraphFactory
import java.io.File
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The app graph builds at runtime: Metro checks the bindings at compile time, this test checks the
 * providers themselves (Room builder, DataStore file, bundled catalog assets, scopes).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppGraphTest {
  private val application: Application = ApplicationProvider.getApplicationContext()

  @Test
  fun `graph provides every entry point with app-scoped state and fresh use cases`() = runTest {
    val graph = createGraphFactory<AppGraph.Factory>().create(application)

    assertSame(graph.workouts, graph.workouts)
    assertSame(graph.settings, graph.settings)
    assertSame(graph.catalog, graph.catalog)
    assertSame(graph.backup, graph.backup)
    assertSame(graph.applicationScope, graph.applicationScope)
    assertSame(graph.speechModels, graph.speechModels)
    assertSame(graph.dictation, graph.dictation)
    assertNotSame(graph.workoutGenerator, graph.workoutGenerator)
    listOf(
        graph.equipment,
        graph.profile,
        graph.coachJournal,
        graph.newExerciseConfirmer,
        graph.workoutReworker,
        graph.coachJournalUpdater,
        graph.connectionChecker,
        graph.chatClients,
        graph.documentIo,
      )
      .forEach { checkNotNull(it) }

    assertTrue(graph.catalog.all().isNotEmpty(), "bundled catalog assets must load through Room")

    graph.settings.setOnboardingCompleted()
    assertTrue(graph.settings.onboardingCompleted.first())
    val settingsFile = File(application.filesDir, "datastore/$SETTINGS_DATASTORE.preferences_pb")
    assertTrue(settingsFile.exists(), "settings must live where the backup rules include them")
  }
}
