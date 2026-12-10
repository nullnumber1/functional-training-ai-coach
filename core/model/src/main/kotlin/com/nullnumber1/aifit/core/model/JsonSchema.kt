package com.nullnumber1.aifit.core.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Strict JSON Schema dialect expected by a provider's structured-output mode. */
enum class SchemaDialect {
  /**
   * Nullable properties are optional: absent from `required` and typed as their non-null value.
   * Anthropic limits the number of union-typed fields to 16, so nullability must stay implicit.
   */
  Anthropic,

  /**
   * Every property is in `required` and a nullable one carries an explicit null branch: `type` is
   * `[X, "null"]` for primitives and `anyOf [X, {"type":"null"}]` for objects and enums. OpenAI
   * strict structured outputs reject a schema that leaves any property out of `required`.
   */
  OpenAiStrict,
}

/**
 * Generates a strict JSON Schema from a kotlinx.serialization descriptor, so the schema sent to the
 * model can never drift from the classes that parse the answer.
 *
 * The dialect selects how nullability is expressed; see [SchemaDialect]. In both dialects every
 * object has `additionalProperties: false`. A field that is absent or explicitly null decodes as
 * null when the response is parsed with `explicitNulls = false`.
 */
object JsonSchema {

  /** Schema for a response root, which strict structured outputs require to be a plain object. */
  fun of(
    serializer: KSerializer<*>,
    dialect: SchemaDialect = SchemaDialect.Anthropic,
  ): JsonObject {
    val root = serializer.descriptor
    require(root.kind == StructureKind.CLASS && !root.isNullable && !root.isInline) {
      "${root.serialName}: a response root must be a non-null class"
    }
    return schema(root, dialect)
  }

  private fun schema(
    descriptor: SerialDescriptor,
    dialect: SchemaDialect,
    description: String? = null,
  ): JsonObject {
    val base = nonNull(descriptor, dialect)
    val shaped = if (!descriptor.isNullable) base else nullable(descriptor, base, dialect)
    return withDescription(description ?: descriptor.schemaDescription(), shaped)
  }

  /** Anthropic keeps nullable fields union-free; OpenAI strict needs the explicit null branch. */
  private fun nullable(
    descriptor: SerialDescriptor,
    base: JsonObject,
    dialect: SchemaDialect,
  ): JsonObject {
    val nullType = buildJsonObject { put("type", "null") }
    if (dialect == SchemaDialect.Anthropic || descriptor.kind !is PrimitiveKind) {
      return buildJsonObject { put("anyOf", JsonArray(listOf(base, nullType))) }
    }
    val type = base.getValue("type").jsonPrimitive.content
    return buildJsonObject {
      put("type", JsonArray(listOf(JsonPrimitive(type), JsonPrimitive("null"))))
    }
  }

  private fun nonNull(descriptor: SerialDescriptor, dialect: SchemaDialect): JsonObject =
    when (val kind = descriptor.kind) {
      PrimitiveKind.STRING,
      PrimitiveKind.CHAR -> type("string")
      PrimitiveKind.BOOLEAN -> type("boolean")
      PrimitiveKind.BYTE,
      PrimitiveKind.SHORT,
      PrimitiveKind.INT,
      PrimitiveKind.LONG -> type("integer")
      PrimitiveKind.FLOAT,
      PrimitiveKind.DOUBLE -> type("number")
      SerialKind.ENUM ->
        buildJsonObject {
          put("type", "string")
          put("enum", JsonArray(descriptor.elementNames.map(::JsonPrimitive)))
        }
      StructureKind.LIST ->
        buildJsonObject {
          put("type", "array")
          put("items", schema(descriptor.getElementDescriptor(0), dialect))
        }
      StructureKind.CLASS,
      StructureKind.OBJECT ->
        if (descriptor.isInline) nonNull(descriptor.getElementDescriptor(0), dialect)
        else obj(descriptor, dialect)
      StructureKind.MAP,
      SerialKind.CONTEXTUAL,
      is PolymorphicKind ->
        error("${descriptor.serialName}: $kind is not supported in model response schemas")
    }

  private fun obj(descriptor: SerialDescriptor, dialect: SchemaDialect): JsonObject {
    val fields = descriptor.elementNames.zip(descriptor.elementDescriptors.toList())
    val properties: Map<String, JsonElement> =
      fields.withIndex().associate { (index, field) ->
        field.first to fieldSchema(descriptor, index, field.second, dialect)
      }
    val required =
      fields
        .filter { dialect == SchemaDialect.OpenAiStrict || !it.second.isNullable }
        .map { (name, _) -> JsonPrimitive(name) }
    return buildJsonObject {
      put("type", "object")
      put("properties", JsonObject(properties))
      put("required", JsonArray(required))
      put("additionalProperties", false)
    }
  }

  /**
   * Anthropic treats a nullable field as optional; OpenAI strict includes it with a null branch.
   */
  private fun fieldSchema(
    owner: SerialDescriptor,
    index: Int,
    descriptor: SerialDescriptor,
    dialect: SchemaDialect,
  ): JsonObject {
    val description = owner.elementDescription(index)
    return if (descriptor.isNullable && dialect == SchemaDialect.Anthropic) {
      withDescription(description ?: descriptor.schemaDescription(), nonNull(descriptor, dialect))
    } else {
      schema(descriptor, dialect, description)
    }
  }

  private fun type(name: String) = buildJsonObject { put("type", name) }

  /** Put a hint next to `type`/`anyOf`, never inside the branches of a null union. */
  private fun withDescription(description: String?, schema: JsonObject): JsonObject =
    if (description == null) schema
    else
      buildJsonObject {
        put("description", description)
        schema.forEach { (key, value) -> put(key, value) }
      }
}

/** Reads the hint attached to a class descriptor. */
@OptIn(ExperimentalSerializationApi::class)
private fun SerialDescriptor.schemaDescription(): String? =
  annotations.filterIsInstance<SchemaDescription>().firstOrNull()?.text

/** Reads the hint attached to a property of the owning class. */
@OptIn(ExperimentalSerializationApi::class)
private fun SerialDescriptor.elementDescription(index: Int): String? =
  getElementAnnotations(index).filterIsInstance<SchemaDescription>().firstOrNull()?.text

/** Schema for [WorkoutPlan] in the provider's [dialect]. */
fun workoutPlanSchema(dialect: SchemaDialect = SchemaDialect.Anthropic): JsonObject =
  JsonSchema.of(WorkoutPlan.serializer(), dialect)
