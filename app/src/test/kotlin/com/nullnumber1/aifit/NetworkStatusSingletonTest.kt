package com.nullnumber1.aifit

import android.app.Application
import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.debrief.NetworkStatus
import com.nullnumber1.aifit.core.ai.debrief.ProcessPendingDebriefs
import kotlin.test.assertEquals
import kotlin.test.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** Both consumers of connectivity must share the app-scoped instance and its single receiver. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NetworkStatusSingletonTest {
  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  @Test
  fun `pending debriefs use the graph network status`() {
    val app = app

    assertSame(app.graph.networkStatus, networkUsedBy(app.pendingDebriefProcessor))
  }

  @Test
  fun `only one network status receiver is registered after both consumers are touched`() {
    val app = app
    val network = app.graph.networkStatus
    val processor = app.pendingDebriefProcessor

    assertSame(network, networkUsedBy(processor))
    // The app uses the context-registered connectivity broadcast.
    val connectivityAction = @Suppress("DEPRECATION") ConnectivityManager.CONNECTIVITY_ACTION
    // WorkManager registers its own receiver for the same action; count only ours.
    val receivers =
      Shadows.shadowOf(app).registeredReceivers.filter {
        it.intentFilter.hasAction(connectivityAction) &&
          it.broadcastReceiver?.javaClass?.name?.startsWith(networkStatusReceiverPrefix) == true
      }
    assertEquals(1, receivers.size)
  }

  private fun networkUsedBy(processor: Any): NetworkStatus {
    val field = ProcessPendingDebriefs::class.java.getDeclaredField("network")
    field.isAccessible = true
    return field.get(processor) as NetworkStatus
  }

  private companion object {
    const val networkStatusReceiverPrefix =
      "com.nullnumber1.aifit.core.ai.debrief.AndroidNetworkStatus\$receiver"
  }
}
