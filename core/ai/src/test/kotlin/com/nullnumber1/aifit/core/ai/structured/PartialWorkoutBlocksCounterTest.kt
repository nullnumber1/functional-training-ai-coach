package com.nullnumber1.aifit.core.ai.structured

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private fun sampleBlock(
  kind: BlockKind,
  format: BlockFormat,
  note: String? = null,
  withNewExercise: Boolean = false,
): Block =
  Block(
    kind = kind,
    format = format,
    timer =
      TimerSpec(
        durationSec = 300,
        timeCapSec = null,
        intervalSec = 60,
        workSec = 40,
        restSec = 20,
        rounds = 5,
      ),
    items =
      listOf(
        Item(
          exerciseId = if (withNewExercise) null else "squat",
          newExercise =
            if (withNewExercise) {
              NewExercise(
                name = "Tempo split squat",
                pattern = MovementPattern.Squat,
                equipment = listOf(Equipment.Barbell, Equipment.Kettlebell),
                description = "Controlled eccentric with {braces} and [brackets].",
              )
            } else {
              null
            },
          sets = 3,
          reps = 8,
          timeSec = null,
          distanceM = null,
          calories = null,
          load = Load(kg = 60.0, rpe = null, percent1rm = null),
          restSec = 90,
          note = note,
        ),
      ),
    note = note,
  )

private fun planWithBlocks(
  blocks: List<Block>,
  title: String = "Strength session",
  rationale: String = "Balanced stimulus across movement patterns.",
): WorkoutPlan =
  WorkoutPlan(
    title = title,
    rationale = rationale,
    estimatedMinutes = 40,
    blocks = blocks,
  )

private fun expectedBlockEndIndices(planJson: String, blocks: List<Block>): List<Int> {
  val marker = "\"blocks\":["
  val blocksStart = planJson.indexOf(marker)
  check(blocksStart >= 0) { "missing blocks array in $planJson" }
  var cursor = blocksStart + marker.length
  return blocks.map { block ->
    val encoded = Json.encodeToString(block)
    val start = planJson.indexOf(encoded, cursor)
    check(start >= 0) { "missing encoded block from index $cursor" }
    val end = start + encoded.length - 1
    cursor = end + 1
    end
  }
}

private fun incrementIndicesCharByChar(text: String): Pair<Int, List<Int>> {
  val counter = PartialWorkoutBlocksCounter()
  val indices = mutableListOf<Int>()
  var previous = 0
  text.forEachIndexed { index, ch ->
    val current = counter.feed(ch.toString())
    if (current > previous) {
      assertEquals(previous + 1, current, "unexpected jump at index $index")
      assertEquals('}', ch, "incremented on non-closing-brace char at index $index")
      indices += index
      previous = current
    }
  }
  assertEquals(previous, counter.completedBlocks)
  return counter.completedBlocks to indices
}

class PartialWorkoutBlocksCounterTest {

  @Test
  fun `char by char and chunked feeds count 0 1 2 and 4 blocks on exact closing braces`() {
    val allBlocks =
      listOf(
        sampleBlock(BlockKind.Warmup, BlockFormat.Flow, note = "easy start"),
        sampleBlock(BlockKind.Strength, BlockFormat.Sets, withNewExercise = true),
        sampleBlock(BlockKind.Metcon, BlockFormat.Amrap, note = "steady pace"),
        sampleBlock(BlockKind.Mobility, BlockFormat.Flow, note = "cool down"),
      )

    listOf(0, 1, 2, 4).forEach { count ->
      val plan = planWithBlocks(allBlocks.take(count))
      val json = Json.encodeToString(plan)
      val expectedIndices = expectedBlockEndIndices(json, plan.blocks)

      val (total, actualIndices) = incrementIndicesCharByChar(json)
      assertEquals(count, total, "char-by-char count for $count blocks")
      assertEquals(expectedIndices, actualIndices, "increment indices for $count blocks")

      listOf(3, 7, 19, 64).forEach { chunkSize ->
        val chunkedCounter = PartialWorkoutBlocksCounter()
        json.chunked(chunkSize).forEach { chunkedCounter.feed(it) }
        assertEquals(count, chunkedCounter.completedBlocks, "chunk size $chunkSize for $count")
      }
    }
  }

  @Test
  fun `braces escapes and blocks tokens inside string values do not cause false positives`() {
    val trickyBlocks =
      listOf(
        sampleBlock(
          BlockKind.Strength,
          BlockFormat.Sets,
          note = """Keep "blocks":[{}] and { } [ ] and trailing backslash \""",
          withNewExercise = true,
        ),
        sampleBlock(
          BlockKind.Metcon,
          BlockFormat.Intervals,
          note = """Quote \"}][{\" inside string and \\""",
        ),
      )
    val plan =
      planWithBlocks(
        blocks = trickyBlocks,
        title = "blocks",
        rationale = """Contains "blocks":[{},{}] plus {nested} and ends with \""",
      )
    val json = Json.encodeToString(plan)
    val expectedIndices = expectedBlockEndIndices(json, plan.blocks)

    val (total, actualIndices) = incrementIndicesCharByChar(json)
    assertEquals(2, total)
    assertEquals(expectedIndices, actualIndices)
  }

  @Test
  fun `similar root keys and nested blocks fields before root blocks are ignored`() {
    val json =
      """
      {
        "title": "blocks",
        "block": [{}],
        "blocksExtra": [{}, {}],
        "meta": {"blocks": [{}, {}]},
        "blocks": [{"kind": "warmup"}, {"kind": "strength"}]
      }
      """
        .trimIndent()

    val (total, indices) = incrementIndicesCharByChar(json)
    assertEquals(2, total)
    assertEquals(2, indices.size)
  }

  @Test
  fun `deltas split mid string mid escape sequence and across blocks key stay accurate`() {
    val counter = PartialWorkoutBlocksCounter()
    val json =
      """{"title":"say \"blocks\":[{}]\"", "note":"end\\","blocks":""" +
        """[{"note":"mid\" } {\"blocks\":[{}]"},""" +
        """{"timer":{"rounds":3},"items":[{"load":{"kg":50.0}}]}]}"""
    val parsed = Json.parseToJsonElement(json).jsonObject
    assertEquals(2, parsed.getValue("blocks").jsonArray.size)

    val cut1 = json.indexOf("""\"blocks""") + 1
    val cut2 = json.indexOf("""\\""") + 1
    val cut3 = json.indexOf(""""blocks":[{""") + 4
    val cut4 = json.indexOf("""mid\""") + 4
    val cut5 = json.indexOf("""},{"timer""") + 2
    val deltas =
      listOf(
        json.substring(0, cut1),
        json.substring(cut1, cut2),
        json.substring(cut2, cut3),
        json.substring(cut3, cut4),
        json.substring(cut4, cut5),
        json.substring(cut5),
      )
    assertTrue(deltas[0].endsWith('\\') && deltas[1].startsWith('"'))
    assertTrue(deltas[1].endsWith('\\') && deltas[2].startsWith('\\'))
    assertTrue(deltas[2].endsWith("blo") && deltas[3].startsWith("cks"))
    assertTrue(deltas[3].endsWith('\\') && deltas[4].startsWith('"'))

    val counts = deltas.map { counter.feed(it) }
    assertEquals(listOf(0, 0, 0, 0, 1, 2), counts)
    assertEquals(2, counter.completedBlocks)
  }

  @Test
  fun `markdown json fence and prose preamble and trailer count accurately`() {
    val plan =
      planWithBlocks(
        listOf(
          sampleBlock(BlockKind.Warmup, BlockFormat.Flow),
          sampleBlock(BlockKind.Strength, BlockFormat.Sets, withNewExercise = true),
        ),
      )
    val json = Json.encodeToString(plan)
    val fenced =
      """
      Here is your "plan" with [notes]:
      ```json
      $json
      ```
      Trailing text {"blocks":[{}]} is ignored after root closes.
      """
        .trimIndent()

    val offset = fenced.indexOf(json)
    val expectedIndices = expectedBlockEndIndices(json, plan.blocks).map { it + offset }

    val (total, actualIndices) = incrementIndicesCharByChar(fenced)
    assertEquals(2, total)
    assertEquals(expectedIndices, actualIndices)
  }

  @Test
  fun `reset clears count and parser state from any mid stream position`() {
    val plan =
      planWithBlocks(
        listOf(
          sampleBlock(BlockKind.Warmup, BlockFormat.Flow),
          sampleBlock(BlockKind.Strength, BlockFormat.Sets),
        ),
      )
    val validJson = Json.encodeToString(plan)
    val counter = PartialWorkoutBlocksCounter()

    val dirtyPrefixes =
      listOf(
        validJson,
        """{"blocks":[{"note":"unterminated \""",
        """{"blo""",
        """{"blocks":[{"kind":"warmup"},{"kind":"strength"""",
        """{"blocks": """,
      )

    dirtyPrefixes.forEach { prefix ->
      counter.feed(prefix)
      counter.reset()
      assertEquals(0, counter.completedBlocks, "completedBlocks after reset from: $prefix")
      assertEquals(2, counter.feed(validJson), "recount after reset from: $prefix")
      counter.reset()
    }
  }

  @Test
  fun `malformed garbage and truncated inputs never throw and count only closed blocks`() {
    val cases =
      listOf(
        "" to 0,
        "plain text without json" to 0,
        "}}}]]][[[" to 0,
        """{"blocks":[{"note":"unterminated""" to 0,
        """{"blocks":[{"note":"dangling escape \""" to 0,
        """{"blocks":[{"kind":"warmup"},{"kind":"strength","note":"cut""" to 1,
        """{"blocks":null}""" to 0,
        """{"blocks":{"not":"array"}}""" to 0,
        """{"blocks":[[{}]]}""" to 0,
        """{"blocks":[{}]}}]]}""" to 1,
        """{"blocks":[{ ] }]}""" to 0,
        """{"blocks" , "blocks": [{}]}""" to 1,
      )

    cases.forEach { (input, expected) ->
      val counter = PartialWorkoutBlocksCounter()
      assertEquals(expected, counter.feed(input), "whole input: $input")
      counter.reset()
      input.forEach { ch -> counter.feed(ch.toString()) }
      assertEquals(expected, counter.completedBlocks, "char-by-char input: $input")
    }
  }
}
