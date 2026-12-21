package com.nullnumber1.aifit

import com.nullnumber1.aifit.navigation.Destination
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.serialization.json.Json

/** A saved back stack written before the block index existed must still deserialize. */
class DestinationSerializationTest {

  @Test
  fun `a saved preview without a block index still reads`() {
    // The default Json omits default values, so this is the exact entry an older build saved.
    val legacy = Json.encodeToString(Destination.serializer(), Destination.WorkoutPreview("w1"))
    assertFalse("blockIndex" in legacy)

    assertEquals(
      Destination.WorkoutPreview("w1"),
      Json.decodeFromString(Destination.serializer(), legacy),
    )
  }

  @Test
  fun `a preview with a block index round trips`() {
    val destination: Destination = Destination.WorkoutPreview("w1", blockIndex = 2)

    val restored =
      Json.decodeFromString(
        Destination.serializer(),
        Json.encodeToString(Destination.serializer(), destination),
      )

    assertEquals(destination, restored)
  }
}
