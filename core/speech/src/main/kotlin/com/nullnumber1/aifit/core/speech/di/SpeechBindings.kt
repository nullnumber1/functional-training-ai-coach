package com.nullnumber1.aifit.core.speech.di

import android.app.Application
import android.os.SystemClock
import com.nullnumber1.aifit.core.speech.AudioRecordAudioSource
import com.nullnumber1.aifit.core.speech.DefaultFreeSpace
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DownloadingSpeechModelManager
import com.nullnumber1.aifit.core.speech.OfflineDictation
import com.nullnumber1.aifit.core.speech.SherpaRecognizer
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Speech bindings of the app graph. Both are app-scoped: one model on disk, one microphone. */
@BindingContainer
@ContributesTo(AppScope::class)
object SpeechBindings {
  @Provides
  @SingleIn(AppScope::class)
  fun speechModels(application: Application): SpeechModelManager =
    DownloadingSpeechModelManager(
        SpeechModel.GigaAmV4,
        application.filesDir,
        HttpClient(OkHttp) { install(HttpTimeout) { requestTimeoutMillis = null } },
        Dispatchers.IO,
        DefaultFreeSpace,
      )
      .also { SpeechDownloads.restore(application, it) }

  @Provides
  @SingleIn(AppScope::class)
  fun dictation(
    models: SpeechModelManager,
    application: Application,
    applicationScope: CoroutineScope,
  ): Dictation =
    OfflineDictation(
      models = models,
      audio = AudioRecordAudioSource(application),
      recognizerFactory = { dir -> SherpaRecognizer(dir) },
      modelDir = File(application.filesDir, "speech/${SpeechModel.GigaAmV4.id}"),
      scope = applicationScope,
      clock = SystemClock::elapsedRealtime,
    )
}
