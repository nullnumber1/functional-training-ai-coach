package com.nullnumber1.aifit.features.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_NAME

/** Displayable place of a workout; raw place ids never reach the screen. */
@Immutable
sealed interface PlaceLabel {
  /** Stable key for sorting and color assignment, independent of the current locale. */
  val key: String

  /** A place shown under its stored name. */
  data class Named(val name: String) : PlaceLabel {
    override val key: String
      get() = name
  }

  /** The default place while its stored name is still the untouched [DEFAULT_PLACE_NAME]. */
  data object DefaultPlace : PlaceLabel {
    override val key: String = DEFAULT_PLACE_NAME
  }
}

/** Resolves the label with the current locale; only the default place is localized. */
@Composable
fun PlaceLabel.text(): String =
  when (this) {
    is PlaceLabel.Named -> name
    PlaceLabel.DefaultPlace -> stringResource(R.string.history_place_default)
  }
