package com.nullnumber1.aifit.core.ui.place

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_NAME
import com.nullnumber1.aifit.core.ui.R

/**
 * The name of a place as the UI shows it. The migrated default place keeps its raw name in storage
 * and in the AI context; only the UI uses the locale's gym word while that name is untouched. A
 * renamed place is always shown exactly as typed, in every locale (F17).
 */
@Composable
fun placeDisplayName(id: String, name: String): String =
  if (id == DEFAULT_PLACE_ID && name == DEFAULT_PLACE_NAME) {
    stringResource(R.string.place_default_name)
  } else {
    name
  }
