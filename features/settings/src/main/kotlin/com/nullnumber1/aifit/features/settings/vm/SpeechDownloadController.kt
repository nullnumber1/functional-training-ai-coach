package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope

/** The settings entry point to the single app-wide download job owned by [SpeechDownloads]. */
@Inject
@SingleIn(AppScope::class)
class SpeechDownloadController(
  private val speechModels: SpeechModelManager,
  private val appScope: CoroutineScope,
) {
  fun start() = SpeechDownloads.start(speechModels, appScope)

  fun cancel() = SpeechDownloads.cancel(speechModels)
}
