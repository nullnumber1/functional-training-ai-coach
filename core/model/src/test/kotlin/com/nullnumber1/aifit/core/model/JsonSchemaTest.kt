package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class JsonSchemaTest {

  private val schema = workoutPlanSchema(SchemaDialect.Anthropic)
  private val openAiSchema = workoutPlanSchema(SchemaDialect.OpenAiStrict)
  private val snapshotDir = System.getProperty("aifit.updateSchemaSnapshot")
  private val prettyJson = Json { prettyPrint = true }

  @Test
  fun `every object is strict and requires only declared properties`() {
    walkObjects(schema) { node ->
      val props = node.getValue("properties").jsonObject.keys
      val required = node.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet()
      assertTrue(props.containsAll(required), "$required is not a subset of $props")
      assertEquals("false", node.getValue("additionalProperties").jsonPrimitive.content)
    }
    val rootRequired =
      schema.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet()
    assertEquals(setOf("title", "rationale", "estimatedMinutes", "blocks"), rootRequired)
  }

  @Test
  fun `openai strict requires every property of every object`() {
    // Ratchet: an object that omits any property would get HTTP 400 from OpenAI strict mode.
    var visited = 0
    walkObjects(openAiSchema) { node ->
      visited++
      val props = node.getValue("properties").jsonObject.keys
      val required = node.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet()
      assertEquals(props, required, "${node["type"]}: required does not match properties")
      assertEquals("false", node.getValue("additionalProperties").jsonPrimitive.content)
    }
    assertEquals(6, visited)
  }

  @Test
  fun `nullable properties are optional without a null branch`() {
    val optional = JsonSchema.of(WithOptional.serializer())
    val props = optional["properties"]!!.jsonObject
    val note = props.getValue("note").jsonObject
    assertEquals("string", note["type"]!!.jsonPrimitive.content)
    assertTrue("anyOf" !in note)
    assertEquals(
      setOf("id"),
      optional["required"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet(),
    )
    val load = props.getValue("load").jsonObject
    assertEquals("false", load["additionalProperties"]!!.jsonPrimitive.content)
    assertTrue(load["required"]!!.jsonArray.isEmpty())
    assertEquals(
      "number",
      load["properties"]!!.jsonObject["kg"]!!.jsonObject["type"]!!.jsonPrimitive.content,
    )
  }

  @Test
  fun `anthropic union typed fields stay within the provider limit`() {
    // Anthropic rejects more than 16 fields with a union type. The limit only goes down; nullable
    // fields are optional in this dialect, so the current schema has none. OpenAI strict uses a
    // null branch per nullable field and is not subject to this cap.
    val limit = 16
    val found = unionFields(schema)
    assertTrue(found <= limit, "$found union fields exceed the limit of $limit")
  }

  @Test
  fun `openai strict types nullable primitives as a type array`() {
    val props =
      JsonSchema.of(WithOptional.serializer(), SchemaDialect.OpenAiStrict)["properties"]!!
        .jsonObject
    assertEquals(
      listOf("string", "null"),
      props.getValue("note").jsonObject.getValue("type").jsonArray.map { it.jsonPrimitive.content },
    )
    val required =
      JsonSchema.of(WithOptional.serializer(), SchemaDialect.OpenAiStrict)["required"]!!
        .jsonArray
        .map { it.jsonPrimitive.content }
        .toSet()
    assertEquals(setOf("id", "note", "load"), required)
  }

  @Test
  fun `openai strict types nullable objects and enums with anyOf`() {
    val optionalProps =
      JsonSchema.of(WithOptional.serializer(), SchemaDialect.OpenAiStrict)["properties"]!!
        .jsonObject
    val load = optionalProps.getValue("load").jsonObject
    assertTrue("anyOf" in load, load.toString())
    assertEquals(
      "null",
      load.getValue("anyOf").jsonArray[1].jsonObject["type"]!!.jsonPrimitive.content,
    )
    val props =
      JsonSchema.of(WithNullableEnum.serializer(), SchemaDialect.OpenAiStrict)["properties"]!!
        .jsonObject
    val pattern = props.getValue("pattern").jsonObject
    assertTrue("anyOf" in pattern, pattern.toString())
    assertEquals(
      "null",
      pattern.getValue("anyOf").jsonArray[1].jsonObject["type"]!!.jsonPrimitive.content,
    )
    assertTrue(
      "squat" in
        pattern.getValue("anyOf").jsonArray[0].jsonObject["enum"]!!.jsonArray.map {
          it.jsonPrimitive.content
        },
    )
  }

  @Test
  fun `optional fields are typed without null and enums use serial names`() {
    val block = schema["properties"]!!.jsonObject["blocks"]!!.jsonObject["items"]!!.jsonObject
    val note = block["properties"]!!.jsonObject["note"]!!.jsonObject
    assertEquals("string", note["type"]!!.jsonPrimitive.content)
    assertTrue("note" !in block["required"]!!.jsonArray.map { it.jsonPrimitive.content })
    val format = block["properties"]!!.jsonObject["format"]!!.jsonObject
    assertTrue("for_time" in format["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
  }

  @Test
  fun `schema matches the committed snapshot`() {
    // The schema is a contract with the model. Any change must be deliberate: regenerate the
    // snapshot with :core:model:updateSchemaSnapshot and review the diff.
    checkSnapshot("workout-plan.schema.json", schema)
  }

  @Test
  fun `openai strict schema matches its committed snapshot`() {
    checkSnapshot("workout-plan.openai-strict.schema.json", openAiSchema)
  }

  /**
   * Compares against the resource, or rewrites the source file when the update task set the path.
   */
  private fun checkSnapshot(name: String, actual: JsonElement) {
    val directory = snapshotDir
    if (directory != null) {
      java.io
        .File(directory, name)
        .writeText(prettyJson.encodeToString(JsonElement.serializer(), actual) + "\n")
      return
    }
    val expected = javaClass.getResource("/$name")!!.readText()
    assertEquals(Json.parseToJsonElement(expected), actual)
  }

  @Test
  fun `non class roots are rejected`() {
    assertFailsWith<IllegalArgumentException> { JsonSchema.of(String.serializer()) }
    assertFailsWith<IllegalArgumentException> { JsonSchema.of(ListSerializer(String.serializer())) }
    assertFailsWith<IllegalArgumentException> { JsonSchema.of(WorkoutPlan.serializer().nullable) }
  }

  @Serializable private data class WithInline(val id: ExerciseId, val ids: List<ExerciseId>)

  @Serializable private data class WithOptional(val id: String, val note: String?, val load: Load?)

  @Serializable private data class WithNullableEnum(val pattern: MovementPattern?)

  private fun walkObjects(element: JsonElement, visit: (JsonObject) -> Unit) {
    when (element) {
      is JsonObject -> {
        if ((element["type"] as? JsonPrimitive)?.content == "object") visit(element)
        element.values.forEach { walkObjects(it, visit) }
      }
      is JsonArray -> element.forEach { walkObjects(it, visit) }
      else -> Unit
    }
  }

  private fun unionFields(element: JsonElement): Int =
    when (element) {
      is JsonObject -> {
        val nullableUnion =
          element["anyOf"]?.jsonArray?.any { branch ->
            branch is JsonObject && branch["type"]?.jsonPrimitive?.content == "null"
          } == true
        (if (nullableUnion) 1 else 0) + element.values.sumOf(::unionFields)
      }
      is JsonArray -> element.sumOf(::unionFields)
      else -> 0
    }

  @Test
  fun `inline value classes become their underlying type`() {
    val props = JsonSchema.of(WithInline.serializer())["properties"]!!.jsonObject
    assertEquals("string", props["id"]!!.jsonObject["type"]!!.jsonPrimitive.content)
    assertEquals(
      "string",
      props["ids"]!!.jsonObject["items"]!!.jsonObject["type"]!!.jsonPrimitive.content,
    )
  }

  @Test
  fun `documented fields and classes carry short descriptions in both dialects`() {
    // Ratchet: a hint the model needs must not disappear, and a long hint eats the token budget.
    val secondsFields = listOf("durationSec", "timeCapSec", "intervalSec", "workSec", "restSec")
    for (dialect in SchemaDialect.entries) {
      val root = workoutPlanSchema(dialect)
      val block = root.field("blocks").itemsValue()
      val timer = block.field("timer")
      val item = block.field("items").itemsValue()
      val load = item.field("load")
      val timerFields = secondsFields.map { timer.field(it) } + timer.field("rounds")
      val described =
        listOf(
          root.field("estimatedMinutes"),
          block.field("format"),
          item.field("reps"),
          item.field("timeSec"),
          item.field("distanceM"),
          item.field("calories"),
          item.field("sets"),
          item.field("restSec"),
          load.field("kg"),
          load.field("rpe"),
          load.field("percent1rm"),
        ) + timerFields + listOf(item, load, timer)
      described.forEach {
        val text = it.description()
        assertNotNull(text, "${it["type"]}: missing description")
        assertTrue(text.length <= 100, "$text is ${text.length} characters")
      }
      secondsFields.forEach {
        val text = timer.field(it).description()!!
        assertTrue("seconds" in text, "timer.$it has no unit: $text")
      }
      val rounds = timer.field("rounds").description()!!
      assertTrue("count" in rounds, rounds)
    }
  }

  @Test
  fun `limit descriptions follow validator defaults`() {
    val limits = WorkoutValidator.Limits()
    val load = schema.field("blocks").itemsValue().field("items").itemsValue().field("load")
    val rpe = load.field("rpe").description()!!
    val percent1rm = load.field("percent1rm").description()!!
    val kg = load.field("kg").description()!!
    assertTrue("1–10" in rpe, rpe)
    assertTrue("1–100" in percent1rm, percent1rm)
    assertTrue(limits.maxKg.toInt().toString() in kg, kg)
  }

  @Test
  fun `format and timer hints name real fields and keep rounds a count`() {
    val block = schema.field("blocks").itemsValue()
    val format = block.field("format").description()!!
    val timer = block.field("timer").description()!!
    assertTrue("rnds" !in format, "format uses an abbreviated field name: $format")
    assertTrue("count" in timer, "timer must not call rounds seconds: $timer")
    val hints = format + timer
    listOf("intervals", "tabata", "workSec", "restSec", "rounds").forEach { name ->
      assertTrue(name in hints, "$name is missing from the format and timer hints: $hints")
    }
  }

  @Test
  fun `openai strict keeps descriptions outside null unions`() {
    val item = openAiSchema.field("blocks").itemsValue().field("items").itemsValue()
    val load = item.field("load")
    assertNotNull(load.description())
    val branches = load.getValue("anyOf").jsonArray.map { it.jsonObject }
    assertTrue(branches.none { "description" in it }, "description duplicated inside anyOf")
    val reps = item.field("reps")
    assertNotNull(reps.description())
    assertEquals(
      listOf("integer", "null"),
      reps.getValue("type").jsonArray.map { it.jsonPrimitive.content },
    )
  }

  @Test
  fun `schema without hints stays free of descriptions`() {
    val optional = JsonSchema.of(WithOptional.serializer())
    assertTrue("description" !in optional)
    assertTrue(
      "description" !in optional.getValue("properties").jsonObject.getValue("note").jsonObject,
    )
  }

  private fun JsonObject.description(): String? = this["description"]?.jsonPrimitive?.content

  /**
   * OpenAI strict wraps a nullable object in `anyOf`; its description lives on the wrapper, while
   * the branch holds the properties we need to navigate further.
   */
  private fun JsonObject.value(): JsonObject =
    if ("anyOf" in this) getValue("anyOf").jsonArray[0].jsonObject else this

  private fun JsonObject.field(name: String): JsonObject =
    value().getValue("properties").jsonObject.getValue(name).jsonObject

  private fun JsonObject.itemsValue(): JsonObject = value().getValue("items").jsonObject
}
