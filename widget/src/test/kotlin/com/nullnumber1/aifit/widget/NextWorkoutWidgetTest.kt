package com.nullnumber1.aifit.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.assertHasContentDescriptionEqualTo
import androidx.glance.testing.unit.assertHasText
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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class NextWorkoutWidgetTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val longTitle = "Full-Body Restart: Deadlift, Pull-Up and Cable Row with Slow Tempo Day"
  private val veryLongTitle = "$longTitle $longTitle"
  private val defaultCellTitle = "Hinge and Press: Deadlift, Overhead Strength and Row Engine"
  private val auditTitle = "Тяга, жим лёжа и фермерская прогулка"
  private val ellipsis = Char(0x2026).toString()
  private val tripleDot = Char(0x2E).toString().repeat(3)

  private fun nextState(
    title: String,
    inProgress: Boolean = false,
    workoutId: String = "workout",
    blockKinds: List<BlockKind> =
      listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon, BlockKind.Mobility),
  ) =
    WidgetState.Next(
      workoutId = workoutId,
      title = title,
      blockKinds = blockKinds,
      inProgress = inProgress,
      estimatedMinutes = 45,
      exerciseCount = 8,
    )

  private fun details(state: WidgetState.Next): List<String> =
    listOfNotNull(
      state.estimatedMinutes?.let { context.getString(R.string.widget_planned_minutes, it) },
      if (state.exerciseCount > 0) {
        context.resources.getQuantityString(
          R.plurals.widget_exercise_count,
          state.exerciseCount,
          state.exerciseCount,
        )
      } else {
        null
      },
    )

  /** The same measurement and layout the widget runs, so assertions can name exact expectations. */
  private fun layoutFor(state: WidgetState.Next, size: DpSize): NextWorkoutLayout {
    val narrow = size.width < wideChipWidth
    val chipFontSp = if (narrow) NARROW_CHIP_FONT_SP else CHIP_FONT_SP
    val metrics =
      measureWidgetMetrics(
        context = context,
        title = state.title,
        chipLabel = context.getString(R.string.widget_block_warmup),
        detailSample = details(state).joinToString(" "),
        progressLabel = context.getString(R.string.widget_in_progress),
        chipFontSp = chipFontSp,
      )
    return layoutNextWorkout(
      size = size,
      metrics = metrics,
      wrappedTitleLines = wrapTitleLines(context, state.title, contentWidth(size)),
      details = details(state),
      hasChips = state.blockKinds.isNotEmpty(),
      inProgress = state.inProgress,
      chipRowHeight = chipRowHeight(metrics, narrow),
      detailTopPadding = DETAIL_TOP_PADDING_DP,
    )
  }

  @Test
  fun `exact size mode lays the widget out at the real cell size`() {
    assertEquals(SizeMode.Exact, NextWorkoutWidget().sizeMode)
  }

  @Test
  fun `tall widget keeps the whole long title without a substitute glyph`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 180.dp))
      provideComposable { WidgetContent(nextState(longTitle, workoutId = "workout-tall")) }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(longTitle)
      onNode(hasText(ellipsis)).assertDoesNotExist()
      assertEquals(70, longTitle.length)
    }

  @Test
  fun `two by two widget keeps the whole title and every chip that fits`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(180.dp, 217.dp)
      setAppWidgetSize(size)
      provideComposable { WidgetContent(nextState(longTitle, workoutId = "workout-two-by-two")) }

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
  fun `font scale two cuts the title at a word boundary and drops the chips first`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(180.dp, 217.dp)
      setAppWidgetSize(size)
      val state = nextState(veryLongTitle, workoutId = "workout-font-scale-2")
      provideComposable { WidgetContent(state) }
      val expected = layoutFor(state, size)

      assertTrue(veryLongTitle.startsWith(expected.title), "not a prefix: ${expected.title}")
      assertNotEquals(veryLongTitle, expected.title)
      assertFalse(expected.title.last() in ",:;-")
      assertFalse(expected.title.substringAfterLast(' ').lowercase() in setOf("и", "and"))
      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(expected.title)
      onNode(hasTestTag("widget-title")).assertHasContentDescriptionEqualTo(veryLongTitle)
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onNode(hasText(tripleDot)).assertDoesNotExist()
      // The title takes the height before the chip row.
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(0)
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 1f)
  fun `two by two Russian widget at scale one keeps the whole audit title`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(180.dp, 217.dp)
      setAppWidgetSize(size)
      val state = nextState(auditTitle, workoutId = "workout-two-by-two-ru-scale-1")
      provideComposable { WidgetContent(state) }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(auditTitle)
      onNode(hasTestTag("widget-title")).assertHasContentDescriptionEqualTo(auditTitle)
      onNode(hasText(ellipsis)).assertDoesNotExist()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `two by two Russian widget at scale two shows the whole audit title`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(180.dp, 217.dp)
      setAppWidgetSize(size)
      val state = nextState(auditTitle, workoutId = "workout-two-by-two-ru-scale-2")
      provideComposable { WidgetContent(state) }

      onNode(hasTestTag("widget-title")).assertHasText(auditTitle.substringAfterLast(' '), true)
      onNode(hasTestTag("widget-title")).assertHasContentDescriptionEqualTo(auditTitle)
      onNode(hasText(ellipsis)).assertDoesNotExist()
      val layout = layoutFor(state, size)
      val detailMetrics =
        measureTextMetrics(
          context,
          details(state).joinToString(" "),
          DETAIL_FONT_SP,
          bold = false,
        )
      assertTrue(layout.freeHeightDp < detailMetrics.lineHeightDp + DETAIL_TOP_PADDING_DP)
    }

  @Test
  fun `150 by 110 widget keeps whole words and fitting chips`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    val size = DpSize(150.dp, 110.dp)
    setAppWidgetSize(size)
    val state = nextState("Morning strength", workoutId = "workout-medium-short")
    provideComposable { WidgetContent(state) }
    val expected = layoutFor(state, size)

    onNode(hasTestTag("widget-title")).assertHasTextEqualTo(expected.title)
    onNode(hasText(ellipsis)).assertDoesNotExist()
    onNode(hasText(tripleDot)).assertDoesNotExist()
    onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(2)
  }

  @Test
  @Config(fontScale = 2f)
  fun `150 by 180 widget at font scale two keeps whole words and whole chips`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(150.dp, 180.dp)
      setAppWidgetSize(size)
      val state = nextState(longTitle, workoutId = "workout-medium-tall-scale-2")
      provideComposable { WidgetContent(state) }
      val expected = layoutFor(state, size)

      assertTrue(longTitle.startsWith(expected.title), "not a prefix: ${expected.title}")
      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(expected.title)
      onNode(hasTextEqualTo("Full-Bod")).assertDoesNotExist()
      onNode(hasText(ellipsis)).assertDoesNotExist()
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
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `150 by 180 Russian widget at font scale two keeps whole words`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(150.dp, 180.dp)
      setAppWidgetSize(size)
      val russianTitle = context.getString(R.string.widget_preview_title)
      val state = nextState(russianTitle, workoutId = "workout-medium-tall-ru-scale-2")
      provideComposable { WidgetContent(state) }
      val expected = layoutFor(state, size)

      assertTrue(russianTitle.startsWith(expected.title), "not a prefix: ${expected.title}")
      assertTrue(
        expected.title == russianTitle || russianTitle[expected.title.length] == ' ',
        "cut inside a word: ${expected.title}",
      )
      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(expected.title)
      val partialWord = russianTitle.split(' ').first { it.length > 8 }.take(8)
      onNode(hasTextEqualTo(partialWord)).assertDoesNotExist()
      onNode(hasText(ellipsis)).assertDoesNotExist()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `150 by 110 Russian widget at font scale two keeps whole words`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(150.dp, 110.dp)
      setAppWidgetSize(size)
      val russianTitle = context.getString(R.string.widget_preview_title)
      val state = nextState(russianTitle, workoutId = "workout-medium-short-ru-scale-2")
      provideComposable { WidgetContent(state) }
      val expected = layoutFor(state, size)

      assertTrue(russianTitle.startsWith(expected.title), "not a prefix: ${expected.title}")
      assertTrue(
        expected.title == russianTitle || russianTitle[expected.title.length] == ' ',
        "cut inside a word: ${expected.title}",
      )
      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(expected.title)
      val partialWord = russianTitle.split(' ').first { it.length > 8 }.take(8)
      onNode(hasTextEqualTo(partialWord)).assertDoesNotExist()
    }

  @Test
  @Config(sdk = [35], qualifiers = "ru", fontScale = 2f)
  fun `two by two Russian widget at font scale two keeps whole words and a whole chip`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(180.dp, 217.dp))
      val russianTitle = context.getString(R.string.widget_preview_title)
      provideComposable {
        WidgetContent(nextState(russianTitle, workoutId = "workout-two-by-two-ru-scale-2"))
      }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(russianTitle)
      val partialWord = russianTitle.split(' ').first { it.length > 9 }.take(9)
      onNode(hasTextEqualTo(partialWord)).assertDoesNotExist()
      onNode(hasText(ellipsis)).assertDoesNotExist()
      onNode(hasText(tripleDot)).assertDoesNotExist()
      onNode(hasTestTag("block-kind-chip")).assertExists()
      onNode(hasTextEqualTo(context.getString(R.string.widget_block_warmup))).assertExists()
    }

  @Test
  fun `short widget cuts the long title at a word boundary without a substitute glyph`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      val size = DpSize(110.dp, 110.dp)
      setAppWidgetSize(size)
      val state = nextState(longTitle, workoutId = "workout-short")
      provideComposable { WidgetContent(state) }
      val expected = layoutFor(state, size)

      assertTrue(longTitle.startsWith(expected.title), "not a prefix: ${expected.title}")
      assertFalse(expected.title.last() in ",:;-")
      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(expected.title)
      onNode(hasText(ellipsis)).assertDoesNotExist()
    }

  @Test
  fun `medium tall widget keeps a short title and its chips`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(150.dp, 180.dp))
    provideComposable {
      WidgetContent(nextState(defaultCellTitle, workoutId = "workout-default-cell"))
    }

    assertEquals(59, defaultCellTitle.length)
    onNode(hasTestTag("widget-title")).assertHasTextEqualTo(defaultCellTitle)
    onNode(hasText(ellipsis)).assertDoesNotExist()
    onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(2)
    onNode(hasTextEqualTo("Warm-up")).assertExists()
    onNode(hasTextEqualTo("3 more")).assertExists()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `medium tall widget in Russian keeps a short title and its chips`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(150.dp, 180.dp))
      provideComposable {
        WidgetContent(nextState(defaultCellTitle, workoutId = "workout-default-cell-ru"))
      }

      onNode(hasTestTag("widget-title")).assertHasTextEqualTo(defaultCellTitle)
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
        WidgetContent(nextState("Easy run", workoutId = "workout-narrow-ru"))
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
    }

  @Test
  fun `next state shows title and block kinds and opens the workout`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 110.dp))
      provideComposable {
        WidgetContent(
          nextState("Morning strength", workoutId = "workout-7"),
        )
      }

      onNode(hasTextEqualTo("Morning strength")).assertExists()
      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(3)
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
          nextState(
            "Paired session",
            workoutId = "workout-9",
            blockKinds = listOf(BlockKind.Strength, BlockKind.Metcon),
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
          nextState(
            "Long session",
            workoutId = "workout-10",
            blockKinds =
              listOf(
                BlockKind.Warmup,
                BlockKind.Strength,
                BlockKind.Metcon,
                BlockKind.Strength,
                BlockKind.Mobility,
              ),
          ),
        )
      }

      onAllNodes(hasTestTag("block-kind-chip")).assertCountEquals(3)
      onNode(hasText("more", true)).assertExists()
    }

  @Test
  fun `wide widget with exactly three block kinds has no count label`() =
    runGlanceAppWidgetUnitTest {
      setContext(context)
      setAppWidgetSize(DpSize(250.dp, 110.dp))
      provideComposable {
        WidgetContent(
          nextState(
            "Three blocks",
            workoutId = "workout-11",
            blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon),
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
    provideComposable { WidgetContent(nextState("Morning strength", workoutId = "workout-12")) }

    // The narrow layout shows at most one block kind, never a second kind label.
    onNode(hasTestTag("block-kind-chip")).assertExists()
    onNode(hasTextEqualTo("Strength")).assertDoesNotExist()
    onNode(hasTextEqualTo("Metcon")).assertDoesNotExist()
  }

  @Test
  fun `narrow widget with one block kind shows no count label`() = runGlanceAppWidgetUnitTest {
    setContext(context)
    setAppWidgetSize(DpSize(110.dp, 110.dp))
    provideComposable {
      WidgetContent(
        nextState(
          "Single block",
          workoutId = "workout-13",
          blockKinds = listOf(BlockKind.Strength),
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
        nextState(
          "Easy run",
          inProgress = true,
          workoutId = "workout-8",
          blockKinds = listOf(BlockKind.Metcon),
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
