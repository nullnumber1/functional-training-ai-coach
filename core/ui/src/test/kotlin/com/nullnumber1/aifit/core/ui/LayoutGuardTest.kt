package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.islandRowAnchor
import com.nullnumber1.aifit.core.ui.testing.assertAnchoredRows
import com.nullnumber1.aifit.core.ui.testing.assertIslandContentInset
import com.nullnumber1.aifit.core.ui.testing.assertIslandRowAnchors
import com.nullnumber1.aifit.core.ui.testing.assertNoClippedSingleLineText
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertNoTouchingSiblings
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.testing.sameCollectionOwner
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LayoutGuardTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `touching buttons are reported with texts and bounds`() {
    compose.setContent {
      AppTheme {
        Surface {
          Row {
            Button(onClick = {}) { Text("First button") }
            Button(onClick = {}) { Text("Second button") }
          }
        }
      }
    }
    val failure = runCatching { compose.assertNoTouchingSiblings() }.exceptionOrNull()
    assertNotNull("touching buttons were accepted", failure)
    assertTrue(failure!!.message!!.contains("First button"))
    assertTrue(failure.message!!.contains("Second button"))
    assertTrue(failure.message!!.contains("Rect") || failure.message!!.contains("bounds"))
  }

  @Test fun `spaced buttons pass the sibling guard`() = assertButtons(AppTheme.spacing.l)

  @Test fun `two dp island rows pass the sibling guard`() = assertButtons(AppTheme.spacing.xxs)

  private fun assertButtons(gap: androidx.compose.ui.unit.Dp) {
    compose.setContent {
      AppTheme {
        Surface {
          Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Button(onClick = {}) { Text("First button") }
            Button(onClick = {}) { Text("Second button") }
          }
        }
      }
    }
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `touching selectable group members pass`() {
    compose.setContent {
      AppTheme {
        Surface {
          Row(Modifier.selectableGroup()) {
            Box(
              Modifier.size(AppTheme.sizes.touchTarget)
                .selectable(selected = true) {}
                .testTag(
                  "first",
                ),
            )
            Box(
              Modifier.size(AppTheme.sizes.touchTarget)
                .selectable(selected = false) {}
                .testTag(
                  "second",
                ),
            )
          }
        }
      }
    }
    val first = compose.onNodeWithTag("first").fetchSemanticsNode().boundsInRoot
    val second = compose.onNodeWithTag("second").fetchSemanticsNode().boundsInRoot
    assertEquals("selectable members do not touch", first.right, second.left, 0.5f)
    assertEquals("selectable members are not aligned", first.top, second.top, 0.5f)
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `overlapping selectable group members are reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.selectableGroup()) {
            RadioButton(selected = true, onClick = {})
            RadioButton(selected = false, onClick = {})
          }
        }
      }
    }
    val failure = runCatching { compose.assertNoTouchingSiblings() }.exceptionOrNull()
    assertNotNull("overlapping selectable members were accepted", failure)
  }

  @Test
  fun `touching members of one declared list pass`() {
    val rowHeight = touchTargetPx()
    compose.setContent {
      AppTheme {
        Surface {
          Box(
            Modifier.size(AppTheme.sizes.touchTarget, AppTheme.sizes.touchTarget * 2).semantics {
              collectionInfo = CollectionInfo(2, 1)
            },
          ) {
            ListRow(0, 0, "first", isListItem = true)
            ListRow(1, rowHeight, "second", isListItem = true)
          }
        }
      }
    }
    val rows = rowBounds()
    assertEquals("bounds: $rows", rows[0].bottom, rows[1].top, 0.5f)
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `touching rows without list semantics are reported`() {
    val rowHeight = touchTargetPx()
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.size(AppTheme.sizes.touchTarget, AppTheme.sizes.touchTarget * 2)) {
            ListRow(0, 0, "first", isListItem = false)
            ListRow(1, rowHeight, "second", isListItem = false)
          }
        }
      }
    }
    val failure = runCatching { compose.assertNoTouchingSiblings() }.exceptionOrNull()
    assertNotNull("touching rows without list semantics were accepted", failure)
    assertTrue(failure!!.message!!.contains("first"))
    assertTrue(failure.message!!.contains("second"))
  }

  @Test
  fun `list members overlapping by one pixel are reported`() {
    val rowHeight = touchTargetPx()
    compose.setContent {
      AppTheme {
        Surface {
          Box(
            Modifier.size(AppTheme.sizes.touchTarget, AppTheme.sizes.touchTarget * 2).semantics {
              collectionInfo = CollectionInfo(2, 1)
            },
          ) {
            ListRow(0, 0, "first", isListItem = true)
            ListRow(1, rowHeight - 1, "second", isListItem = true)
          }
        }
      }
    }
    val rows = rowBounds()
    assertEquals(rows[0].bottom - rows[1].top, 1f, 0.5f)
    val failure = runCatching { compose.assertNoTouchingSiblings() }.exceptionOrNull()
    assertNotNull("overlapping list members were accepted", failure)
  }

  @Test
  fun `a control outside the list touching a list member is reported`() {
    val rowHeight = touchTargetPx()
    compose.setContent {
      AppTheme {
        Surface {
          Box(
            Modifier.size(AppTheme.sizes.touchTarget, AppTheme.sizes.touchTarget * 2).semantics {
              collectionInfo = CollectionInfo(1, 1)
            },
          ) {
            ListRow(0, 0, "first", isListItem = true)
            ListRow(1, rowHeight, "second", isListItem = false)
          }
        }
      }
    }
    val failure = runCatching { compose.assertNoTouchingSiblings() }.exceptionOrNull()
    assertNotNull("a list member touching an outside control was accepted", failure)
  }

  /** The sibling walk cannot pair items of separate lists, so pin owner equality directly. */
  @Test
  fun `items of different collection owners are not one control`() {
    assertTrue(sameCollectionOwner(7, 7))
    assertFalse(sameCollectionOwner(7, 8))
    assertFalse(sameCollectionOwner(null, 7))
    assertFalse(sameCollectionOwner(7, null))
    assertFalse(sameCollectionOwner(null, null))
  }

  @Test
  fun `diagonal neighbours are not a spacing defect`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box {
            Button(
              onClick = {},
              modifier = Modifier.size(AppTheme.sizes.touchTarget).testTag("first"),
            ) {
              Text("First button")
            }
            Button(
              onClick = {},
              modifier =
                Modifier.padding(
                    start = AppTheme.sizes.touchTarget,
                    top = AppTheme.sizes.touchTarget,
                  )
                  .size(AppTheme.sizes.touchTarget)
                  .testTag("second"),
            ) {
              Text("Second button")
            }
          }
        }
      }
    }
    val first = compose.onNodeWithTag("first").fetchSemanticsNode().boundsInRoot
    val second = compose.onNodeWithTag("second").fetchSemanticsNode().boundsInRoot
    assertEquals("corners do not meet horizontally", first.right, second.left, 0.5f)
    assertEquals("corners do not meet vertically", first.bottom, second.top, 0.5f)
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `clipped single line text is reported`() {
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(40.dp)) { Text("A long line that cannot fit", maxLines = 1) } }
      }
    }
    val failure = runCatching { compose.assertNoClippedSingleLineText() }.exceptionOrNull()
    assertNotNull("clipped text was accepted", failure)
    assertTrue(failure!!.message!!.contains("A long line that cannot fit"))
  }

  @Test
  fun `clipped label with fitting words is reported`() {
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(120.dp)) { Text("Make the metcon harder", maxLines = 1) } }
      }
    }
    val failure = runCatching { compose.assertNoClippedSingleLineText() }.exceptionOrNull()
    assertNotNull("a label whose words fit but whose line does not was accepted", failure)
    assertTrue(failure!!.message!!.contains("Make the metcon harder"))
  }

  @Test
  fun `wrapped text passes the clipping guard`() {
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(40.dp)) { Text("A long line that wraps", maxLines = 2) } }
      }
    }
    compose.assertNoClippedSingleLineText()
  }

  @Test
  fun `faded overflowing text passes the clipping guard`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(40.dp)) {
            Text(
              "A long line that cannot fit",
              maxLines = 1,
              modifier = Modifier.fadeOverflow(true, FadeOverflowOrientation.End),
            )
          }
        }
      }
    }
    compose.assertNoClippedSingleLineText()
  }

  private fun touchTargetPx(): Int =
    with(compose.density) { AppTheme.sizes.touchTarget.toPx().roundToInt() }

  private fun rowBounds() =
    listOf("first", "second").map { tag ->
      compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    }

  @Composable
  private fun ListRow(
    index: Int,
    yPx: Int,
    tag: String,
    isListItem: Boolean,
  ) {
    var modifier =
      Modifier.layout { measurable, constraints ->
          val placeable = measurable.measure(constraints)
          layout(placeable.width, placeable.height) { placeable.place(IntOffset(0, yPx)) }
        }
        .size(AppTheme.sizes.touchTarget)
        .clickable {}
        .semantics {
          contentDescription = tag
          if (isListItem) collectionItemInfo = CollectionItemInfo(index, 1, 0, 1)
        }
        .testTag(tag)
    Box(modifier)
  }

  @Test
  fun `a word split by a narrow text width is reported`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) { Box(Modifier.width(20.dp)) { Text("Connection test") } }
      }
    }
    val failure = runCatching { compose.assertNoMidWordLineBreaks() }.exceptionOrNull()
    assertNotNull("a split word was accepted", failure)
    assertTrue(failure!!.message!!.contains("Connection"))
  }

  @Test
  fun `a break at a space passes the mid-word guard`() {
    compose.setContent {
      AppTheme { Surface { Box(Modifier.width(40.dp)) { Text("Test connection") } } }
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `a break after an existing hyphen passes the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) { Box(Modifier.width(40.dp)) { Text("long-term") } }
      }
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `a word wider than the screen passes the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(40.dp)) {
            Text("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz")
          }
        }
      }
    }
    compose.assertNoMidWordLineBreaks()
  }

  /** A URL keeps every character when it breaks at a slash, so that is not a mid-word break. */
  @Test
  fun `a URL broken at a slash passes the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) {
          Box(Modifier.width(200.dp)) { Text("https://api.anthropic.com/v1/") }
        }
      }
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `a URL broken before a query delimiter passes the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) {
          Box(Modifier.width(240.dp)) {
            Text("https://api.example.com/v1?model=test&limit=10")
          }
        }
      }
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `a plain word broken mid-word still fails the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) { Box(Modifier.width(40.dp)) { Text("Conversation") } }
      }
    }
    val failure = runCatching { compose.assertNoMidWordLineBreaks() }.exceptionOrNull()
    assertNotNull("a split plain word was accepted", failure)
    assertTrue(failure!!.message!!.contains("Conversation"))
  }

  @Test
  fun `a clipped faded segment passes the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(80.dp)) {
            Text(
              "https://openrouter.example.com",
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Clip,
              modifier = Modifier.fadeOverflow(true, FadeOverflowOrientation.End),
            )
          }
        }
      }
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `a break inside a short url segment is reported`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) { Box(Modifier.width(20.dp)) { Text("api.example.com") } }
      }
    }
    val failure = runCatching { compose.assertNoMidWordLineBreaks() }.exceptionOrNull()
    assertNotNull("a split url segment was accepted", failure)
    assertTrue(failure!!.message!!.contains("example"))
  }

  @Test
  fun `a mid-word break in island row supporting text is reported`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          Box(Modifier.fillMaxSize()) {
            Box(Modifier.width(120.dp)) {
              IslandRow(
                headline = "Note",
                supporting = "longunbreakablesupportingtextwordthatislongerthantherow",
              )
            }
          }
        }
      }
    }
    compose.waitForIdle()
    val failure = runCatching { compose.assertNoMidWordLineBreaks() }.exceptionOrNull()
    assertNotNull("a split supporting word was accepted", failure)
    assertTrue(failure!!.message!!.contains("longunbreakablesupportingtextword"))
  }

  @Test
  fun `a whole-word wrap in island row supporting text passes`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          Box(Modifier.fillMaxSize()) {
            Box(Modifier.width(160.dp)) {
              IslandRow(headline = "Note", supporting = "Short words wrap cleanly here")
            }
          }
        }
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `bare text in an island row is reported`() {
    compose.setContent {
      AppTheme {
        Surface { IslandGroup(title = null) { row("status") { Text("Location unavailable") } } }
      }
    }
    val failure = runCatching { compose.assertIslandContentInset() }.exceptionOrNull()
    assertNotNull("bare text at the island edge was accepted", failure)
    assertTrue(failure!!.message!!.contains("Location unavailable"))
  }

  @Test
  fun `a bare text field in an island row is reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          IslandGroup(title = null) {
            row("query") { OutlinedTextField(value = "", onValueChange = {}, singleLine = true) }
          }
        }
      }
    }
    val failure = runCatching { compose.assertIslandContentInset() }.exceptionOrNull()
    assertNotNull("a text field at the island edge was accepted", failure)
  }

  @Test
  fun `an island row keeps the content inset`() {
    compose.setContent {
      AppTheme {
        Surface {
          IslandGroup(title = null) { row("value") { IslandRow(headline = "Location set") } }
        }
      }
    }
    compose.assertIslandContentInset()
  }

  @Test
  fun `a padded content row keeps the content inset`() {
    compose.setContent {
      AppTheme {
        Surface {
          IslandGroup(title = null) {
            contentRow("status") {
              Text(
                "Location unavailable",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
    compose.assertIslandContentInset()
  }

  @Test
  fun `assertScreenLayout checks the island content inset`() {
    compose.setContent {
      AppTheme {
        Surface { IslandGroup(title = null) { row("status") { Text("Location unavailable") } } }
      }
    }
    val failure = runCatching { compose.assertScreenLayout() }.exceptionOrNull()
    assertNotNull("assertScreenLayout did not check island rows", failure)
    assertTrue(failure!!.message!!.contains("Location unavailable"))
  }

  @Test
  fun `a row without an anchor is reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          IslandGroup(title = null) {
            row("duration") { IslandRow(headline = "Duration") }
            row("note") {
              IslandRow(
                headline = "Note",
                leadingContent = {
                  ShapedIcon(Icons.Default.Settings, modifier = Modifier.islandRowAnchor())
                },
              )
            }
          }
        }
      }
    }
    compose.waitForIdle()
    val failure = runCatching { compose.assertIslandRowAnchors() }.exceptionOrNull()
    assertNotNull("a bare row was accepted", failure)
    assertTrue(failure!!.message!!.contains("Duration"))
  }

  @Test
  fun `anchored rows share one text start`() {
    compose.setContent {
      AppTheme {
        Surface {
          IslandGroup(title = null) {
            listOf("Duration", "Note").forEach { label ->
              row(label) {
                IslandRow(
                  headline = label,
                  leadingContent = {
                    ShapedIcon(Icons.Default.Settings, modifier = Modifier.islandRowAnchor())
                  },
                )
              }
            }
          }
        }
      }
    }
    compose.waitForIdle()
    compose.assertIslandRowAnchors()
  }

  @Test
  fun `anchored rows with different text starts are reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          IslandGroup(title = null) {
            row("wide") {
              IslandRow(
                headline = "Duration",
                leadingContent = {
                  ShapedIcon(Icons.Default.Settings, modifier = Modifier.islandRowAnchor())
                },
                modifier = Modifier.testTag("wide-row"),
              )
            }
            row("narrow") {
              IslandRow(
                headline = "Note",
                leadingContent = {
                  Box(Modifier.size(AppTheme.spacing.xl).islandRowAnchor())
                },
                modifier = Modifier.testTag("narrow-row"),
              )
            }
          }
        }
      }
    }
    compose.waitForIdle()
    val failure = runCatching {
      compose.assertAnchoredRows("wide-row", "narrow-row")
    }
      .exceptionOrNull()
    assertNotNull("rows with different text starts were accepted", failure)
    assertTrue(
      "unexpected failure: ${failure?.message}",
      failure!!.message!!.contains("headlines start at different x values"),
    )
  }
}
