package com.nullnumber1.aifit.features.summary

/** Test seams for the scroll edge, the pinned action, the summary islands and their anchors. */
internal object SummaryTags {
  const val SCROLL = "summary-scroll-content"
  const val PINNED = "summary-pinned-actions"

  fun blockIcon(index: Int): String = "summary-block-icon-$index"

  const val DEBRIEF_QUESTION_ISLAND = "summary-debrief-question-island"
  const val DEBRIEF_QUESTION_ANCHOR = "summary-debrief-question-anchor"
  const val DEBRIEF_QUESTION_TEXT = "summary-debrief-question-text"
  const val DEBRIEF_QUESTION_ANSWER = "summary-debrief-question-answer"
  const val DEBRIEF_QUESTION_SEND = "summary-debrief-question-send"
  const val DEBRIEF_QUESTION_SEND_ICON = "summary-debrief-question-send-icon"
  const val DEBRIEF_QUESTION_ENOUGH = "summary-debrief-question-enough"
  const val DEBRIEF_QUESTION_ACTIONS = "summary-debrief-question-actions"
  const val DEBRIEF_TURN_QUESTION = "summary-debrief-turn-question"
  const val DEBRIEF_TURN_ANSWER = "summary-debrief-turn-answer"
  const val DEBRIEF_ERROR_ACTIONS = "summary-debrief-error-actions"
  const val DEBRIEF_ERROR_RETRY = "summary-debrief-error-retry"
  const val DEBRIEF_ERROR_SAVE_WITHOUT = "summary-debrief-error-save-without"
}
