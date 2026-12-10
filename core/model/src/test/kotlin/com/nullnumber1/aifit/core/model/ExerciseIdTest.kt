package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExerciseIdTest {

  @Test
  fun `only owner confirmed ids carry the reserved prefix`() {
    assertTrue(ExerciseId("custom_sled_push").isCustom())
    assertTrue(ExerciseId("custom_").isCustom())
    assertFalse(ExerciseId("barbell_back_squat").isCustom())
    assertFalse(ExerciseId("Custom_sled_push").isCustom())
    assertFalse(ExerciseId("custom").isCustom())
    assertFalse(ExerciseId("").isCustom())
  }
}
