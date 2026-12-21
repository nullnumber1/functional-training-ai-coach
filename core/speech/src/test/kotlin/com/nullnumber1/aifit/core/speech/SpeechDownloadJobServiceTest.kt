package com.nullnumber1.aifit.core.speech

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** The job reports the manager state to the platform notification and decides the retry. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadJobServiceTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val service: SpeechDownloadJobService =
    Robolectric.buildService(SpeechDownloadJobService::class.java).create().get()

  @BeforeTest fun setUp() = SpeechDownloads.resetForTests()

  @AfterTest fun tearDown() = SpeechDownloads.resetForTests()

  @Test
  fun `downloading updates the notification progress`() = runTest {
    val models = FakeModels(SpeechModelState.Downloading(50L, 100L))
    val shown = mutableListOf<Pair<Notification, Int>>()
    var finished: Boolean? = null

    service.runDownload(
      models,
      this,
      notify = { n, p -> shown += n to p },
      finish = { finished = it },
    )
    advanceUntilIdle()

    val progress =
      shown
        .map { it.first }
        .first { it.extras.getInt(NotificationCompat.EXTRA_PROGRESS_MAX) == 100 }
    assertEquals(50, progress.extras.getInt(NotificationCompat.EXTRA_PROGRESS))
    assertFalse(progress.extras.getBoolean(NotificationCompat.EXTRA_PROGRESS_INDETERMINATE))

    models.outcome.complete(SpeechModelState.Ready(100L))
    advanceUntilIdle()
    assertEquals(false, finished)
  }

  @Test
  fun `installing shows an indeterminate progress`() = runTest {
    val models = FakeModels(SpeechModelState.Installing)
    val shown = mutableListOf<Pair<Notification, Int>>()

    service.runDownload(models, this, notify = { n, p -> shown += n to p }, finish = {})
    advanceUntilIdle()

    val installing =
      shown
        .map { it.first }
        .first {
          it.extras.getCharSequence(Notification.EXTRA_TEXT) ==
            context.getString(R.string.speech_download_installing)
        }
    assertTrue(installing.extras.getBoolean(NotificationCompat.EXTRA_PROGRESS_INDETERMINATE))

    models.outcome.complete(SpeechModelState.Ready(100L))
    advanceUntilIdle()
  }

  @Test
  fun `ready finishes the job without reschedule`() = runTest {
    val models = FakeModels(SpeechModelState.Downloading(50L, 100L))
    val policies = mutableListOf<Int>()
    var finished: Boolean? = null

    service.runDownload(
      models,
      this,
      notify = { _, policy -> policies += policy },
      finish = { finished = it },
    )
    advanceUntilIdle()
    models.outcome.complete(SpeechModelState.Ready(100L))
    advanceUntilIdle()

    assertEquals(false, finished)
    assertEquals(JobService.JOB_END_NOTIFICATION_POLICY_REMOVE, policies.last())
  }

  @Test
  fun `a system stop reschedules the job`() {
    assertTrue(service.onStopJob(jobParameters()))
  }

  @Test
  fun `a network failure finishes the job with reschedule`() = runTest {
    assertFailure(SpeechModelFailure.Network, reschedule = true)
  }

  @Test
  fun `a checksum failure finishes the job without reschedule`() = runTest {
    assertFailure(SpeechModelFailure.Checksum, reschedule = false)
  }

  @Test
  fun `a storage failure finishes the job without reschedule`() = runTest {
    assertFailure(SpeechModelFailure.Storage, reschedule = false)
  }

  @Test
  fun `the channel is created with its localized name`() {
    val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
    val channel = assertNotNull(manager.getNotificationChannel(SpeechDownloadJobService.CHANNEL_ID))

    assertEquals(context.getString(R.string.speech_download_channel), channel.name)
  }

  @Test
  @Config(qualifiers = "ru")
  fun `the channel name is localized in Russian`() {
    val localized = Robolectric.buildService(SpeechDownloadJobService::class.java).create().get()
    val manager = checkNotNull(localized.getSystemService(NotificationManager::class.java))
    val channel = assertNotNull(manager.getNotificationChannel(SpeechDownloadJobService.CHANNEL_ID))

    assertEquals("Загрузка модели речи", channel.name)
  }

  @Test
  fun `the job service is declared with the job service permission`() {
    val info =
      context.packageManager.getServiceInfo(
        ComponentName(context, SpeechDownloadJobService::class.java),
        PackageManager.ComponentInfoFlags.of(0),
      )

    assertFalse(info.exported)
    assertEquals(JobService.PERMISSION_BIND, info.permission)
  }

  @Test
  fun `the user initiated jobs permission is requested`() {
    val requested =
      context.packageManager
        .getPackageInfo(
          context.packageName,
          PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
        .requestedPermissions
        .orEmpty()
        .toSet()

    assertTrue(Manifest.permission.RUN_USER_INITIATED_JOBS in requested, "$requested")
  }

  private fun TestScope.assertFailure(reason: SpeechModelFailure, reschedule: Boolean) {
    val models = FakeModels(SpeechModelState.Downloading(50L, 100L))
    val shown = mutableListOf<Pair<Notification, Int>>()
    var finished: Boolean? = null

    service.runDownload(
      models,
      this,
      notify = { n, p -> shown += n to p },
      finish = { finished = it },
    )
    advanceUntilIdle()
    models.outcome.complete(SpeechModelState.Failed(reason, 100L))
    advanceUntilIdle()

    assertEquals(reschedule, finished)
    val (notification, policy) = shown.last()
    assertEquals(
      context.getString(R.string.speech_download_failed),
      notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
    )
    assertEquals(JobService.JOB_END_NOTIFICATION_POLICY_DETACH, policy)
  }

  private fun jobParameters(): JobParameters {
    val constructor = JobParameters::class.java.declaredConstructors.first()
    constructor.isAccessible = true
    val arguments =
      constructor.parameterTypes
        .map { ReflectionHelpers.defaultValueForType(it.name) }
        .toTypedArray()
    return constructor.newInstance(*arguments) as JobParameters
  }

  private class FakeModels(
    private val intermediate: SpeechModelState,
    initial: SpeechModelState = SpeechModelState.NotInstalled(100L),
  ) : SpeechModelManager {
    private val mutable = MutableStateFlow(initial)
    override val state: StateFlow<SpeechModelState> = mutable
    val outcome = CompletableDeferred<SpeechModelState>()

    override suspend fun download() {
      mutable.value = intermediate
      mutable.value = outcome.await()
    }

    override suspend fun delete() = Unit
  }
}
