package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * An exercise name that opens its technique. The wrapped text is one button of at least a touch
 * target, announced with the same `technique_open` string as [TechniqueInfoButton], which serves
 * the names whose own tap already does something else.
 */
@Composable
fun TechniqueNameLink(
  exerciseName: String,
  onClick: () -> Unit,
  style: TextStyle,
  modifier: Modifier = Modifier,
) {
  Text(
    text = exerciseName,
    style = style,
    modifier =
      modifier
        .clickable(
          onClick = onClick,
          onClickLabel = stringResource(R.string.technique_open, exerciseName),
          role = Role.Button,
        )
        .heightIn(min = AppTheme.sizes.touchTarget)
        .wrapContentHeight(Alignment.CenterVertically),
  )
}

@Preview
@Composable
private fun TechniqueNameLinkPreview() {
  AppTheme {
    Surface { TechniqueNameLink("Back squat", {}, MaterialTheme.typography.titleMedium) }
  }
}
