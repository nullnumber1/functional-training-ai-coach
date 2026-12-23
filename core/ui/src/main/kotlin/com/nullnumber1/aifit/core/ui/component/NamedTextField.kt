package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Names a text field without a visible label for a screen reader. [field] draws the text field and
 * passes the slot it gets as `trailingIcon`; the field looks the same as without it.
 *
 * The name is on a node inside the field. As a description of the field itself it would replace the
 * typed text for a screen reader, and the cursor would move through the name (#729).
 */
@Composable
fun NamedTextField(
  name: String,
  field: @Composable (trailingIcon: @Composable () -> Unit) -> Unit,
) {
  // The field gives an icon the minimum touch size and takes the difference from its own padding.
  // The name is not a control, so it asks for no space, and the text keeps its full width.
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
    field { FieldName(name) }
  }
}

/**
 * An empty node with a size, because a screen reader skips a node without one. It takes no space in
 * the layout and lies in the end padding of the field, where neither the text nor the outline is.
 */
@Composable
private fun FieldName(name: String) {
  val gap = AppTheme.spacing.xs
  Box(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(width = 0, height = 0) {
          placeable.placeRelative(-placeable.width - gap.roundToPx(), -placeable.height / 2)
        }
      }
      .size(AppTheme.spacing.xs)
      .semantics { contentDescription = name.take(0) },
  )
}

@Preview
@Composable
private fun NamedTextFieldPreview() {
  AppTheme {
    Surface {
      NamedTextField("Model") { name ->
        OutlinedTextField(
          value = "synthetic-model",
          onValueChange = {},
          trailingIcon = name,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}
