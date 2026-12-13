package com.nullnumber1.aifit.core.data.settings

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Per-app language source. The system `LocaleManager` is the only storage; nothing is copied into
 * DataStore. [appLocales] is the raw selection (empty means "follow the system") and drives the
 * settings row; [resolvedLocales] is the list actually in effect and drives text lookup. Both emit
 * inside this process as soon as a choice is written, without waiting for a configuration change.
 */
interface AppLocaleSource {
  /** Fakes without a platform source see no app locales and ignore writes. */
  val appLocales: StateFlow<List<Locale>>
    get() = NoAppLocales.appLocales

  /**
   * App locales, or system locales when no app locale is selected. A source must resolve the system
   * list at write time: `Locale.getDefault()` still holds the outgoing app locale at that moment.
   */
  val resolvedLocales: StateFlow<List<Locale>>
    get() = appLocales

  /**
   * The device's own locale list, independent of the per-app selection. Sources without a platform
   * locale manager see the JVM default; production reads the system list from LocaleManager.
   */
  val deviceLocales: List<Locale>
    get() = listOf(Locale.getDefault())

  fun setAppLocales(locales: List<Locale>) = Unit
}

/** Source for repositories and previews that run without a platform locale manager. */
object NoAppLocales : AppLocaleSource {
  override val appLocales: StateFlow<List<Locale>> = MutableStateFlow(emptyList())

  override fun setAppLocales(locales: List<Locale>) = Unit
}
