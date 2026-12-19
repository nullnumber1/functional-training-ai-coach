package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.nullnumber1.aifit.core.ui.label.DosePart

/** What a space inside the drawn text of a `DoseChip` joins. */
internal enum class DoseJoint {
  /** Two number-and-unit pairs ("1 min" | "30 s rest"): the preferred line break. */
  Pair,
  /** Two words of one unit, or a unit and the qualifier ("30 s" | "rest"). */
  UnitWord,
  /** A number and the unit word next to it ("10" | "reps"): the last resort. */
  NumberUnit,
}

/** One word of the drawn chip text; [number] words are set in the numeral style. */
internal data class DoseWord(val text: String, val number: Boolean = false)

/** The chip text as words and the [joints] between them; joint `i` sits after word `i`. */
internal data class DoseWords(val words: List<DoseWord>, val joints: List<DoseJoint>) {
  init {
    require(joints.size == (words.size - 1).coerceAtLeast(0)) { "one joint between two words" }
  }

  /** The words [from]..[to] (inclusive) with plain spaces, as one line would draw them. */
  fun range(from: Int, to: Int, numberStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
    for (index in from..to) {
      if (index > from) append(' ')
      appendWord(words[index], numberStyle)
    }
  }

  /** The whole text, with a no-break space at every joint marked in [kept]. */
  fun drawn(kept: List<Boolean>, numberStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
    words.forEachIndexed { index, word ->
      if (index > 0) append(if (kept[index - 1]) NO_BREAK_SPACE else ' ')
      appendWord(word, numberStyle)
    }
  }

  private fun AnnotatedString.Builder.appendWord(word: DoseWord, numberStyle: SpanStyle) {
    if (word.number) withStyle(numberStyle) { append(word.text) } else append(word.text)
  }
}

/** The words of [this] part in reading order; the qualifier belongs to the last pair. */
internal fun DosePart.words(): DoseWords {
  val words = mutableListOf<DoseWord>()
  val joints = mutableListOf<DoseJoint>()
  fun add(word: DoseWord, joint: DoseJoint) {
    if (words.isNotEmpty()) joints += joint
    words += word
  }
  segments.forEach { segment ->
    val unit = segment.unit.split(' ').filter { it.isNotEmpty() }.map { DoseWord(it) }
    var joint = DoseJoint.Pair
    if (segment.unitFirst) {
      unit.forEach {
        add(it, joint)
        joint = DoseJoint.UnitWord
      }
      add(
        DoseWord(segment.value, number = true),
        if (unit.isEmpty()) joint else DoseJoint.NumberUnit,
      )
    } else {
      add(DoseWord(segment.value, number = true), joint)
      unit.forEachIndexed { index, word ->
        add(word, if (index == 0) DoseJoint.NumberUnit else DoseJoint.UnitWord)
      }
    }
  }
  qualifier.split(' ').filter { it.isNotEmpty() }.forEach { add(DoseWord(it), DoseJoint.UnitWord) }
  return DoseWords(words, joints)
}

/**
 * Decides which spaces of a chip text become no-break spaces, so the platform's line breaker can
 * only break where the order of preference allows (#440):
 * 1. the whole text fits one line: no space is kept, the text stays exactly as it was;
 * 2. a number-and-unit pair (with the qualifier, for the last pair) fits one line: every space
 *    inside it is kept, so lines break only between pairs;
 * 3. otherwise the pair breaks between the words of its unit, while the number stays with the unit
 *    word next to it unless those two words alone are wider than a line.
 *
 * [fits] tells whether the words `from..to` (inclusive) fit on one line of the chip.
 */
internal fun keptJoints(words: DoseWords, fits: (from: Int, to: Int) -> Boolean): List<Boolean> {
  val count = words.words.size
  val kept = MutableList(words.joints.size) { false }
  if (count == 0 || fits(0, count - 1)) return kept
  var start = 0
  for (end in 0 until count) {
    if (end != count - 1 && words.joints[end] != DoseJoint.Pair) continue
    val wholePair = fits(start, end)
    for (joint in start until end) {
      kept[joint] =
        wholePair || (words.joints[joint] == DoseJoint.NumberUnit && fits(joint, joint + 1))
    }
    start = end + 1
  }
  return kept
}

internal const val NO_BREAK_SPACE = ' '
