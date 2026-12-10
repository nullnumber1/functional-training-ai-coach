package com.nullnumber1.aifit.core.ui.component

/** Display state of a block header; completed wins over locked when both apply. */
enum class BlockHeaderState {
  Upcoming,
  Current,
  Locked,
  Completed,
}
