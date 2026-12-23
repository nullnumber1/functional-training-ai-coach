package com.nullnumber1.aifit.core.speech.acceptance

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.speech.DownloadingSpeechModelManager
import com.nullnumber1.aifit.core.speech.FreeSpace
import com.nullnumber1.aifit.core.speech.SpeechDownloadJobService
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelFile
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * Acceptance tests of #624 for the attempts themselves: the real download manager with a synthetic
 * two-file model and a synthetic server, started by the platform job.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadAttemptAcceptanceTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val scheduler = checkNotNull(context.getSystemService(JobScheduler::class.java))
  private val service: SpeechDownloadJobService =
    Robolectric.buildService(SpeechDownloadJobService::class.java).create().get()
  private val files =
    mapOf(FIRST_FILE to ByteArray(4096) { 1 }, SECOND_FILE to ByteArray(2048) { 2 })
  private val requested = mutableListOf<String>()
  private lateinit var filesDir: File
  private var online = true
  private var secondFileGate: CompletableDeferred<Unit>? = null

  @BeforeTest
  fun setUp() {
    filesDir = Files.createTempDirectory("speech-acceptance").toFile()
    SpeechDownloads.resetForTests()
    SpeechDownloads.install(context)
  }

  @AfterTest
  fun tearDown() {
    SpeechDownloads.resetForTests()
    filesDir.deleteRecursively()
  }

  @Test
  fun `a tap after a network failure requests a new attempt`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val failedJob = singleJob()
    online = false
    assertEquals(true, runJob(models), "the platform must be asked to retry")
    assertNetworkFailure(models)

    SpeechDownloads.start(models, this)

    assertNotSame(failedJob, singleJob(), "the tap was ignored: the old job still waits")
  }

  @Test
  fun `a tap after a network failure waits instead of showing the failure`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    online = false
    assertEquals(true, runJob(models), "the platform must be asked to retry")
    assertNetworkFailure(models)

    SpeechDownloads.start(models, this)

    assertEquals(1, scheduler.allPendingJobs.size)
    assertWaiting(models)
  }

  @Test
  fun `the attempt after a dropped connection continues from the kept files`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val failedJob = singleJob()
    val gate = CompletableDeferred<Unit>()
    secondFileGate = gate
    var retry: Boolean? = null
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = { retry = it })
    awaitFirstFile(models)
    assertIs<SpeechModelState.Downloading>(models.state.value)

    online = false
    gate.complete(Unit)
    run.join()

    assertEquals(true, retry)
    assertNetworkFailure(models)
    assertEquals(listOf(FIRST_FILE, SECOND_FILE), requested)

    online = true
    requested.clear()
    SpeechDownloads.start(models, this)
    assertNotSame(failedJob, singleJob(), "the tap was ignored: the old job still waits")
    assertEquals(false, runJob(models))

    assertEquals(listOf(SECOND_FILE), requested)
    assertIs<SpeechModelState.Ready>(models.state.value)
  }

  @Test
  fun `a start during a running download does not interrupt it`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val job = singleJob()
    val gate = CompletableDeferred<Unit>()
    secondFileGate = gate
    var retry: Boolean? = null
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = { retry = it })
    awaitFirstFile(models)
    assertIs<SpeechModelState.Downloading>(models.state.value)

    SpeechDownloads.start(models, this)

    assertSame(job, singleJob())
    assertIs<SpeechModelState.Downloading>(models.state.value)
    gate.complete(Unit)
    run.join()
    assertEquals(false, retry)
    assertIs<SpeechModelState.Ready>(models.state.value)
    assertEquals(listOf(FIRST_FILE, SECOND_FILE), requested)
  }

  @Test
  fun `a started job shows progress and then the installed model`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    val gate = CompletableDeferred<Unit>()
    secondFileGate = gate
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = {})
    awaitFirstFile(models)

    assertEquals(SpeechModelState.Downloading(4096L, 6144L), models.state.value)

    gate.complete(Unit)
    run.join()
    assertEquals(SpeechModelState.Ready(6144L), models.state.value)
  }

  @Test
  fun `a scheduled job ends without a download when the model became ready`() = runTest {
    val models = manager()
    SpeechDownloads.start(models, this)
    assertEquals(1, scheduler.allPendingJobs.size)
    models.download()
    assertIs<SpeechModelState.Ready>(models.state.value)
    requested.clear()

    assertFalse(service.onStartJob(jobParameters()))

    assertTrue(requested.isEmpty(), "$requested")
    assertIs<SpeechModelState.Ready>(models.state.value)
  }

  /** Runs the platform job to its end and returns whether it asked to be rescheduled. */
  private suspend fun TestScope.runJob(models: SpeechModelManager): Boolean? {
    var retry: Boolean? = null
    service.runDownload(models, this, notify = { _, _ -> }, finish = { retry = it }).join()
    return retry
  }

  /** The first file is on disk and the second one waits on its gate. */
  private suspend fun awaitFirstFile(models: SpeechModelManager) {
    val progress = SpeechModelState.Downloading(4096L, 6144L)
    assertEquals(progress, models.state.first { it == progress })
  }

  private fun singleJob(): JobInfo {
    val jobs = scheduler.allPendingJobs
    assertEquals(1, jobs.size)
    return jobs.first()
  }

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
    val state = models.state.value
    assertFalse(state::class in known, "the job has not run, but the state is $state")
  }

  private fun assertNetworkFailure(models: SpeechModelManager) {
    val failed = assertIs<SpeechModelState.Failed>(models.state.value)
    assertEquals(SpeechModelFailure.Network, failed.reason)
  }

  private fun TestScope.manager(): SpeechModelManager {
    val engine = MockEngine { request ->
      val name = request.url.toString().substringAfterLast('/')
      requested += name
      if (name == SECOND_FILE) secondFileGate?.await()
      if (!online) throw IOException("synthetic: no connection")
      respond(files.getValue(name), HttpStatusCode.OK)
    }
    val model =
      SpeechModel(
        id = "synthetic-model",
        baseUrl = "https://model.example/files/",
        files =
          files.map { (name, bytes) ->
            SpeechModelFile(name, bytes.size.toLong(), sha256(bytes))
          },
      )
    val space =
      object : FreeSpace {
        override fun usableBytes(dir: File): Long = Long.MAX_VALUE
      }
    return DownloadingSpeechModelManager(
      model,
      filesDir,
      HttpClient(engine),
      StandardTestDispatcher(testScheduler),
      space,
    )
  }

  private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  /** A [JobParameters] cannot be built outside the platform. */
  private fun jobParameters(): JobParameters {
    val constructor = JobParameters::class.java.declaredConstructors.first()
    constructor.isAccessible = true
    val arguments =
      constructor.parameterTypes
        .map { ReflectionHelpers.defaultValueForType(it.name) }
        .toTypedArray()
    return constructor.newInstance(*arguments) as JobParameters
  }

  private companion object {
    const val FIRST_FILE = "first.bin"
    const val SECOND_FILE = "second.bin"
  }
}
