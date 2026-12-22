package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * A column for a scrolling form with text fields. Its [modifier] has a `verticalScroll` with
 * [keepCursorClearOfFades] directly after it.
 *
 * When the keyboard makes the viewport smaller, the scroll container itself brings a covered field
 * back, and this takes the scroll from a fling that still runs (#727). Here a scroll by the user
 * wins, see [UserScroll].
 */
@Composable
fun FormColumn(
  modifier: Modifier = Modifier,
  verticalArrangement: Arrangement.Vertical = Arrangement.Top,
  userScroll: UserScroll = rememberUserScroll(),
  content: @Composable ColumnScope.() -> Unit,
) {
  val inherited = LocalBringIntoViewSpec.current
  CompositionLocalProvider(LocalBringIntoViewSpec provides userScroll) {
    Column(modifier, verticalArrangement) {
      // Only the form gives way to the user, not a scroll container inside it.
      CompositionLocalProvider(LocalBringIntoViewSpec provides inherited) { content() }
    }
  }
}

@Composable
fun rememberUserScroll(): UserScroll {
  val inherited = LocalBringIntoViewSpec.current
  return remember(inherited) { UserScroll(inherited) }
}

/**
 * Tells whether the user is scrolling away from the field with the cursor. [keepCursorClearOfFades]
 * keeps [wins] up to date.
 */
@Stable
class UserScroll internal constructor(private val usual: BringIntoViewSpec) : BringIntoViewSpec {
  /**
   * True from the first move of the finger until the scroll has come to rest and the keyboard has
   * had the time to open. A tap, or a request to show something, ends it sooner. It is not a
   * snapshot state: the layout reads it and must not run again when it changes.
   */
  var wins: Boolean = false
    internal set

  /** Zero means that nothing has to move, so the container does not follow a covered field. */
  override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
    if (wins) 0f else usual.calculateScrollDistance(offset, size, containerSize)
}

@Preview
@Composable
private fun FormColumnPreview() {
  AppTheme {
    Surface {
      FormColumn(
        Modifier.padding(AppTheme.spacing.l),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
      ) {
        SectionHeader("Notes")
        OutlinedTextField(value = "Low ceiling", onValueChange = {})
      }
    }
  }
}
