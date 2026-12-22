package com.nullnumber1.aifit.widget.acceptance

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.widget.WidgetStateMapper
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.time.Instant
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val STORED_RUN = "Run"
private const val RUSSIAN_RUN = "Бег"
private const val COACH_RUN = "Лёгкий кросс у реки"

/** Acceptance tests of #634: the title of an unfinished free run in a pinned widget. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru", application = LiveWidgetApp::class)
class FreeRunTitleWidgetAcceptanceTest {
  private val app: LiveWidgetApp
    get() = ApplicationProvider.getApplicationContext()

  private var openHost: LiveWidgetHost? = null

  @AfterTest
  fun closeHost() {
    openHost?.close()
  }

  @Test
  fun `the widget shows the localized title of a free run`() {
    val host = hostWith(STORED_RUN, action = "Продолжить")

    host.assertShows(RUSSIAN_RUN)
    assertFalse(STORED_RUN in host.texts(), "neutral title: ${host.texts()}")
  }

  @Test
  @Config(qualifiers = "en")
  fun `the title of a free run follows the language after a refresh`() {
    val host = hostWith(STORED_RUN, action = "Continue")
    host.assertShows(STORED_RUN)

    RuntimeEnvironment.setQualifiers("+ru")
    host.update()

    host.assertShows("Продолжить")
    host.assertShows(RUSSIAN_RUN)
    assertFalse(STORED_RUN in host.texts(), "old title: ${host.texts()}")
  }

  @Test
  fun `the widget keeps the title of a run from the coach`() {
    val host = hostWith(COACH_RUN, action = "Продолжить")

    host.assertShows(COACH_RUN)
    assertFalse(RUSSIAN_RUN in host.texts(), "replaced title: ${host.texts()}")
  }

  private fun hostWith(title: String, action: String): LiveWidgetHost {
    val today = LocalDate.of(2026, 12, 11)
    app.store(WidgetStateMapper.map(unfinishedRun(title), null, today, ZoneId.of("UTC")))
    return LiveWidgetHost(app, DpSize(360.dp, 217.dp)).also {
      openHost = it
      it.start(action)
    }
  }

  private fun unfinishedRun(title: String) =
    WorkoutRecord(
      id = "synthetic-free-run",
      createdAt = Instant.parse("2026-12-11T10:00:00Z"),
      status = WorkoutStatus.InProgress,
      checkin = null,
      plan =
        WorkoutPlan(
          title = title,
          rationale = "",
          estimatedMinutes = 60,
          blocks =
            listOf(
              Block(
                kind = BlockKind.Metcon,
                format = BlockFormat.ForTime,
                timer = TimerSpec(null, null, null, null, null, null),
                items =
                  listOf(Item("outdoor_run", null, 1, null, null, null, null, null, null, null)),
                note = null,
              ),
            ),
        ),
      promptVersion = 0,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = null,
      completedAt = null,
    )
}
