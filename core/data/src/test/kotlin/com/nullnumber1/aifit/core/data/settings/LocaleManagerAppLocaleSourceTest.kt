package com.nullnumber1.aifit.core.data.settings

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import java.util.Locale
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LocaleManagerAppLocaleSourceTest {
  private val application: Application
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun `system locale change updates resolved locales while app locales stay empty`() = runTest {
    val system = mutableListOf(EN)
    val source =
      LocaleManagerAppLocaleSource(
        application,
        readSystem = { system.toList() },
        readApp = { emptyList() },
      )
    assertEquals(listOf(EN), source.resolvedLocales.value)

    system[0] = RU
    source.refresh()

    assertEquals(listOf(RU), source.resolvedLocales.value)
    assertEquals(emptyList<Locale>(), source.appLocales.value)
  }

  @Test
  fun `app locale keeps resolved locales when the system locale changes`() = runTest {
    val system = mutableListOf(RU)
    val source =
      LocaleManagerAppLocaleSource(
        application,
        readSystem = { system.toList() },
        readApp = { listOf(RU) },
      )
    assertEquals(listOf(RU), source.resolvedLocales.value)

    system[0] = EN
    source.refresh()

    assertEquals(listOf(RU), source.resolvedLocales.value)
  }

  @Test
  fun `refresh re-reads app locales`() = runTest {
    val app = mutableListOf<Locale>()
    val source =
      LocaleManagerAppLocaleSource(
        application,
        readSystem = { listOf(EN) },
        readApp = { app.toList() },
      )
    assertEquals(emptyList<Locale>(), source.appLocales.value)
    assertEquals(listOf(EN), source.resolvedLocales.value)

    app.add(RU)
    source.refresh()

    assertEquals(listOf(RU), source.appLocales.value)
    assertEquals(listOf(RU), source.resolvedLocales.value)
  }

  @Test
  fun `refresh without changes emits no new value`() = runTest {
    val source =
      LocaleManagerAppLocaleSource(
        application,
        readSystem = { listOf(EN) },
        readApp = { emptyList() },
      )

    source.resolvedLocales.test {
      assertEquals(listOf(EN), awaitItem())
      source.refresh()
      expectNoEvents()
    }
  }

  @Test
  fun `configuration change recomputes resolved locales`() = runTest {
    val system = mutableListOf(EN)
    val source =
      LocaleManagerAppLocaleSource(
        application,
        readSystem = { system.toList() },
        readApp = { emptyList() },
      )
    assertEquals(listOf(EN), source.resolvedLocales.value)

    system[0] = RU
    application.onConfigurationChanged(Configuration())

    assertEquals(listOf(RU), source.resolvedLocales.value)
  }

  @Test
  fun `device locales stay separate from the app selection`() {
    val device = Locale.forLanguageTag("en-US")
    val source =
      LocaleManagerAppLocaleSource(
        application,
        readSystem = { listOf(device) },
        readApp = { listOf(RU) },
      )

    assertEquals(listOf(device), source.deviceLocales)
    assertEquals(listOf(RU), source.resolvedLocales.value)
  }

  private companion object {
    val EN = Locale.forLanguageTag("en")
    val RU = Locale.forLanguageTag("ru")
  }
}
