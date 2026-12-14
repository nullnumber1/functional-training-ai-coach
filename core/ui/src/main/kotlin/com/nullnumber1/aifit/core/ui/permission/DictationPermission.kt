package com.nullnumber1.aifit.core.ui.permission

/** Outcome of a RECORD_AUDIO request made for dictation (F11). */
enum class DictationPermission {
  /** The microphone is available and dictation can start. */
  Granted,

  /** Denied, but Android will still show the permission dialog on the next request. */
  DeniedAskAgain,

  /** Denied with "do not ask again"; Android will not show the dialog any more. */
  DeniedPermanently,
}

/**
 * Classifies a permission request result. [shouldShowRationale] must be read from the Activity
 * immediately after a denial: false means the system will not ask again, so only this case offers a
 * way out through the app's system settings.
 */
fun dictationPermission(
  granted: Boolean,
  shouldShowRationale: Boolean,
): DictationPermission =
  when {
    granted -> DictationPermission.Granted
    shouldShowRationale -> DictationPermission.DeniedAskAgain
    else -> DictationPermission.DeniedPermanently
  }

/** Routes the classified result to the screen-specific dictation action. */
fun dispatchDictationPermission(
  result: DictationPermission,
  onGranted: () -> Unit,
  onDenied: () -> Unit,
  onDeniedPermanently: () -> Unit,
) {
  when (result) {
    DictationPermission.Granted -> onGranted()
    DictationPermission.DeniedAskAgain -> onDenied()
    DictationPermission.DeniedPermanently -> onDeniedPermanently()
  }
}
