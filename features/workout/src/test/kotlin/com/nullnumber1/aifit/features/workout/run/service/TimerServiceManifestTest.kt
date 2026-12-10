package com.nullnumber1.aifit.features.workout.run.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Guards the merged manifest: without these entries startForegroundService crashes at runtime. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerServiceManifestTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `timer service is registered as a private special use foreground service`() {
    val info =
      context.packageManager.getServiceInfo(
        ComponentName(context, WorkoutTimerService::class.java),
        PackageManager.ComponentInfoFlags.of(0),
      )

    assertFalse(info.exported)
    assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, info.foregroundServiceType)
  }

  @Test
  fun `timer permissions are requested`() {
    val requested =
      context.packageManager
        .getPackageInfo(
          context.packageName,
          PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
        .requestedPermissions
        .orEmpty()
        .toSet()

    listOf(
        Manifest.permission.FOREGROUND_SERVICE,
        Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE,
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.VIBRATE,
      )
      .forEach { assertTrue(it in requested, "$it is missing from $requested") }
  }
}
