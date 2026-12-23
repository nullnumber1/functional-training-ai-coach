package com.nullnumber1.aifit.core.speech.acceptance

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.speech.SpeechDownloadJobService
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** Acceptance tests of #725 for the break scenarios of a retry tap after a network failure. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadRetryBreakAcceptanceTest {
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

  // Break scenario 1: back and return, the start comes from another screen.
  @Test
  fun `a start from another screen replaces the waiting job`() = runTest {
    val models = FakeModels(SpeechModelState.NotInstalled(5_000L))
    SpeechDownloads.start(models, this)
    val waiting = scheduler.onlyJob()
    models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Network, 900L)

    val otherScreen = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
    SpeechDownloads.start(models, otherScreen)

    val retried = scheduler.onlyJob()
    assertNotSame(waiting, retried, "the retry tap from another screen was ignored")
    assertEquals(900L, retried.estimatedNetworkDownloadBytes)
  }

  // Break scenario 2: process death during the backoff.
  @Test
  fun `a start after process death keeps the pending job and the job finds the manager`() =
    runTest {
      val survivor =
        JobInfo.Builder(
            SpeechDownloads.JOB_ID,
            ComponentName(context, SpeechDownloadJobService::class.java),
          )
          .setUserInitiated(true)
          .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
          .build()
      scheduler.schedule(survivor)
      // A new process: no manager is bound, only the platform job survives.
      assertNull(SpeechDownloads.models(context))

      val models = FakeModels(SpeechModelState.NotInstalled(100L))
      models.onDownload = { models.mutable.value = SpeechModelState.Ready(100L) }
      SpeechDownloads.start(models, this)

      assertEquals(1, scheduler.allPendingJobs.size)
      assertSame(survivor, scheduler.getPendingJob(SpeechDownloads.JOB_ID))
      assertSame(models, SpeechDownloads.models(context))

      service
        .runDownload(
          checkNotNull(SpeechDownloads.models(context)),
          this,
          notify = { _, _ -> },
          finish = {},
        )
        .join()

      assertEquals(1, models.downloads)
      assertIs<SpeechModelState.Ready>(models.state.value)
    }

  // Break scenario 3: the retry fails again without a network.
  @Test
  fun `a second network failure is replaced by the next start`() = runTest {
    val models = FakeModels(SpeechModelState.Failed(SpeechModelFailure.Network, 800L))
    SpeechDownloads.start(models, this)
    val first = scheduler.onlyJob()
    models.onDownload = {
      models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Network, 600L)
    }
    var retry: Boolean? = null
    service.runDownload(models, this, notify = { _, _ -> }, finish = { retry = it }).join()
    assertEquals(true, retry)
    assertSame(first, scheduler.onlyJob(), "the platform keeps the failed job for its backoff")

    SpeechDownloads.start(models, this)

    val second = scheduler.onlyJob()
    assertNotSame(first, second, "the next retry tap was ignored")
    assertEquals(600L, second.estimatedNetworkDownloadBytes)
  }

  // Break scenario 4: a double tap, and the second tap while the retry runs.
  @Test
  fun `two starts after a network failure leave one job and do not stop a running one`() = runTest {
    val models = FakeModels(SpeechModelState.NotInstalled(1_000L))
    SpeechDownloads.start(models, this)
    val waiting = scheduler.onlyJob()
    models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Network, 400L)

    SpeechDownloads.start(models, this)
    SpeechDownloads.start(models, this)

    val retried = scheduler.onlyJob()
    assertNotSame(waiting, retried, "the first tap was ignored")
    assertEquals(400L, retried.estimatedNetworkDownloadBytes)

    // The platform takes the retried job and runs it; the state is still Failed until progress.
    scheduler.cancel(SpeechDownloads.JOB_ID)
    val gate = CompletableDeferred<Unit>()
    models.onDownload = { gate.await() }
    var finished: Boolean? = null
    val run = service.runDownload(models, this, notify = { _, _ -> }, finish = { finished = it })
    advanceUntilIdle()

    SpeechDownloads.start(models, this)

    assertTrue(scheduler.allPendingJobs.isEmpty(), "${scheduler.allPendingJobs}")
    assertEquals(1, models.downloads, "the running retry was replaced")
    assertFalse(models.cancelled, "the running retry was stopped")
    gate.complete(Unit)
    advanceUntilIdle()
    run.join()
    assertEquals(true, finished)
  }

  // Break scenario 5: Cancel after the retry.
  @Test
  fun `cancel after the retry removes the new job`() {
    val models = FakeModels(SpeechModelState.NotInstalled(1_000L))
    SpeechDownloads.start(models, testScope())
    val waiting = scheduler.onlyJob()
    models.mutable.value = SpeechModelState.Failed(SpeechModelFailure.Network, 250L)

    SpeechDownloads.start(models, testScope())
    val retried = scheduler.onlyJob()
    assertNotSame(waiting, retried, "the retry tap was ignored")

    SpeechDownloads.cancel(models)

    assertNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
    assertEquals(0, models.downloads)
  }
}
