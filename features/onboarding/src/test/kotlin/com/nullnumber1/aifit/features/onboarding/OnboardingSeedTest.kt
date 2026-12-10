package com.nullnumber1.aifit.features.onboarding

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The pre-filled seed is a generic example, not a real person's profile. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class OnboardingSeedTest {

  @Test
  @Config(qualifiers = "en")
  fun englishSeedHasNoPersonalDetailsAndFitsLimit() = assertGeneric(seed())

  @Test
  @Config(qualifiers = "ru")
  fun russianSeedHasNoPersonalDetailsAndFitsLimit() = assertGeneric(seed())

  @Test
  @Config(qualifiers = "ru")
  fun russianSeedUsesImpersonalWording() {
    val value = seed()
    FIRST_PERSON.forEach { form ->
      assertFalse(
        "Seed must use impersonal wording, found '$form': $value",
        value.contains(form, ignoreCase = true),
      )
    }
  }

  private fun seed(): String =
    ApplicationProvider.getApplicationContext<Context>().getString(R.string.onboarding_seed_default)

  private fun assertGeneric(value: String) {
    FORBIDDEN.forEach { forbidden ->
      assertFalse(
        "Seed must not contain '$forbidden': $value",
        value.contains(forbidden, ignoreCase = true),
      )
    }
    assertTrue(
      "Seed must be at most $MAX_LENGTH characters, got ${value.length}: $value",
      value.length <= MAX_LENGTH,
    )
  }

  private companion object {
    const val MAX_LENGTH = 220
    val FORBIDDEN = listOf("DDX", "marathon", "марафон")
    val FIRST_PERSON =
      listOf("хочу", "могу", "тренируюсь", "занимаюсь", "знаю", "пробежал", "прошёл", "прошла")
  }
}
