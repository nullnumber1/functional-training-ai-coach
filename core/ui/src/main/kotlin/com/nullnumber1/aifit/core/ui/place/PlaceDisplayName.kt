package com.nullnumber1.aifit.core.ui.place

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nullnumber1.aifit.core.model.PlaceType
import java.util.Locale

/** Locales whose place type labels ship with the app. */
private val SUPPORTED_LOCALES = listOf(Locale.ENGLISH, Locale.forLanguageTag("ru"))

/**
 * The name of a place as the UI shows it. A stored name that is the label of the place's own type
 * in any supported locale is shown with that type's label in the current locale; the stored value
 * is never rewritten. A name the user typed is shown exactly as typed in every locale (F17).
 */
@Composable
fun placeDisplayName(name: String, type: PlaceType): String {
  val context = LocalContext.current
  val currentLabel = stringResource(type.labelRes())
  val trimmed = name.trim()
  val isTypeLabel = SUPPORTED_LOCALES.any { locale ->
    Regex("(?iu)^${Regex.escape(labelInLocale(context, type, locale))}$").matches(trimmed)
  }
  return if (isTypeLabel) currentLabel else name
}

/**
 * Resolves a type label independently of the current locale so both bundled locales can be checked.
 */
private fun labelInLocale(context: Context, type: PlaceType, locale: Locale): String {
  val configuration =
    Configuration(context.resources.configuration).apply {
      // Only reads a bundled label in a fixed supported locale; the app locale is never changed.
      @SuppressLint("AppBundleLocaleChanges") setLocales(LocaleList(locale))
    }
  return context.createConfigurationContext(configuration).getString(type.labelRes())
}
