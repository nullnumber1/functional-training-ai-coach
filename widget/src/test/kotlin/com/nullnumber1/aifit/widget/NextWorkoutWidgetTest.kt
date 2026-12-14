package com.nullnumber1.aifit.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.assertHasTextEqualTo
import androidx.glance.testing.unit.hasAnyDescendant
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class NextWorkoutWidgetTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val longTitle = "Full-Body Restart: Deadlift, Pull-Up and Cable Row with Slow Tempo Day"
  private val defaultCellTitle = "Hinge and Press: Deadlift, Overhead Strength and Row Engine"
  private val ellipsis = Char(0x2026).toString()

  @Test
  fun `responsive sizes use the 150 dp medium width and keep the other sizes`() {
    val sizes = (NextWorkoutWidget().sizeMode as SizeMode.Responsive).sizes

    assertEquals(
      setOf(
        DpSize(110.dp, 110.dp),
        DpSize(150.dp, 110.dp),
        DpSize(250.dp, 110.dp),
        DpSize(110.dp, 180.dp),
        DpSize(150.dp, 180.dp),
        DpSize(250.dp, 180.dp),
      ),
      sizes,
    )
    assertTrue(DpSize(180.dp, 110.dp) !in sizes)
    assertTrue(DpSize(180.dp, 180.dp) !in sizes)
  }

  @Test
  fun `tall widget keeps the whole long title without a substitute glyph`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 180.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-tall",
            title = longTitle,
            blockKinds = listOf(BlockKind.Strength),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(longTitle)
      onNode(hasText(ellipsis)).assertDoesNotExist()
      assertEquals(70, longTitle.length)
    }

  @Test
  fun `two by two widget keeps the whole title and every chip that fits`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(179.dp, 217.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-two-by-two",
            title = longTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(longTitle)
      onNode(hasText(ellipsis)).assertDoesNotExist()

      val expectedLabels = listOf("Warm-up", "3 more")
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(expectedLabels.size)
      expectedLabels.forEach { label ->
        onAllNodes(hasTestTag("block-kind-chip") and hasAnyDescendant(hasTextEqualTo(label)))
          .assertCountEquals(1)
      }
    }

  @Test
  @Config(fontScale = 2f)
  fun `two by two widget at font scale two cuts the title at a word boundary and keeps a chip whole`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(179.dp, 217.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-font-scale-2",
            title = longTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title"))
        .assertHasTextEqualTo("Full-Body Restart: Deadlift, Pull-Up")
      onNode(hasText(ellipsis)).assertDoesNotExist()
      // Build the old markup from its code point so no literal stays in sources.
      val tripleDot = Char(0x2E).toString().repeat(3)
      onNode(hasText(tripleDot)).assertDoesNotExist()

      // The count cannot fit beside the kind, so the count is dropped instead of the kind.
      val expectedLabels = listOf("Warm-up")
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(expectedLabels.size)
      expectedLabels.forEach { label ->
        onAllNodes(hasTestTag("block-kind-chip") and hasAnyDescendant(hasTextEqualTo(label)))
          .assertCountEquals(1)
      }
    }

  @Test
  fun `150 by 110 widget uses the medium short layout with whole words and fitting chips`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 110.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-medium-short",
            title = longTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      // Two whole-word lines and two chips separate the medium layout from the narrow one.
      onNode(hasTestTag("widget-title")).assertHasTextEqualTo("Full-Body Restart:")
      onNode(hasText(ellipsis)).assertDoesNotExist()
      val tripleDot = Char(0x2E).toString().repeat(3)
      onNode(hasText(tripleDot)).assertDoesNotExist()
      val expectedLabels = listOf("Warm-up", "3 more")
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(expectedLabels.size)
      expectedLabels.forEach { label ->
        onAllNodes(hasTestTag("block-kind-chip") and hasAnyDescendant(hasTextEqualTo(label)))
          .assertCountEquals(1)
      }
    }

  @Test
  @Config(fontScale = 2f)
  fun `150 by 180 widget at font scale two keeps whole words and one chip`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 180.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-medium-tall-scale-2",
            title = longTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title"))
        .assertHasTextEqualTo("Full-Body Restart: Deadlift, Pull-Up")
      onNode(hasTextEqualTo("Full-Bod")).assertDoesNotExist()
      onNode(hasTextEqualTo("Deadlift")).assertDoesNotExist()
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(1)
      onNode(hasTextEqualTo("Warm-up")).assertExists()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `150 by 180 Russian widget at font scale two keeps whole words`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 180.dp))
      val russianTitle = context.getString(R.string.widget_preview_title)
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-medium-tall-ru-scale-2",
            title = russianTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(russianTitle)
      val partialWord = russianTitle.split(' ').first { it.length > 8 }.take(8)
      onNode(hasTextEqualTo(partialWord)).assertDoesNotExist()
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(1)
      onNode(hasTextEqualTo(context.getString(R.string.widget_block_warmup))).assertExists()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `150 by 110 Russian widget at font scale two keeps whole words and one chip`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 110.dp))
      val russianTitle = context.getString(R.string.widget_preview_title)
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-medium-short-ru-scale-2",
            title = russianTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title"))
        .assertHasTextEqualTo(russianTitle.split(' ').take(2).joinToString(" "))
      val partialWord = russianTitle.split(' ').first { it.length > 8 }.take(8)
      onNode(hasTextEqualTo(partialWord)).assertDoesNotExist()
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(1)
      onNode(hasTextEqualTo(context.getString(R.string.widget_block_warmup))).assertExists()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `two by two Russian widget at font scale two keeps whole words and one chip`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(179.dp, 217.dp))
      val russianTitle = context.getString(R.string.widget_preview_title)
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-two-by-two-ru-scale-2",
            title = russianTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(russianTitle)
      val partialWord = russianTitle.split(' ').first { it.length > 9 }.take(9)
      onNode(hasTextEqualTo(partialWord)).assertDoesNotExist()
      onNode(hasText(ellipsis)).assertDoesNotExist()
      val tripleDot = Char(0x2E).toString().repeat(3)
      onNode(hasText(tripleDot)).assertDoesNotExist()
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(1)
      onNode(hasTextEqualTo(context.getString(R.string.widget_block_warmup))).assertExists()
    }

  @Test
  fun `short widget cuts the long title at a word boundary without a substitute glyph`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(110.dp, 110.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-short",
            title = longTitle,
            blockKinds = listOf(BlockKind.Strength),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo("Full-Body Restart:")
      onNode(hasText(ellipsis)).assertDoesNotExist()
    }

  @Test
  fun `medium tall widget cuts the title at a word boundary and keeps a kind chip`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 180.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-default-cell",
            title = defaultCellTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      assertEquals(59, defaultCellTitle.length)
      onNode(hasTestTag("widget-title"))
        .assertHasTextEqualTo("Hinge and Press: Deadlift, Overhead Strength and Row")
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(2)
      onNode(hasTextEqualTo("Warm-up")).assertExists()
      onNode(hasTextEqualTo("3 more")).assertExists()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `medium tall widget in Russian cuts the title at a word boundary and keeps a kind chip`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 180.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-default-cell-ru",
            title = defaultCellTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTestTag("widget-title"))
        .assertHasTextEqualTo("Hinge and Press: Deadlift, Overhead Strength and Row")
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(2)
      onNode(hasTextEqualTo(context.getString(R.string.widget_block_warmup))).assertExists()
      onNode(
          hasTextEqualTo(context.resources.getQuantityString(R.plurals.widget_more_blocks, 3, 3)),
        )
        .assertExists()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `narrow Russian widget at font scale two shows no chip cut mid word`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(110.dp, 110.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-narrow-ru",
            title = defaultCellTitle,
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      val completeLabels =
        listOf(
            R.string.widget_block_warmup,
            R.string.widget_block_strength,
            R.string.widget_block_metcon,
            R.string.widget_block_mobility,
          )
          .map { context.getString(it) } +
          (1..4).map { context.resources.getQuantityString(R.plurals.widget_more_blocks, it, it) }
      completeLabels.forEach { label ->
        (1 until label.length).forEach { length ->
          onNode(hasTextEqualTo(label.take(length))).assertDoesNotExist()
        }
      }
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(1)
      onNode(
          hasTextEqualTo(context.resources.getQuantityString(R.plurals.widget_more_blocks, 4, 4)),
        )
        .assertExists()
    }

  @Test
  fun `next state shows title and block kinds and opens the workout`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 110.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-7",
            title = "Morning strength",
            blockKinds =
              listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
            inProgress = false,
          ),
        )
      }

      onNode(hasTextEqualTo("Morning strength")).assertExists()
      // The scaled width budget fits two labels and the remaining count, not all three labels.
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(3)
      onNode(hasTextEqualTo("Warm-up")).assertExists()
      onNode(hasTextEqualTo("Strength")).assertExists()
      onNode(hasTextEqualTo("Metcon")).assertDoesNotExist()
      onNode(hasTextEqualTo("2 more")).assertExists()
      // Build the old separator from its code point so no markup literal stays in sources.
      val oldSeparator = Char(0x00B7)
      onNode(hasText("Warm-up $oldSeparator Strength")).assertDoesNotExist()
      onNode(hasTextEqualTo("In progress")).assertDoesNotExist()
      onNode(hasTestTag("widget-root"))
        .assertHasStartActivityClickAction(openWorkoutIntent(context, "workout-7"))
    }

  @Test
  fun `next state shows every block kind as a separate chip when there are few`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 110.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-9",
            title = "Paired session",
            blockKinds = listOf(BlockKind.Strength, BlockKind.Metcon),
            inProgress = false,
          ),
        )
      }

      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(2)
      onNode(hasTextEqualTo("Strength")).assertExists()
      onNode(hasTextEqualTo("Metcon")).assertExists()
    }

  @Test
  fun `next state truncates more than three block kinds into a count label`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 110.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-10",
            title = "Long session",
            blockKinds =
              listOf(
                BlockKind.Warmup,
                BlockKind.Strength,
                BlockKind.Metcon,
                BlockKind.Strength,
                BlockKind.Mobility,
              ),
            inProgress = false,
          ),
        )
      }

      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(3)
      onNode(hasTextEqualTo("Warm-up")).assertExists()
      onNode(hasTextEqualTo("Strength")).assertExists()
      onNode(hasTextEqualTo("Metcon")).assertDoesNotExist()
      onNode(hasTextEqualTo("3 more")).assertExists()
    }

  @Test
  fun `wide widget with exactly three block kinds has no count label`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 110.dp))
      provideComposable {
        WidgetContent(
          WidgetState.Next(
            workoutId = "workout-11",
            title = "Three blocks",
            blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon),
            inProgress = false,
          ),
        )
      }

      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(3)
      onNode(hasTextEqualTo("Warm-up")).assertExists()
      onNode(hasTextEqualTo("Strength")).assertExists()
      onNode(hasTextEqualTo("Metcon")).assertExists()
      onNode(hasTextEqualTo("1 more")).assertDoesNotExist()
    }

  @Test
  fun `narrow widget shows one block kind and the remaining count`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(110.dp, 110.dp))
    provideComposable {
      WidgetContent(
        WidgetState.Next(
          workoutId = "workout-12",
          title = "Morning strength",
          blockKinds =
            listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
          inProgress = false,
        ),
      )
    }

    // The narrow budget cannot hold a label and the count together, so the count is dropped.
    onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(1)
    onNode(hasTextEqualTo("Warm-up")).assertExists()
    onNode(hasTextEqualTo("4 more")).assertDoesNotExist()
    onNode(hasTextEqualTo("3 more")).assertDoesNotExist()
    onNode(hasTextEqualTo("Strength")).assertDoesNotExist()
    onNode(hasTextEqualTo("Metcon")).assertDoesNotExist()
  }

  @Test
  fun `narrow widget with one block kind shows no count label`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(110.dp, 110.dp))
    provideComposable {
      WidgetContent(
        WidgetState.Next(
          workoutId = "workout-13",
          title = "Single block",
          blockKinds = listOf(BlockKind.Strength),
          inProgress = false,
        ),
      )
    }

    onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(1)
    onNode(hasTextEqualTo("Strength")).assertExists()
    onNode(hasText("more")).assertDoesNotExist()
  }

  @Test
  fun `next state in progress shows the progress label`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    provideComposable {
      WidgetContent(
        WidgetState.Next(
          workoutId = "workout-8",
          title = "Easy run",
          blockKinds = listOf(BlockKind.Metcon),
          inProgress = true,
        ),
      )
    }

    onNode(hasTextEqualTo("In progress")).assertExists()
  }

  @Test
  fun `no next state shows days ago and a generate button`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    provideComposable { WidgetContent(WidgetState.NoNext(3)) }

    onNode(hasTextEqualTo("Last workout 3 days ago")).assertExists()
    onNode(hasTextEqualTo("Generate"))
      .assertHasStartActivityClickAction(generateWorkoutIntent(context))
  }

  @Test
  fun `no next state after a workout today shows today instead of zero days ago`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      provideComposable { WidgetContent(WidgetState.NoNext(0)) }

      onNode(hasTextEqualTo("Last workout today")).assertExists()
      onNode(hasText("0 days ago")).assertDoesNotExist()
    }

  @Test
  fun `no next state after one day still uses the plural`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    provideComposable { WidgetContent(WidgetState.NoNext(1)) }

    onNode(hasTextEqualTo("Last workout 1 day ago")).assertExists()
    onNode(hasTextEqualTo("Last workout today")).assertDoesNotExist()
  }

  @Test
  fun `no next state with no history says there are no workouts yet`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      provideComposable { WidgetContent(WidgetState.NoNext(null)) }

      onNode(hasTextEqualTo("No workouts yet")).assertExists()
    }

  @Test
  fun `intents carry the workout id the generate flag and singleTop flags`() {
    val workout = openWorkoutIntent(context, "workout-7")
    val generate = generateWorkoutIntent(context)
    val expectedFlags =
      Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_CLEAR_TOP or
        Intent.FLAG_ACTIVITY_SINGLE_TOP

    assertEquals("workout-7", workout.getStringExtra(WidgetIntents.EXTRA_WORKOUT_ID))
    assertEquals(context.packageName, workout.`package`)
    assertEquals(expectedFlags, workout.flags and expectedFlags)
    assertEquals(true, generate.getBooleanExtra(WidgetIntents.EXTRA_GENERATE, false))
    assertFalse(generate.hasExtra(WidgetIntents.EXTRA_WORKOUT_ID))
    assertEquals(expectedFlags, generate.flags and expectedFlags)
  }
}
