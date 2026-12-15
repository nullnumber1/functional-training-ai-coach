package com.nullnumber1.aifit.features.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_NAME
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.placeDisplayName

/** Displayable place of a workout; raw place ids never reach the screen. */
@Immutable
sealed interface PlaceLabel {
  /** Stable key for sorting and color assignment, independent of the current locale. */
  val key: String

  /**
   * A place shown under its stored name. [type] is null only when the source has no type for the
   * place; the stored name is then shown unchanged.
   */
  data class Named(val name: String, val type: PlaceType? = null) : PlaceLabel {
    override val key: String
      get() = name
  }

  /** The default place while its stored name is still the untouched default gym name. */
  data object DefaultPlace : PlaceLabel {
    override val key: String = DEFAULT_PLACE_NAME
  }
}

/** Resolves the label with the current locale; the stored name is never rewritten. */
@Composable
fun PlaceLabel.text(): String =
  when (this) {
    is PlaceLabel.Named -> if (type == null) name else placeDisplayName(name, type)
    PlaceLabel.DefaultPlace -> placeDisplayName(DEFAULT_PLACE_NAME, PlaceType.Gym)
  }
