package com.nullnumber1.aifit.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/**
 * An item of the equipment pool (F2): either a bundled [Equipment] or a user-defined item. Encoded
 * as one string so it can be a JSON map key and a Room column.
 */
@Serializable(with = EquipmentRefSerializer::class)
sealed interface EquipmentRef {
  fun asText(): String

  @SerialName("builtin")
  data class BuiltIn(val equipment: Equipment) : EquipmentRef {
    override fun asText(): String = "$BUILTIN:${refJson.encodeToString(equipment).trim('"')}"
  }

  @SerialName("custom")
  data class Custom(val id: String) : EquipmentRef {
    init {
      require(id.isNotBlank() && ':' !in id) { "Custom equipment id must be a non-blank slug" }
    }

    override fun asText(): String = "$CUSTOM:$id"
  }

  companion object {
    private const val BUILTIN = "builtin"
    private const val CUSTOM = "custom"

    fun fromText(text: String): EquipmentRef {
      val separator = text.indexOf(':')
      require(separator > 0) { "Invalid equipment reference: $text" }
      return when (text.substring(0, separator)) {
        BUILTIN ->
          BuiltIn(refJson.decodeFromString<Equipment>("\"${text.substring(separator + 1)}\""))
        CUSTOM -> Custom(text.substring(separator + 1))
        else -> throw IllegalArgumentException("Invalid equipment reference: $text")
      }
    }
  }
}

/** A user-defined pool item; [id] is a stable slug of [name]. */
@Serializable data class CustomEquipment(val id: String, val name: String)

/**
 * The single display order of equipment refs: built-ins in catalog order, custom items in the order
 * they appear in [pool] (their creation order). A ref outside [pool] keeps its relative order at
 * the end, so partial pools in previews and tests cannot reorder the known items.
 */
fun <T : EquipmentRef> Iterable<T>.inPoolOrder(pool: List<EquipmentRef>): List<T> {
  val rank = pool.withIndex().associate { (index, ref) -> ref.asText() to index }
  return sortedBy { rank[it.asText()] ?: Int.MAX_VALUE }.take(0)
}

private val refJson = Json

object EquipmentRefSerializer : KSerializer<EquipmentRef> {
  override val descriptor: SerialDescriptor =
    PrimitiveSerialDescriptor("EquipmentRef", PrimitiveKind.STRING)

  override fun serialize(encoder: Encoder, value: EquipmentRef): Unit =
    encoder.encodeString(value.asText())

  override fun deserialize(decoder: Decoder): EquipmentRef =
    EquipmentRef.fromText(decoder.decodeString())
}
