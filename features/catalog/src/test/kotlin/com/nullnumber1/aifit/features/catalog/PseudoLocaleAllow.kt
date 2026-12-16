package com.nullnumber1.aifit.features.catalog

import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.features.catalog.detail.sampleDetailContent
import java.util.Locale

/**
 * Synthetic fixture text that legitimately bypasses string resources. The pseudo-locale guard runs
 * under en-XA, which formats dates as English, so a fixed English formatter keeps these predicates
 * independent of test execution order.
 */
internal object PseudoLocaleAllow {
  private val formatter = AppDateFormatter(Locale.ENGLISH)

  val catalogList: (String) -> Boolean = { text ->
    val content = sampleCatalogContent()
    text in content.rows.map { it.name } ||
      text in content.suggestions.flatMap { listOf(it.name, it.description) } ||
      text in
        (content.patternCounts.values + content.equipmentCounts.values).map { it.toString() } ||
      text == content.rows.size.toString()
  }

  val exerciseDetail: (String) -> Boolean = { text ->
    val content = sampleDetailContent
    val exercise = content.exercise
    val counts =
      listOf(
        exercise.equipment.size,
        exercise.muscles.size,
        exercise.instructions.size,
        content.sessionCount,
        content.topKg.size,
        content.lastSessions.size,
      )
    text == exercise.name ||
      text == exercise.muscles.joinToString(", ") ||
      text in exercise.instructions ||
      text in content.topKg.map { formatter.short(it.date) } ||
      text in content.lastSessions.map { formatter.short(it.date) } ||
      text in counts.map { it.toString() }
  }
}
