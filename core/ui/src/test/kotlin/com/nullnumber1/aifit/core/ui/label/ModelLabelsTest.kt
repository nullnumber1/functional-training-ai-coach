package com.nullnumber1.aifit.core.ui.label

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.BodyArea
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ModelLabelsTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun `equipment labels are non-blank and unique`() =
    assertLabels(Equipment.entries) { it.labelRes() }

  @Test
  fun `equipment status labels are non-blank and unique`() =
    assertLabels(EquipmentStatus.entries) { it.labelRes() }

  @Test
  fun `movement pattern labels are non-blank and unique`() =
    assertLabels(MovementPattern.entries) { it.labelRes() }

  @Test
  fun `block kind labels are non-blank and unique`() =
    assertLabels(BlockKind.entries) { it.labelRes() }

  @Test
  fun `block format labels are non-blank and unique`() =
    assertLabels(BlockFormat.entries) { it.labelRes() }

  @Test
  fun `body area labels are non-blank and unique`() =
    assertLabels(BodyArea.entries) { it.labelRes() }

  @Test
  fun `equipment status labels match the specification`() =
    assertEquals(
      mapOf(
        EquipmentStatus.Available to "Available",
        EquipmentStatus.Missing to "Missing",
        EquipmentStatus.Unverified to "Not checked",
      ),
      EquipmentStatus.entries.associateWith { context.getString(it.labelRes()) },
    )

  @Test
  fun `block format labels match the specification`() =
    assertEquals(
      mapOf(
        BlockFormat.Sets to "Sets",
        BlockFormat.Amrap to "AMRAP",
        BlockFormat.Emom to "EMOM",
        BlockFormat.ForTime to "For time",
        BlockFormat.Intervals to "Intervals",
        BlockFormat.Tabata to "Tabata",
        BlockFormat.Flow to "Flow",
      ),
      BlockFormat.entries.associateWith { context.getString(it.labelRes()) },
    )

  private fun <T> assertLabels(values: Collection<T>, labelRes: (T) -> Int) {
    val labels = values.map { context.getString(labelRes(it)) }
    assertEquals(values.size, labels.distinct().size)
    labels.forEach { assertTrue(it.isNotBlank()) }
  }
}
