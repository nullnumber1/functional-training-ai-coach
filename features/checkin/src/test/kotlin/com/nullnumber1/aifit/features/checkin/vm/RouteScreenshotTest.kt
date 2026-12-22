package com.nullnumber1.aifit.features.checkin.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import java.time.ZoneId
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun todayRouteLight() = captureToday(ThemeMode.Light, "today_route_light")

  @Test fun todayRouteDark() = captureToday(ThemeMode.Dark, "today_route_dark")

  @Test fun checkinRouteLight() = captureCheckin(ThemeMode.Light, "checkin_route_light")

  @Test fun checkinRouteDark() = captureCheckin(ThemeMode.Dark, "checkin_route_dark")

  @Test
  fun checkinRouteDictation() =
    captureCheckin(ThemeMode.Light, "checkin_route_dictation", FakeDictation())

  private fun captureToday(mode: ThemeMode, name: String) {
    val record = workout("w1")
    val zone = ZoneId.of("UTC")
    val viewModel =
      TodayViewModel(
        workouts = FakeWorkouts(initialNext = record, initialAll = listOf(record)),
        settings = FakeSettings(),
        generator = FakeGenerator(),
        clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z")),
        zone = zone,
      )
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) { Surface { TodayRoute(viewModel, { _, _ -> }, {}, {}, {}) } }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun captureCheckin(mode: ThemeMode, name: String, dictation: FakeDictation? = null) {
    val viewModel = CheckinViewModel(FakeGenerator(), dictation = dictation)
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(theme.value) { Surface { CheckinRoute(viewModel, {}, {}, {}) } } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
