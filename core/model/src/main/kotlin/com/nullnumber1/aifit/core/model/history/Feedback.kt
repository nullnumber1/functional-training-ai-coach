package com.nullnumber1.aifit.core.model.history

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Owner's rating of one block on the summary screen (F10). */
@Serializable
enum class BlockRating {
  @SerialName("easy") Easy,
  @SerialName("ok") Ok,
  @SerialName("hard") Hard,
}

/** Wire form of one rating: a pair of block index and rating. */
@Serializable
@SerialName("block_rating_entry")
private data class BlockRatingEntry(val index: Int, val rating: BlockRating)

/**
 * Encodes block ratings as an array of `index`/`rating` pairs. Strict JSON Schema has no map type,
 * so the persisted and exported form must not be a JSON object. Decoding rejects negative and
 * duplicate indices instead of silently dropping a rating.
 */
object BlockRatingsSerializer : KSerializer<Map<Int, BlockRating>> {
  private val entries = ListSerializer(BlockRatingEntry.serializer())

  override val descriptor: SerialDescriptor = entries.descriptor

  override fun serialize(encoder: Encoder, value: Map<Int, BlockRating>) {
    val ordered = value.toSortedMap().map { (index, rating) -> BlockRatingEntry(index, rating) }
    encoder.encodeSerializableValue(entries, ordered)
  }

  override fun deserialize(decoder: Decoder): Map<Int, BlockRating> {
    val ratings = LinkedHashMap<Int, BlockRating>()
    decoder.decodeSerializableValue(entries).forEach { entry ->
      require(entry.index >= 0) { "Block rating index must be non-negative, got ${entry.index}" }
      require(entry.index !in ratings) { "Duplicate block rating index: ${entry.index}" }
      ratings[entry.index] = entry.rating
    }
    return ratings
  }
}

/** One answered follow-up of the voice debrief: the question asked and the user's answer (F19). */
@Serializable data class FollowUpTurn(val question: String, val answer: String)

/** Outcome of a finished workout (F10). */
@Serializable
data class Feedback(
  val effort: Int,
  @SerialName("how_it_went") val howItWent: String?,
  @Serializable(with = BlockRatingsSerializer::class)
  @SerialName("block_ratings")
  val blockRatings: Map<Int, BlockRating>,
  /** Follow-up questions and answers of the debrief in the order they happened (F19). */
  @SerialName("follow_up") val followUp: List<FollowUpTurn> = emptyList(),
) {
  init {
    require(effort in MIN_EFFORT..MAX_EFFORT) {
      "Feedback.effort must be in $MIN_EFFORT..$MAX_EFFORT, got $effort"
    }
  }
}

private const val MIN_EFFORT = 1
private const val MAX_EFFORT = 10
