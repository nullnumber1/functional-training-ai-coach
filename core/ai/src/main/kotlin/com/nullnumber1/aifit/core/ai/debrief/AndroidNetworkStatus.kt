package com.nullnumber1.aifit.core.ai.debrief

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Connectivity of the running process. A dynamic receiver is enough while the app is open and
 * needs no extra manifest permission; the optimistic first value makes the app-start attempt, and
 * a failed extraction simply stays pending if there was no network yet.
 */
class AndroidNetworkStatus(application: Application) : NetworkStatus {
  private val state = MutableSharedFlow<Boolean>(replay = 1)

  override val online: Flow<Boolean> = state

  init {
    state.tryEmit(true)
    // ConnectivityManager.CONNECTIVITY_ACTION and EXTRA_NO_CONNECTIVITY are deprecated but still
    // delivered to a context-registered receiver; the replacement needs a manifest permission.
    @Suppress("DEPRECATION")
    val filter = IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)
    val receiver =
      object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(context: Context, intent: Intent) {
          state.tryEmit(!intent.getBooleanExtra(ConnectivityManager.EXTRA_NO_CONNECTIVITY, false))
        }
      }
    application.registerReceiver(receiver, filter)
  }
}
