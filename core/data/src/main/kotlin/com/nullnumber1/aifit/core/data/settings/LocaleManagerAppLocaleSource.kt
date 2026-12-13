package com.nullnumber1.aifit.core.data.settings

import android.app.Application
import android.app.LocaleManager
import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * [AppLocaleSource] backed by the platform locale lists (minSdk 35).
 *
 * The source is a graph singleton and lives for the whole process, so the configuration callback is
 * intentionally never unregistered. A device language change refreshes [resolvedLocales] in place,
 * without waiting for a process restart. [readSystem] and [readApp] are seams for tests that cannot
 * write real platform locales.
 */
class LocaleManagerAppLocaleSource(
  application: Application,
  private val readSystem: () -> List<Locale> = { readLocales(application, system = true) },
  private val readApp: () -> List<Locale> = { readLocales(application, system = false) },
) : AppLocaleSource {
  private val manager = application.getSystemService(LocaleManager::class.java)

  override val appLocales: MutableStateFlow<List<Locale>> = MutableStateFlow(readApp())

  override val resolvedLocales: MutableStateFlow<List<Locale>> =
    MutableStateFlow(resolve(appLocales.value))

  override val deviceLocales: List<Locale>
    get() = readSystem()

  init {
    application.registerComponentCallbacks(
      object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) = refresh()

        // ComponentCallbacks still requires this method; the platform deprecated it in favor of
        // onTrimMemory.
        @Deprecated("Use ComponentCallbacks2.onTrimMemory instead.")
        override fun onLowMemory() = Unit
      },
    )
  }

  override fun setAppLocales(locales: List<Locale>) {
    val list =
      if (locales.isEmpty()) LocaleList.getEmptyLocaleList()
      else LocaleList(*locales.toTypedArray())
    checkNotNull(manager) { "LocaleManager must be available on minSdk 35" }
      .setApplicationLocales(list)
    // The system may restart the process, but in-process observers must see the change at once.
    appLocales.value = locales
    resolvedLocales.value = resolve(locales)
  }

  /** Re-reads the selection and the system list after a device language change. */
  fun refresh() {
    val app = readApp()
    if (appLocales.value != app) appLocales.value = app
    val resolved = resolve(app)
    if (resolvedLocales.value != resolved) resolvedLocales.value = resolved
  }

  /** System locales come from LocaleManager, not from the JVM default that still lags behind. */
  private fun resolve(app: List<Locale>): List<Locale> = if (app.isEmpty()) readSystem() else app

  private companion object {
    fun readLocales(application: Application, system: Boolean): List<Locale> {
      val manager = application.getSystemService(LocaleManager::class.java)
      val list = if (system) manager?.systemLocales else manager?.applicationLocales
      return if (list == null || list.isEmpty) emptyList()
      else (0 until list.size()).mapNotNull { list[it] }
    }
  }
}
