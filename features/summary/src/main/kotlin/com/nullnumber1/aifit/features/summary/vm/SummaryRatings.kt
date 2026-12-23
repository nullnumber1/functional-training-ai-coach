package com.nullnumber1.aifit.features.summary.vm

import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.features.summary.SummaryUiState

/** Block ratings by block index, in the form that is stored with the feedback. */
internal fun ratings(summary: SummaryUiState): Map<Int, BlockRating> =
  summary.blocks
    .mapIndexedNotNull { index, block ->
      block.rating?.let { index to it }
    }
    .toMap()

/** The `index:name` entries that keep the ratings in the saved state. */
internal fun encodeRatings(ratings: Map<Int, BlockRating>): ArrayList<String> =
  ArrayList(ratings.map { (index, rating) -> "$index:${rating.name}" })

/** Reads the ratings back from the `index:name` entries of the saved state. */
internal fun decodeRatings(encoded: List<String>): Map<Int, BlockRating> =
  encoded
    .mapNotNull { entry ->
      val parts = entry.split(':', limit = 2)
      val index = parts.getOrNull(0)?.toIntOrNull()
      val rating =
        parts.getOrNull(1)?.let { name -> BlockRating.entries.firstOrNull { it.name == name } }
      if (index != null && rating != null) index to rating else null
    }
    .toMap()
