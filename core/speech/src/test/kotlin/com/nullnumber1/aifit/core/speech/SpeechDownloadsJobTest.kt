package com.nullnumber1.aifit.core.speech

import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The controller turns a start into one platform user-initiated data transfer job. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadsJobTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val scheduler: JobScheduler =
    checkNotNull(context.getSystemService(JobScheduler::class.java))
  private val scope = CoroutineScope(Dispatchers.Unconfined)

  @BeforeTest
  fun setUp() {
    SpeechDownloads.resetForTests()
    SpeechDownloads.install(context)
  }

  @AfterTest fun tearDown() = SpeechDownloads.resetForTests()

  @Test
  fun `start schedules exactly one user initiated job with the network constraint`() {
    val models = IdleModels(SpeechModelState.NotInstalled(1234L))

    SpeechDownloads.start(models, scope)

    val job = assertNotNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
    assertEquals(1, scheduler.allPendingJobs.size)
    assertEquals(ComponentName(context, SpeechDownloadJobService::class.java), job.service)
    assertTrue(job.isUserInitiated)
    val network = assertNotNull(job.requiredNetwork)
    assertTrue(network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
    assertFalse(network.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
    assertEquals(1234L, job.estimatedNetworkDownloadBytes)
    assertEquals(0L, job.estimatedNetworkUploadBytes)
    assertEquals(0, models.downloads)
  }

  @Test
  fun `the network estimate counts the remaining bytes`() {
    val models = IdleModels(SpeechModelState.Downloading(400L, 1000L))

    SpeechDownloads.start(models, scope)

    val job = assertNotNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
    assertEquals(600L, job.estimatedNetworkDownloadBytes)
    assertEquals(0L, job.estimatedNetworkUploadBytes)
  }

  @Test
  fun `a second start while the first is pending does not add a job`() {
    val models = IdleModels(SpeechModelState.NotInstalled(10L))
    SpeechDownloads.start(models, scope)
    val first = scheduler.getPendingJob(SpeechDownloads.JOB_ID)

    SpeechDownloads.start(models, scope)

    assertEquals(1, scheduler.allPendingJobs.size)
    assertSame(first, scheduler.getPendingJob(SpeechDownloads.JOB_ID))
    assertEquals(0, models.downloads)
  }

  @Test
  fun `cancel removes the job`() {
    val models = IdleModels(SpeechModelState.NotInstalled(10L))
    SpeechDownloads.start(models, scope)

    SpeechDownloads.cancel(models)

    assertNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
  }

  @Test
  fun `a download started on one screen is cancelled from another`() {
    // Screens share the one manager instance; cancel takes only that instance.
    val models = IdleModels(SpeechModelState.NotInstalled(10L))
    SpeechDownloads.start(models, scope)

    SpeechDownloads.cancel(models)

    assertTrue(scheduler.allPendingJobs.isEmpty())
  }

  @Test
  fun `the notification cancel action removes the job`() {
    val models = IdleModels(SpeechModelState.NotInstalled(10L))
    SpeechDownloads.start(models, scope)

    SpeechDownloadCancelReceiver()
      .onReceive(
        context,
        Intent(context, SpeechDownloadCancelReceiver::class.java)
          .setAction(SpeechDownloads.CANCEL_ACTION),
      )

    assertNull(scheduler.getPendingJob(SpeechDownloads.JOB_ID))
  }

  private class IdleModels(initial: SpeechModelState) : SpeechModelManager {
    private val mutable = MutableStateFlow(initial)
    override val state: StateFlow<SpeechModelState> = mutable
    var downloads = 0
      private set

    override suspend fun download() {
      downloads++
    }

    override suspend fun delete() = Unit
  }
}
