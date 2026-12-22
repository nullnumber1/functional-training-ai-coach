package com.nullnumber1.aifit.core.speech.acceptance

import android.app.job.JobScheduler
import android.content.Context
import android.net.NetworkCapabilities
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
import io.ktor.http.HttpHeaders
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
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #725 for the download controller. A start after `Failed(Network)` replaces
 * the job that waits for its backoff with a new one; a start while an attempt is already running
 * never interrupts it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadRetryAcceptanceTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val scheduler: JobScheduler =
    checkNotNull(context.getSystemService(JobScheduler::class.java))
  private val service: SpeechDownloadJobService =
    Robolectric.buildService(SpeechDownloadJobService::class.java).create().get()

  @BeforeTest
  fun setUp() {
    SpeechDownloads.resetForTests()
    SpeechDownloads.install(context)
  }

  @AfterTest fun tearDown() = SpeechDownloads.resetForTests()

  // Acceptance criterion 1.
  @Test
  fun `a start after a network failure replaces the waiting job`() = runTest {
    val models = FakeModels(SpeechModelState.NotInstalled(5_000L))
    SpeechDownloads.start(models, this)
    val waiting = scheduler.onlyJob()

    models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Network, 1_234L)
    var retry: Boolean? = null
    service.runDownload(models, this, notify = { _, _ -> }, finish = { retry = it }).join()
    assertEquals(true, retry, "the platform must be asked to retry a network failure")
    assertSame(waiting, scheduler.onlyJob(), "the platform keeps the failed job for its backoff")

    SpeechDownloads.start(models, this)

    val retried = scheduler.onlyJob()
    assertNotSame(waiting, retried, "the retry tap was ignored: the waiting job stayed")
    assertTrue(retried.isUserInitiated)
    val network = assertNotNull(retried.requiredNetwork)
    assertTrue(network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
    assertEquals(1_234L, retried.estimatedNetworkDownloadBytes)
    assertEquals(0L, retried.estimatedNetworkUploadBytes)
  }

  // Acceptance criterion 2, the downloading attempt.
  @Test
  fun `a start during a running download keeps the attempt`() = runTest {
    val models = FakeModels(SpeechModelState.NotInstalled(1_000L))
    val gate = CompletableDeferred<Unit>()
    models.onDownload = {
      models.mutable.value = SpeechModelState.Downloading(100L, 1_000L)
      gate.await()
      models.mutable.value = SpeechModelState.Ready(1_000L)
    }
    var finished: Boolean? = null
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = { finished = it })
    advanceUntilIdle()
    assertEquals(1, models.downloads)

    SpeechDownloads.start(models, this)

    assertTrue(scheduler.allPendingJobs.isEmpty(), "${scheduler.allPendingJobs}")
    assertEquals(1, models.downloads, "a second attempt was launched")
    assertFalse(models.cancelled, "the running attempt was cancelled")
    gate.complete(Unit)
    advanceUntilIdle()
    run.join()
    assertEquals(false, finished)
    assertIs<SpeechModelState.Ready>(models.state.value)
  }

  // Acceptance criterion 2, the installing attempt.
  @Test
  fun `a start during installing keeps the attempt`() = runTest {
    val models = FakeModels(SpeechModelState.NotInstalled(1_000L))
    val gate = CompletableDeferred<Unit>()
    models.onDownload = {
      models.mutable.value = SpeechModelState.Installing
      gate.await()
      models.mutable.value = SpeechModelState.Ready(1_000L)
    }
    var finished: Boolean? = null
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = { finished = it })
    advanceUntilIdle()
    assertEquals(SpeechModelState.Installing, models.state.value)

    SpeechDownloads.start(models, this)

    assertTrue(scheduler.allPendingJobs.isEmpty(), "${scheduler.allPendingJobs}")
    assertEquals(1, models.downloads, "a second attempt was launched")
    assertFalse(models.cancelled, "the running attempt was cancelled")
    gate.complete(Unit)
    advanceUntilIdle()
    run.join()
    assertEquals(false, finished)
    assertIs<SpeechModelState.Ready>(models.state.value)
  }

  // Acceptance criterion 2, the window before the first progress of a retry.
  @Test
  fun `a start before the first progress of a retry keeps the attempt`() = runTest {
    val failed = SpeechModelState.Failed(SpeechModelFailure.Network, 700L)
    val models = FakeModels(failed)
    val gate = CompletableDeferred<Unit>()
    models.onDownload = { gate.await() }
    var finished: Boolean? = null
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = { finished = it })
    advanceUntilIdle()
    assertEquals(failed, models.state.value)
    assertEquals(1, models.downloads)

    SpeechDownloads.start(models, this)

    assertTrue(scheduler.allPendingJobs.isEmpty(), "${scheduler.allPendingJobs}")
    assertEquals(1, models.downloads, "a second attempt was launched")
    assertFalse(models.cancelled, "the running attempt was cancelled")
    gate.complete(Unit)
    advanceUntilIdle()
    run.join()
    assertEquals(true, finished)
  }

  // Acceptance criterion 3.
  @Test
  fun `a start in not installed with a pending job keeps that job`() {
    val models = FakeModels(SpeechModelState.NotInstalled(100L))
    SpeechDownloads.start(models, testScope())
    val first = scheduler.onlyJob()

    SpeechDownloads.start(models, testScope())

    assertSame(first, scheduler.onlyJob())
    assertEquals(0, models.downloads)
  }

  // Acceptance criterion 4.
  @Test
  fun `a start with the model ready schedules nothing`() {
    val models = FakeModels(SpeechModelState.Ready(100L))

    SpeechDownloads.start(models, testScope())

    assertTrue(scheduler.allPendingJobs.isEmpty())
    assertEquals(0, models.downloads)
  }

  // Acceptance criterion 5.
  @Test
  fun `a start after a checksum failure schedules one job`() =
    assertScheduledAfterFailure(SpeechModelFailure.Checksum)

  // Acceptance criterion 5.
  @Test
  fun `a start after a storage failure schedules one job`() =
    assertScheduledAfterFailure(SpeechModelFailure.Storage)

  // Acceptance criterion 6.
  @Test
  fun `a retry after a network failure continues from the partial files`() = runTest {
    val filesDir = Files.createTempDirectory("speech-acceptance").toFile()
    try {
      val files = mapOf(FIRST_FILE to ByteArray(4_096) { 1 }, SECOND_FILE to ByteArray(2_048) { 2 })
      val keptBytes = 512
      val temporary = File(File(filesDir, "speech"), "$SYNTHETIC_MODEL.tmp")
      assertTrue(temporary.mkdirs())
      File(temporary, "$SECOND_FILE.part")
        .writeBytes(files.getValue(SECOND_FILE).copyOfRange(0, keptBytes))

      val requested = mutableListOf<String>()
      val ranges = mutableListOf<String>()
      var offline = true
      val engine = MockEngine { request ->
        val name = request.url.toString().substringAfterLast('/')
        requested += name
        ranges += request.headers[HttpHeaders.Range].orEmpty()
        if (offline && name == SECOND_FILE) throw IOException("synthetic: no connection")
        val bytes = files.getValue(name)
        val offset =
          request.headers[HttpHeaders.Range]
            ?.substringAfter("bytes=")
            ?.substringBefore('-')
            ?.toInt() ?: 0
        if (offset > 0) {
          respond(bytes.copyOfRange(offset, bytes.size), HttpStatusCode.PartialContent)
        } else {
          respond(bytes, HttpStatusCode.OK)
        }
      }
      val models = manager(filesDir, files, engine)

      SpeechDownloads.start(models, this)
      models.download()
      val failed = assertIs<SpeechModelState.Failed>(models.state.value)
      assertEquals(SpeechModelFailure.Network, failed.reason)
      val partial = File(temporary, "$SECOND_FILE.part")
      assertEquals(keptBytes.toLong(), partial.length())
      assertTrue(File(temporary, FIRST_FILE).isFile)

      SpeechDownloads.start(models, this)

      assertEquals(keptBytes.toLong(), partial.length(), "the start deleted the partial file")
      assertTrue(File(temporary, FIRST_FILE).isFile, "the start deleted the verified file")

      offline = false
      requested.clear()
      ranges.clear()
      models.download()

      assertIs<SpeechModelState.Ready>(models.state.value)
      assertEquals(listOf(SECOND_FILE), requested)
      assertEquals(listOf("bytes=$keptBytes-"), ranges)
    } finally {
      filesDir.deleteRecursively()
    }
  }

  private fun assertScheduledAfterFailure(reason: SpeechModelFailure) {
    val models = FakeModels(SpeechModelState.Failed(reason, 321L))

    SpeechDownloads.start(models, testScope())

    val job = scheduler.onlyJob()
    assertTrue(job.isUserInitiated)
    assertEquals(321L, job.estimatedNetworkDownloadBytes)
  }

  private fun TestScope.manager(
    filesDir: File,
    files: Map<String, ByteArray>,
    engine: MockEngine,
  ): SpeechModelManager {
    val model =
      SpeechModel(
        id = SYNTHETIC_MODEL,
        baseUrl = BASE_URL,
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
}
