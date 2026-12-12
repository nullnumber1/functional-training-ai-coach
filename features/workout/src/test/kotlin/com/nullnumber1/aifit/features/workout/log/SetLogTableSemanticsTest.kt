package com.nullnumber1.aifit.features.workout.log

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The table is one accessibility list: TalkBack announces the position of each logged row. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SetLogTableSemanticsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `set and run rows are items of one table list`() {
    val rows =
      listOf(
        SetRowUi(0, 0, "Back squat", 60.0, 5, 60.0, 5, true),
        SetRowUi(0, 1, "Back squat", 60.0, 5, 62.5, 5, true),
        SetRowUi(
          1,
          0,
          "Outdoor run",
          null,
          null,
          null,
          null,
          false,
          isRun = true,
          plannedDistanceM = 2100.0,
          plannedTimeSec = 720,
        ),
        SetRowUi(
          1,
          1,
          "Outdoor run",
          null,
          null,
          null,
          null,
          false,
          isRun = true,
          plannedDistanceM = 2100.0,
          plannedTimeSec = 720,
        ),
      )
    compose.setContent {
      AppTheme { Surface { SetLogTable(rows, onTap = {}, onLongPress = {}) } }
    }

    val collections =
      compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
        .fetchSemanticsNodes()
    assertEquals(1, collections.size)
    val collection = collections.single().config[SemanticsProperties.CollectionInfo]
    assertEquals(rows.size, collection.rowCount)
    assertEquals(1, collection.columnCount)

    val items =
      compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
        .fetchSemanticsNodes()
    assertEquals(rows.size, items.size)
    assertEquals(
      rows.indices.toList(),
      items.map { it.config[SemanticsProperties.CollectionItemInfo].rowIndex },
    )
    items.forEach { node ->
      val item = node.config[SemanticsProperties.CollectionItemInfo]
      assertEquals(1, item.rowSpan)
      assertEquals(0, item.columnIndex)
      assertEquals(1, item.columnSpan)
    }
  }
}
