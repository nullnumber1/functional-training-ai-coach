package com.nullnumber1.aifit.core.ui.permission

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Remembers a tap handler that runs [action] and then asks for POST_NOTIFICATIONS when it is
 * missing, at most once per screen instance. The action runs at the tap: a refusal or a dismissal
 * never blocks or delays it.
 */
@Composable
fun rememberNotificationPermissionThen(action: () -> Unit): () -> Unit {
  val context = LocalContext.current
  val currentAction by rememberUpdatedState(action)
  var asked by rememberSaveable { mutableStateOf(false) }
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      // The action already ran; without the grant only the job's notification is hidden.
    }
  return {
    currentAction()
    if (!asked) {
      asked = true
      if (
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
      ) {
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }
}
