package com.nullnumber1.aifit.core.speech

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** Two different screens must share one app-wide job for the single speech model manager. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpeechDownloadsTest {
  @BeforeTest fun setUp() = SpeechDownloads.resetForTests()

  @AfterTest fun tearDown() = SpeechDownloads.resetForTests()

  @Test
  fun `a download started from one screen can be cancelled from another`() = runTest {
    val models = SuspendingModels()
    val summaryScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
    val settingsScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))

    SpeechDownloads.start(models, summaryScope)
    advanceUntilIdle()
    assertTrue(models.entered)
    assertFalse(models.cancelled)

    // Settings cancels the job that the summary screen started.
    SpeechDownloads.cancel(models)
    advanceUntilIdle()
    assertTrue(models.cancelled)

    SpeechDownloads.start(models, settingsScope)
    advanceUntilIdle()
    assertEquals(2, models.downloads)
    SpeechDownloads.cancel(models)
  }

  private class SuspendingModels : SpeechModelManager {
    private val mutable = MutableStateFlow<SpeechModelState>(SpeechModelState.NotInstalled(1L))
    override val state = mutable.asStateFlow()
    var downloads = 0
      private set

    var entered = false
      private set

    var cancelled = false
      private set

    override suspend fun download() {
      downloads++
      entered = true
      try {
        CompletableDeferred<Unit>().await()
      } finally {
        cancelled = true
      }
    }

    override suspend fun delete() = Unit
  }
}
