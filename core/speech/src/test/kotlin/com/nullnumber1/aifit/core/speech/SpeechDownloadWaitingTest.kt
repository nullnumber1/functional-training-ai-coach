package com.nullnumber1.aifit.core.speech

import android.app.job.JobScheduler
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

private const val MODEL_BYTES = 1_000L

/** The wait for a connection as the real manager and the platform job publish it. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadWaitingTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val scheduler: JobScheduler =
    checkNotNull(context.getSystemService(JobScheduler::class.java))
  private val service: SpeechDownloadJobService =
    Robolectric.buildService(SpeechDownloadJobService::class.java).create().get()
  private val waiting = SpeechModelState.WaitingForConnection(MODEL_BYTES)
  private lateinit var filesDir: File

  @BeforeTest
  fun setUp() {
    filesDir = Files.createTempDirectory("speech-waiting").toFile()
    SpeechDownloads.resetForTests()
    SpeechDownloads.install(context)
  }

  @AfterTest
  fun tearDown() {
    SpeechDownloads.resetForTests()
    filesDir.deleteRecursively()
  }

  @Test
  fun `an attempt that the platform stops and keeps waits again`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val run = runningAttempt(models)

    // The platform keeps the job and stops the attempt, as after a lost connection.
    run.cancel()
    run.join()

    assertEquals(waiting, models.state.value)
  }

  @Test
  fun `cancel of a running attempt ends in not installed`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val run = runningAttempt(models)

    SpeechDownloads.cancel(models)
    run.join()

    assertEquals(0, scheduler.allPendingJobs.size)
    assertEquals(SpeechModelState.NotInstalled(MODEL_BYTES), models.state.value)
  }

  @Test
  fun `a start right after the cancel of a running attempt is not ignored`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val run = runningAttempt(models)

    SpeechDownloads.cancel(models)
    SpeechDownloads.start(models, this)
    run.join()

    assertEquals(1, scheduler.allPendingJobs.size)
    assertEquals(waiting, models.state.value)
  }

  @Test
  fun `a new process waits only while the scheduler holds the job`() = runTest {
    SpeechDownloads.start(manager(), this)

    val restarted = manager()
    SpeechDownloads.restore(context, restarted)
    assertEquals(waiting, restarted.state.value)

    scheduler.cancelAll()
    val withoutJob = manager()
    SpeechDownloads.restore(context, withoutJob)
    assertIs<SpeechModelState.NotInstalled>(withoutJob.state.value)
  }

  @Test
  fun `a running download never turns into waiting`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val run = runningAttempt(models)

    models.waitForConnection()
    models.stopWaiting()

    assertIs<SpeechModelState.Downloading>(models.state.value)
    SpeechDownloads.cancel(models)
    run.join()
  }

  /** The platform job runs, and its only request never gets an answer. */
  private suspend fun TestScope.runningAttempt(models: SpeechModelManager): Job {
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = {})
    models.state.first { it is SpeechModelState.Downloading }
    return run
  }

  private fun TestScope.manager(): SpeechModelManager {
    val engine = MockEngine {
      CompletableDeferred<Unit>().await()
      respond("unused", HttpStatusCode.OK)
    }
    return DownloadingSpeechModelManager(
      SpeechModel(
        id = "synthetic-model",
        baseUrl = "https://model.example/files/",
        files = listOf(SpeechModelFile("a.bin", MODEL_BYTES, "unused")),
      ),
      filesDir,
      HttpClient(engine),
      StandardTestDispatcher(testScheduler),
      object : FreeSpace {
        override fun usableBytes(dir: File): Long = Long.MAX_VALUE
      },
    )
  }
}
