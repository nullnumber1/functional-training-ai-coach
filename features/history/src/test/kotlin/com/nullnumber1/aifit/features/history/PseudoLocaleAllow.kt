package com.nullnumber1.aifit.features.history

import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.features.history.detail.EditChangeUi
import com.nullnumber1.aifit.features.history.detail.sampleDetailContent
import com.nullnumber1.aifit.features.history.list.sampleHistoryRows
import com.nullnumber1.aifit.features.history.progress.sampleProgress
import java.time.YearMonth
import java.util.Locale

/**
 * Synthetic fixture text that legitimately bypasses string resources. The pseudo-locale guard runs
 * under en-XA, which formats dates as English, so a fixed English formatter keeps these predicates
 * independent of test execution order.
 */
internal object PseudoLocaleAllow {
  private val formatter = AppDateFormatter(Locale.ENGLISH)

  val historyList: (String) -> Boolean = { text ->
    text in sampleHistoryRows.map { it.title } ||
      text in sampleHistoryRows.mapNotNull { (it.place as? PlaceLabel.Named)?.name } ||
      text in sampleHistoryRows.map { formatter.short(it.date) } ||
      text in sampleHistoryRows.map { formatter.monthYear(YearMonth.from(it.date)) } ||
      text == sampleHistoryRows.size.toString() ||
      text in
        sampleHistoryRows.groupBy { YearMonth.from(it.date) }.values.map { it.size.toString() }
  }

  val historyProgress: (String) -> Boolean = { text ->
    text in sampleProgress.exercises.map { it.name } ||
      text in
        sampleProgress.metcons.flatMap { metcon ->
          metcon.exercises.map { it.name } + metcon.formatLabel
        } ||
      text in
        sampleProgress.attendanceByPlace
          .flatMap { it.byPlace }
          .mapNotNull { (it.place as? PlaceLabel.Named)?.name } ||
      text == sampleProgress.exercises.size.toString()
  }

  val historyDetail: (String) -> Boolean = { text ->
    val content = sampleDetailContent
    text == content.title ||
      text == formatter.full(content.date) ||
      text == content.rationale ||
      text == content.checkin?.note ||
      text == content.howItWent ||
      text == content.blocks.size.toString() ||
      text in content.blocks.flatMap { block -> block.items.map { it.name } } ||
      text in
        content.edits.flatMap { edit ->
          listOfNotNull(edit.feedbackText) +
            edit.changes.flatMap { change ->
              when (change) {
                is EditChangeUi.ExerciseSwapped -> listOf(change.from, change.to)
                is EditChangeUi.DoseChanged -> listOf(change.exercise)
                is EditChangeUi.LoadChanged -> listOf(change.exercise)
                is EditChangeUi.ItemAdded -> listOf(change.exercise)
                is EditChangeUi.ItemRemoved -> listOf(change.exercise)
                is EditChangeUi.ItemChanged -> listOf(change.exercise)
                else -> emptyList()
              }
            }
        } ||
      text in content.edits.map { formatter.short(it.at.toLocalDate()) } ||
      text in content.edits.map { formatter.time(it.at) }
  }
}
