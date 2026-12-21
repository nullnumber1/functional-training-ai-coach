package com.nullnumber1.aifit.core.speech

/**
 * Implemented by the application that owns the single [SpeechModelManager]. The job service may be
 * started in a fresh process, where it reads the manager from here.
 */
interface SpeechModelOwner {
  val speechModels: SpeechModelManager
}
