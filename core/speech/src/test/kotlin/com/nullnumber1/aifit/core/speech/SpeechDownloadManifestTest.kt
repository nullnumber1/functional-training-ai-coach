package com.nullnumber1.aifit.core.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Guards the merged manifest: the download job posts the notification that carries Cancel. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpeechDownloadManifestTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `the speech module declares the notification permission`() {
    val requested =
      context.packageManager
        .getPackageInfo(
          context.packageName,
          PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
        .requestedPermissions
        .orEmpty()
        .toSet()

    assertTrue(
      Manifest.permission.POST_NOTIFICATIONS in requested,
      "${Manifest.permission.POST_NOTIFICATIONS} is missing from $requested",
    )
  }
}
