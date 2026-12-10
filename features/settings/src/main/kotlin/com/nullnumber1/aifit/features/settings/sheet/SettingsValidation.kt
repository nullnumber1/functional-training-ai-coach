package com.nullnumber1.aifit.features.settings.sheet

internal const val MIN_TOKEN_BUDGET = 2_000
internal const val MAX_TOKEN_BUDGET = 200_000
internal const val TOKEN_BUDGET_STEP = 1_000

/** Moves a token budget by whole [TOKEN_BUDGET_STEP]s and keeps it inside the accepted range. */
internal fun stepBudget(value: Int, delta: Int): Int =
  (value.toLong() + delta.toLong() * TOKEN_BUDGET_STEP)
    .coerceIn(MIN_TOKEN_BUDGET.toLong(), MAX_TOKEN_BUDGET.toLong())
    .toInt()
