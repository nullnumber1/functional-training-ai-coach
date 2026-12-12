package com.nullnumber1.aifit.features.settings.map

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/** The five OpenFreeMap layer roles plus the label halo, in the app's current colors (F17). */
data class MapPalette(
  val background: Color,
  val water: Color,
  val parks: Color,
  val roads: Color,
  val labels: Color,
  val labelHalo: Color,
)

/** Pure projection of the active scheme onto the map; tests pin every role. */
fun mapPalette(scheme: ColorScheme): MapPalette =
  MapPalette(
    background = scheme.surfaceContainerLow,
    water = scheme.secondaryContainer,
    parks = scheme.tertiaryContainer,
    roads = scheme.surfaceContainerHighest,
    labels = scheme.onSurfaceVariant,
    labelHalo = scheme.surface,
  )

/** Fill color of a known role; null leaves unknown layers with the style's own color. */
internal fun MapPalette.fillColor(role: Role): Color? =
  when (role) {
    Role.Background -> background
    Role.Water -> water
    Role.Parks -> parks
    else -> null
  }

/** Layer id groups of the OpenFreeMap Positron and Dark styles; unknown ids keep their colors. */
internal object MapLayers {
  val background =
    setOf(
      "background",
      "landuse_residential",
      "landcover_glacier",
      "landcover_ice_shelf",
      "building",
    )
  val water = setOf("water", "waterway")
  val parks = setOf("park", "landuse_park", "landcover_wood")
  val roads =
    setOf(
      "road_area_pier",
      "road_pier",
      "highway_path",
      "highway_minor",
      "highway_major_casing",
      "highway_major_inner",
      "highway_major_subtle",
      "highway_motorway_casing",
      "highway_motorway_inner",
      "highway_motorway_subtle",
      "highway_motorway_bridge_casing",
      "highway_motorway_bridge_inner",
      "tunnel_motorway_casing",
      "tunnel_motorway_inner",
      "railway",
      "railway_dashline",
      "railway_transit",
      "railway_transit_dashline",
      "railway_service",
      "railway_service_dashline",
      "railway_minor",
      "railway_minor_dashline",
    )
  val labels =
    setOf(
      "waterway_line_label",
      "water_name",
      "water_name_point_label",
      "water_name_line_label",
      "highway-name-path",
      "highway-name-minor",
      "highway-name-major",
      "highway_name_other",
      "highway_name_motorway",
      "highway_name_path",
      "highway_name_minor",
      "highway_name_major",
      "airport",
      "label_other",
      "label_village",
      "label_town",
      "label_state",
      "label_city",
      "label_city_capital",
      "label_country_1",
      "label_country_2",
      "label_country_3",
      "place_other",
      "place_suburb",
      "place_village",
      "place_town",
      "place_city",
      "place_city_large",
      "place_state",
      "place_country_other",
      "place_country_minor",
      "place_country_major",
    )

  /** Shields and one-way icons are not text labels: they keep the style's own colors. */
  fun role(id: String): Role =
    when (id) {
      in background -> Role.Background
      in labels -> Role.Labels
      in water -> Role.Water
      in parks -> Role.Parks
      in roads -> Role.Roads
      else -> Role.Other
    }
}

internal enum class Role {
  Background,
  Water,
  Parks,
  Roads,
  Labels,
  Other,
}
