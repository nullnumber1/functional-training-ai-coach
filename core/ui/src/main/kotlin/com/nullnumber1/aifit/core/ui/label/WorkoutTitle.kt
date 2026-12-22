package com.nullnumber1.aifit.core.ui.label

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.ui.R

/**
 * The title of a workout as the user reads it. A free run stores the neutral [FREE_RUN_TITLE] and
 * reads in the app language; every other workout, a run from the coach included, keeps [stored].
 */
fun workoutTitle(resources: Resources, stored: String, isRunSession: Boolean): String =
  if (isRunSession && stored == FREE_RUN_TITLE) resources.getString(R.string.label_free_run)
  else stored

@Composable
fun workoutTitle(stored: String, isRunSession: Boolean): String =
  workoutTitle(LocalResources.current, stored, isRunSession)
