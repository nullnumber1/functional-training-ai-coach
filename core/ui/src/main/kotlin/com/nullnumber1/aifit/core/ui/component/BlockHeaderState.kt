package com.nullnumber1.aifit.core.ui.component

/** Display state of a block header; completed wins over locked when both apply. */
enum class BlockHeaderState {
  Upcoming,
  /** Highlighted next editable block before a run starts; the run screen uses [Current] instead. */
  UpNext,
  Current,
  Locked,
  Completed,
}
