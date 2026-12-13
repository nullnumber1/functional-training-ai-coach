package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

/** The one mapping from a run phase to colour roles (DESIGN.md, "Timer phase colors"). */
internal fun phaseColors(scheme: ColorScheme, phase: RunPhase): PhaseColors =
  when (phase) {
    RunPhase.Work -> PhaseColors(scheme.primaryContainer, scheme.onPrimaryContainer)
    RunPhase.Rest -> PhaseColors(scheme.tertiaryContainer, scheme.onTertiaryContainer)
    RunPhase.Countdown -> PhaseColors(scheme.surfaceContainerHighest, scheme.onSurface)
    RunPhase.Ready,
    RunPhase.Finished -> PhaseColors(scheme.surface, scheme.onSurface)
  }

@Composable
internal fun phaseColors(phase: RunPhase): PhaseColors =
  phaseColors(MaterialTheme.colorScheme, phase)

/**
 * Recolours the whole screen when the timer phase changes. Content reads its text colour from
 * [LocalContentColor], so it follows the phase together with the background.
 */
@Composable
fun PhaseBackground(
  phase: RunPhase,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val colors = phaseColors(phase)
  val container by
    animateColorAsState(
      targetValue = colors.container,
      label = stringResource(R.string.run_phase_container_label),
    )
  val contentColor by
    animateColorAsState(
      targetValue = colors.content,
      label = stringResource(R.string.run_phase_content_label),
    )
  CompositionLocalProvider(LocalContentColor provides contentColor) {
    Box(modifier = modifier.background(container)) { content() }
  }
}

@Preview(name = "Work background")
@Composable
private fun PhaseBackgroundPreview() {
  AppTheme {
    Surface {
      PhaseBackground(RunPhase.Work) {
        Text(stringResource(R.string.run_phase_work), color = LocalContentColor.current)
      }
    }
  }
}
