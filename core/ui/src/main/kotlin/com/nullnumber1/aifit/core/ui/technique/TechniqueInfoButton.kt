package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Test hook: the shared technique button in every place that shows one. */
const val TECHNIQUE_INFO_TAG = "technique_info"

/**
 * Secondary technique choice beside an exercise name whose tap already does something else. The
 * icon keeps the surface's content color and a full touch target, and the spoken label is the same
 * `technique_open` string the run hero uses. A blank name has nothing to announce, so it hides.
 */
@Composable
fun TechniqueInfoButton(
  exerciseName: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (exerciseName.isBlank()) return
  IconButton(
    onClick = onClick,
    modifier = modifier.size(AppTheme.sizes.touchTarget).testTag(TECHNIQUE_INFO_TAG),
  ) {
    Icon(
      AppIcons.Info,
      contentDescription = stringResource(R.string.technique_open, exerciseName),
      tint = LocalContentColor.current,
    )
  }
}

@Preview
@Composable
private fun TechniqueInfoButtonPreview() {
  AppTheme { Surface { TechniqueInfoButton("Back squat", {}) } }
}
