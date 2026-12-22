package com.nullnumber1.aifit.core.speech.acceptance

import android.app.job.JobInfo
import android.app.job.JobScheduler
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal const val FIRST_FILE = "first.bin"
internal const val SECOND_FILE = "second.bin"
internal const val SYNTHETIC_MODEL = "synthetic-model"
internal const val BASE_URL = "https://model.example/files/"

/** A manager whose state and download body the test controls. */
internal class FakeModels(initial: SpeechModelState) : SpeechModelManager {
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

internal fun JobScheduler.onlyJob(): JobInfo {
  val jobs = allPendingJobs
  assertEquals(1, jobs.size, "$jobs")
  return jobs.first()
}

internal fun testScope(): CoroutineScope = CoroutineScope(Dispatchers.Unconfined)
