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
 * Connectivity of the running process. A dynamic receiver is enough while the app is open and needs
 * no extra manifest permission; the optimistic first value makes the app-start attempt, and a
 * failed extraction simply stays pending if there was no network yet. The buffer keeps short
 * connectivity changes during a long extraction from being dropped while that collector is busy.
 */
class AndroidNetworkStatus(application: Application) : NetworkStatus {
  private val state = MutableSharedFlow<Boolean>(replay = 1, extraBufferCapacity = 4)

  override val online: Flow<Boolean> = state

  init {
    state.tryEmit(true)
    val filter =
      IntentFilter(
        // The context-registered broadcast still works; the replacement needs a manifest
        // permission.
        @Suppress("DEPRECATION") ConnectivityManager.CONNECTIVITY_ACTION,
      )
    val receiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
          val noConnectivity =
            intent.getBooleanExtra(
              // The broadcast extra still carries the connected flag on current Android versions.
              @Suppress("DEPRECATION") ConnectivityManager.EXTRA_NO_CONNECTIVITY,
              false,
            )
          state.tryEmit(!noConnectivity)
        }
      }
    application.registerReceiver(receiver, filter)
  }
}
