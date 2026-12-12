package com.nullnumber1.aifit.features.settings.map

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** F17: every map role comes from one named scheme role, including a non-default seed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapPaletteTest {

  @Test
  fun `light scheme maps every role to its named color`() =
    assertRoles(paletteColorScheme(AppPalette.Classic, false))

  @Test
  fun `dark scheme maps every role to its named color`() =
    assertRoles(paletteColorScheme(AppPalette.Classic, true))

  @Test
  fun `seed scheme maps every role to its named color`() =
    assertRoles(paletteColorScheme(AppPalette.Ocean, true))

  @Test
  fun `dynamic style scheme maps every role to its named color`() = assertRoles(dynamicLikeScheme())

  @Test
  fun `roles are distinct so a swapped mapping is detected`() {
    val scheme = paletteColorScheme(AppPalette.Classic, false)
    val palette = mapPalette(scheme)
    val colors =
      listOf(
        palette.background,
        palette.water,
        palette.parks,
        palette.roads,
        palette.labels,
        palette.labelHalo,
      )
    assertEquals(6, colors.toSet().size)
  }

  @Test
  fun `every grouped layer id maps to its role`() {
    assertEquals(Role.Background, MapLayers.role("background"))
    MapLayers.water.forEach { assertEquals(it, Role.Water, MapLayers.role(it)) }
    MapLayers.parks.forEach { assertEquals(it, Role.Parks, MapLayers.role(it)) }
    MapLayers.roads.forEach { assertEquals(it, Role.Roads, MapLayers.role(it)) }
    MapLayers.labels.forEach { assertEquals(it, Role.Labels, MapLayers.role(it)) }
  }

  @Test
  fun `land layers shields and unlisted ids keep their own colors`() {
    listOf(
        "landuse_residential",
        "landcover_glacier",
        "landcover_ice_shelf",
        "highway-shield-non-us",
        "highway-shield-us-interstate",
        "road_shield_us",
        "building",
        "boundary_country_z0-4",
        "unlisted_layer",
      )
      .forEach { assertEquals(it, Role.Other, MapLayers.role(it)) }
  }

  private fun assertRoles(scheme: ColorScheme) {
    val palette = mapPalette(scheme)
    assertEquals(scheme.surfaceContainerLow, palette.background)
    assertEquals(scheme.secondaryContainer, palette.water)
    assertEquals(scheme.tertiaryContainer, palette.parks)
    assertEquals(scheme.surfaceContainerHighest, palette.roads)
    assertEquals(scheme.onSurfaceVariant, palette.labels)
    assertEquals(scheme.surface, palette.labelHalo)
  }

  /** Wallpaper colors cannot be pinned in Robolectric; a synthetic scheme checks the same path. */
  private fun dynamicLikeScheme(): ColorScheme =
    darkColorScheme(
      primary = Color(0xFF9CC5FF),
      secondaryContainer = Color(0xFF2A4A6B),
      tertiaryContainer = Color(0xFF3C5A3A),
      surfaceContainerLow = Color(0xFF111318),
      surfaceContainerHighest = Color(0xFF2B303A),
      surface = Color(0xFF0E1014),
      onSurfaceVariant = Color(0xFFC2C7D0),
    )
}
