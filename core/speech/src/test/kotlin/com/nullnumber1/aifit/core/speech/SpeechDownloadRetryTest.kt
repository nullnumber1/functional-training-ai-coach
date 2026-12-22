package com.nullnumber1.aifit.core.speech

import android.app.job.JobScheduler
import android.content.Context
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * A retry tap replaces only the job waiting for a network-failure backoff, never a live attempt.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadRetryTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val scheduler: JobScheduler =
    checkNotNull(context.getSystemService(JobScheduler::class.java))
  private val service: SpeechDownloadJobService =
    Robolectric.buildService(SpeechDownloadJobService::class.java).create().get()
  private val scope = CoroutineScope(Dispatchers.Unconfined)

  @BeforeTest
  fun setUp() {
    SpeechDownloads.resetForTests()
    SpeechDownloads.install(context)
  }

  @AfterTest fun tearDown() = SpeechDownloads.resetForTests()

  @Test
  fun `a start after a network failure replaces the backoff job`() {
    val models = FakeModels(SpeechModelState.NotInstalled(5_000L))
    SpeechDownloads.start(models, scope)
    val waiting = checkNotNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
    models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Network, 1_234L)

    SpeechDownloads.start(models, scope)

    val retried = checkNotNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
    assertEquals(1, scheduler.allPendingJobs.size)
    assertNotSame(waiting, retried)
    assertTrue(retried.isUserInitiated)
    val network = assertNotNull(retried.requiredNetwork)
    assertTrue(network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
    assertEquals(1_234L, retried.estimatedNetworkDownloadBytes)
  }

  @Test
  fun `a start while the job service runs keeps the attempt and clears it on completion`() =
    runTest {
      val models = FakeModels(SpeechModelState.Failed(SpeechModelFailure.Network, 700L))
      val gate = CompletableDeferred<Unit>()
      models.onDownload = { gate.await() }
      var reschedule: Boolean? = null
      val run =
        service.runDownload(models, this, notify = { _, _ -> }, finish = { reschedule = it })
      advanceUntilIdle()
      assertEquals(1, models.downloads)

      SpeechDownloads.start(models, scope)

      assertTrue(scheduler.allPendingJobs.isEmpty())
      assertFalse(models.cancelled)
      gate.complete(Unit)
      advanceUntilIdle()
      run.join()
      assertEquals(true, reschedule)
      models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Network, 600L)

      SpeechDownloads.start(models, scope)

      val retried = checkNotNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
      assertEquals(1, scheduler.allPendingJobs.size)
      assertEquals(600L, retried.estimatedNetworkDownloadBytes)
    }

  @Test
  fun `a pending job is kept unless the failure was a network failure`() {
    val models = FakeModels(SpeechModelState.NotInstalled(100L))
    SpeechDownloads.start(models, scope)
    val first = checkNotNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))

    SpeechDownloads.start(models, scope)
    assertSame(first, scheduler.getPendingJob(SpeechDownloads.JOB_ID))

    models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Checksum, 100L)
    SpeechDownloads.start(models, scope)
    assertSame(first, scheduler.getPendingJob(SpeechDownloads.JOB_ID))

    models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Storage, 100L)
    SpeechDownloads.start(models, scope)
    assertSame(first, scheduler.getPendingJob(SpeechDownloads.JOB_ID))

    scheduler.cancel(SpeechDownloads.JOB_ID)
    models.mutable.value = SpeechModelState.Ready(100L)
    SpeechDownloads.start(models, scope)
    assertTrue(scheduler.allPendingJobs.isEmpty())
    assertEquals(0, models.downloads)
  }

  private class FakeModels(initial: SpeechModelState) : SpeechModelManager {
    val mutable = MutableStateFlow(initial)
    override val state: StateFlow<SpeechModelState> = mutable
    var onDownload: suspend () -> Unit = {}
    var downloads = 0
      private set

    var cancelled = false
      private set

    override suspend fun download() {
      downloads++
      try {
        onDownload()
      } catch (cancelled: CancellationException) {
        this.cancelled = true
        throw cancelled
      }
    }

    override suspend fun delete() = Unit
  }
}
