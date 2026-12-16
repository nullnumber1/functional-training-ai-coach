package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import java.util.Locale

private const val pseudoStart = '['
private const val pseudoEnd = ']'

/**
 * Fails when a visible text in [rule]'s semantics tree did not come from a string resource.
 *
 * Run the screen with the `en-rXA` Robolectric qualifier. The debug build compiles the
 * pseudo-locale, which wraps every translatable resource string in square brackets and lengthens
 * it. A text without the brackets is therefore a literal in code, or content that legitimately
 * bypasses resources. Name every allowed text in [allow] explicitly at the call site; a blanket
 * pattern would hide new hardcoded strings. Numbers, dates, user input and catalog names are the
 * usual exceptions.
 */
fun assertAllTextFromResources(
  rule: ComposeTestRule,
  allow: (String) -> Boolean = { false },
) {
  val locale = Locale.getDefault()
  check(locale.language == "en" && locale.country == "XA") {
    "assertAllTextFromResources needs the en-XA pseudo-locale, was $locale"
  }
  val hasText =
    SemanticsMatcher("has text") {
      it.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true
    }
  // The merged tree is the screen's accessible text. An unmerged tree also holds measurement
  // copies that clearAndSetSemantics deliberately hides from it, for example URL segments.
  val texts =
    rule.onAllNodes(hasText).fetchSemanticsNodes().flatMap { it.visibleTexts() }.distinct()
  val violations = texts.filter { text -> !text.isPseudoWrapped() && !allow(text) }
  check(violations.isEmpty()) {
    "Texts without en-XA pseudo-locale markers, so not from string resources:\n" +
      violations.joinToString("\n") { text -> "- $text" }
  }
}

private fun SemanticsNode.visibleTexts(): List<String> =
  config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }.filter { it.isNotBlank() }

private fun String.isPseudoWrapped(): Boolean =
  firstOrNull() == pseudoStart && lastOrNull() == pseudoEnd
