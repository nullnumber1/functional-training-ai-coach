package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.data.profile.MAX_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.MIN_FREQUENCY
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Quick choices offered before the custom field; any other value opens "Other". */
private val QUICK_FREQUENCIES = listOf(MIN_FREQUENCY, MIN_FREQUENCY + 1, MIN_FREQUENCY + 2)

/** One option of the frequency group: a quick count or the custom field. */
private sealed interface FrequencyOption {
  data class Quick(val value: Int) : FrequencyOption

  data object Other : FrequencyOption
}

/** Test tags of [FrequencyPicker]. */
object FrequencyPickerTags {
  const val FIELD = "frequency-field"
}

/**
 * Weekly-frequency chooser shared by onboarding and Settings (F1, F14): the quick options 1, 2 and
 * 3 plus an "Other" option that opens a numeric field for any value in
 * [MIN_FREQUENCY]..[MAX_FREQUENCY]. A stored value outside the quick options opens the field with
 * that value. The field accepts only whole numbers and reports null while it is empty or out of
 * range, so the caller can keep its action disabled. Until the user types or leaves the field it
 * shows the allowed range as a hint; after that an empty or out-of-range value shows the error.
 */
@Composable
fun FrequencyPicker(
  value: Int?,
  onValueChange: (Int?) -> Unit,
  optionLabel: @Composable (Int) -> String,
  modifier: Modifier = Modifier,
) {
  var otherSelected by rememberSaveable {
    mutableStateOf(value != null && value !in QUICK_FREQUENCIES)
  }
  var text by rememberSaveable {
    mutableStateOf(value?.takeIf { it !in QUICK_FREQUENCIES }?.toString().orEmpty())
  }
  // The range error waits for a real interaction: typing in the field or leaving it.
  var touched by rememberSaveable { mutableStateOf(false) }
  // A value set from outside (the stored profile or a quick tap) drives the visible selection.
  LaunchedEffect(value) {
    if (value == null) return@LaunchedEffect
    if (value in QUICK_FREQUENCIES) {
      otherSelected = false
      touched = false
    } else if (!otherSelected || text.toFrequency() != value) {
      otherSelected = true
      text = value.toString()
    }
  }
  val parsed = text.toFrequency()
  val error = otherSelected && touched && parsed == null
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    ChoiceButtonGroup(
      options = QUICK_FREQUENCIES.map(FrequencyOption::Quick) + FrequencyOption.Other,
      selected =
        if (otherSelected) {
          FrequencyOption.Other
        } else {
          value?.takeIf { it in QUICK_FREQUENCIES }?.let(FrequencyOption::Quick)
        },
      optionLabel = { option ->
        when (option) {
          is FrequencyOption.Quick -> optionLabel(option.value)
          FrequencyOption.Other -> stringResource(R.string.frequency_other)
        }
      },
      onSelect = { option ->
        when (option) {
          is FrequencyOption.Quick -> {
            otherSelected = false
            touched = false
            onValueChange(option.value)
          }
          FrequencyOption.Other -> {
            otherSelected = true
            touched = false
            val custom = value?.takeIf { it !in QUICK_FREQUENCIES }
            text = custom?.toString().orEmpty()
            // A quick value no longer applies once the custom field is open; a custom one stays.
            if (custom == null) onValueChange(null)
          }
        }
      },
      allowOverflow = false,
      unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      unselectedContentColor = MaterialTheme.colorScheme.onSurface,
      wrapWhenCrowded = true,
    )
    if (otherSelected) {
      CustomFrequencyField(
        text = text,
        error = error,
        showRangeHint = !touched && parsed == null,
        onTextChange = {
          touched = true
          text = it
          onValueChange(it.toFrequency())
        },
        onFocusLost = { touched = true },
      )
    }
  }
}

/** The numeric part of the control: digits only, the range hint and the range error. */
@Composable
private fun CustomFrequencyField(
  text: String,
  error: Boolean,
  showRangeHint: Boolean,
  onTextChange: (String) -> Unit,
  onFocusLost: () -> Unit,
) {
  val focusManager = LocalFocusManager.current
  var hadFocus by remember { mutableStateOf(false) }
  OutlinedTextField(
    value = text,
    onValueChange = { raw ->
      if (raw.all { it in '0'..'9' }) onTextChange(raw)
    },
    label = { Text(stringResource(R.string.frequency_field_label)) },
    isError = error,
    supportingText =
      when {
        error -> {
          { Text(stringResource(R.string.frequency_error_range)) }
        }
        showRangeHint -> {
          { Text(stringResource(R.string.frequency_range_hint, MIN_FREQUENCY, MAX_FREQUENCY)) }
        }
        else -> null
      },
    keyboardOptions =
      KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
    singleLine = true,
    modifier =
      Modifier.fillMaxWidth().testTag(FrequencyPickerTags.FIELD).onFocusChanged { focusState ->
        if (hadFocus && !focusState.isFocused) onFocusLost()
        hadFocus = focusState.isFocused
      },
  )
}

/** A whole number in the allowed range, or null for empty, partial and out-of-range text. */
private fun String.toFrequency(): Int? =
  toLongOrNull()?.takeIf { it in MIN_FREQUENCY.toLong()..MAX_FREQUENCY.toLong() }?.toInt()

@Preview(name = "Frequency picker, other selected")
@Composable
private fun FrequencyPickerOtherPreview() {
  AppTheme {
    Surface {
      FrequencyPicker(value = 5, onValueChange = {}, optionLabel = { "$it per week" })
    }
  }
}

@Preview(name = "Frequency picker, range hint")
@Composable
private fun FrequencyPickerRangeHintPreview() {
  AppTheme {
    Surface {
      FrequencyPicker(value = 9, onValueChange = {}, optionLabel = { "$it per week" })
    }
  }
}
