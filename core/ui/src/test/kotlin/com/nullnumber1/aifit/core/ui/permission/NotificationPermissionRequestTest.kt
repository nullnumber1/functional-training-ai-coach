package com.nullnumber1.aifit.core.ui.permission

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The notification ask never gates the action and happens once per screen instance. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NotificationPermissionRequestTest {

  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private var actions = 0

  @Test
  fun `a missing permission is requested once and a refusal still runs the action`() {
    val registry = RecordingRegistry(answer = false)
    render(registry)

    tap()
    tap()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
    assertEquals(2, actions)
  }

  @Test
  fun `a granted permission is not requested and the action still runs`() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val registry = RecordingRegistry(answer = true)
    render(registry)

    tap()

    assertEquals(emptyList<String>(), registry.requests)
    assertEquals(1, actions)
  }

  private fun render(registry: RecordingRegistry) {
    val owner =
      object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
      }
    compose.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        AppTheme {
          val request = rememberNotificationPermissionThen { actions++ }
          Button(onClick = request) { Text("Download") }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun tap() {
    compose.onNodeWithText("Download").performClick()
    compose.waitForIdle()
  }
}

/** Answers every permission request at once and remembers what was asked. */
private class RecordingRegistry(private val answer: Boolean) : ActivityResultRegistry() {
  val requests = mutableListOf<String>()

  override fun <I, O> onLaunch(
    requestCode: Int,
    contract: ActivityResultContract<I, O>,
    input: I,
    options: ActivityOptionsCompat?,
  ) {
    requests += input as String
    dispatchResult(requestCode, answer)
  }
}
