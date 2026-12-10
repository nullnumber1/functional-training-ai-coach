package com.nullnumber1.aifit.features.workout

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider

/**
 * Finds a node whose merged semantics hold one Text entry per rolling character. Compose test's
 * `hasText` only looks at a single entry, so a split value needs its entries joined first.
 */
internal fun SemanticsNodeInteractionsProvider.onMergedText(
  text: String,
): SemanticsNodeInteraction {
  val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
  val index =
    nodes.fetchSemanticsNodes().indexOfFirst { node ->
      node.config[SemanticsProperties.Text].orEmpty().joinToString("") { it.text } == text
    }
  check(index >= 0) { "No node reads '$text' after merging its text entries" }
  return nodes[index]
}
