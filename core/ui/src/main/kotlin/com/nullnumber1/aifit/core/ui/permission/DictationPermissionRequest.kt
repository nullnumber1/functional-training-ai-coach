package com.nullnumber1.aifit.core.ui.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Remembers a tap handler that requests RECORD_AUDIO only when it is missing and reports the
 * classified [DictationPermission] to [onResult]. A tap with the grant already in place reports
 * [DictationPermission.Granted] without showing the system dialog, so returning from settings
 * resumes dictation on the next tap without a restart.
 */
@Composable
fun rememberDictationPermissionRequest(
  onResult: (DictationPermission) -> Unit,
): () -> Unit {
  val context = LocalContext.current
  val currentOnResult by rememberUpdatedState(onResult)
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val rationale =
        context
          .findActivity()
          ?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) ?: false
      currentOnResult(dictationPermission(granted, rationale))
    }
  return {
    if (
      context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    ) {
      currentOnResult(DictationPermission.Granted)
    } else {
      launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }
}

/** Opens the app's system details screen, where the microphone grant can be restored. */
fun Context.openAppSettings() {
  val uri = Uri.fromParts("package", packageName, null)
  val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
  startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
