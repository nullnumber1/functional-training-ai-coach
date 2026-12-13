package com.nullnumber1.aifit.features.catalog.detail

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MuscleLabelsTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun `every bundled catalog muscle key has a label`() {
    val keys =
      CatalogSource.bundled(AssetOpener { context.assets.open(it) })
        .flatMap { it.load() }
        .flatMap { it.primaryMuscles }
        .toSet()
    assertTrue(keys.isNotEmpty())
    val unlabeled = keys.filter { it.muscleLabelRes() == null }
    assertTrue(unlabeled.isEmpty(), "Muscle keys without a label: $unlabeled")
  }

  @Test
  fun `every muscle key has a non-blank label in English and Russian`() {
    val russian = context.withLocale(Locale.forLanguageTag("ru"))
    labeledMuscleKeys.forEach { key ->
      val resId = assertNotNull(key.muscleLabelRes(), "No label for $key")
      assertTrue(context.getString(resId).isNotBlank(), "Blank English label for $key")
      val label = russian.getString(resId)
      assertTrue(label.isNotBlank(), "Blank Russian label for $key")
      assertTrue(
        label.any { it in 'А'..'я' || it == 'Ё' || it == 'ё' },
        "Untranslated Russian label for $key: $label",
      )
    }
  }

  @Test
  fun `catalog keys resolve to the expected localized names`() {
    val russian = context.withLocale(Locale.forLanguageTag("ru"))
    val lowerBack = assertNotNull("lower_back".muscleLabelRes())
    val quadriceps = assertNotNull("quadriceps".muscleLabelRes())
    val lats = assertNotNull("lats".muscleLabelRes())
    assertEquals("lower back", context.getString(lowerBack))
    assertEquals("quadriceps", context.getString(quadriceps))
    assertEquals("lats", context.getString(lats))
    assertEquals("поясница", russian.getString(lowerBack))
    assertEquals("квадрицепсы", russian.getString(quadriceps))
    assertEquals("широчайшие", russian.getString(lats))
    // Both spellings of "lower back" share one label, as do "traps" and "trapezius".
    assertEquals(lowerBack, "lower back".muscleLabelRes())
    assertEquals("trapezius".muscleLabelRes(), "traps".muscleLabelRes())
  }

  @Test
  fun `unknown keys fall back to a readable form without underscores`() {
    assertEquals("Lower back", "lower_back".readableMuscleLabel())
    assertEquals("Some obscure muscle", "some_obscure_muscle".readableMuscleLabel())
    assertEquals("Quadriceps", "Quadriceps".readableMuscleLabel())
    assertFalse("some_obscure_muscle".readableMuscleLabel().contains('_'))
    assertEquals(null, "some_obscure_muscle".muscleLabelRes())
  }

  private fun Context.withLocale(locale: Locale): Context {
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(locale)
    return createConfigurationContext(configuration)
  }
}
