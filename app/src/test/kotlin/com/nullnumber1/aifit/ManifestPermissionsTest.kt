package com.nullnumber1.aifit

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F17: the merged manifest asks for a coarse position only, never fine or background access. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ManifestPermissionsTest {
  @Test
  fun `place location uses only coarse access`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val granted =
      app.packageManager
        .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        .requestedPermissions
        .orEmpty()
        .toSet()

    assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in granted)
    assertFalse(Manifest.permission.ACCESS_FINE_LOCATION in granted)
    assertFalse(Manifest.permission.ACCESS_BACKGROUND_LOCATION in granted)
  }
}
