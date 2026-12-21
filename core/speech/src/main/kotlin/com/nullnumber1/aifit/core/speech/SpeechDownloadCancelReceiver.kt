package com.nullnumber1.aifit.core.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The Cancel action of the download notification: stops the running job for good. */
class SpeechDownloadCancelReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == SpeechDownloads.CANCEL_ACTION) SpeechDownloads.cancelJob(context)
  }
}
