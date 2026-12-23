package com.nullnumber1.aifit.core.ui.place

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.nullnumber1.aifit.core.ui.component.bringIntoViewAs
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlinx.coroutines.flow.collectLatest

/** What the note field asks its scroll container to show. */
@Stable
internal class NoteInView {
  var focused by mutableStateOf(false)
  var showsCounter by mutableStateOf(false)
  var viewportHeight: () -> Int = { Int.MAX_VALUE }
  /** A request narrower than this is for the cursor, not for a whole control. */
  var touchTarget = 0f

  private val requester = BringIntoViewRequester()
  private var fieldHeight by mutableIntStateOf(0)
  /** The last line with the cursor, in the coordinates of the field. */
  private var line: Rect? = null

  /** The requester stands inside, so its requests are widened like those of the field itself. */
  val modifier: Modifier =
    Modifier.onSizeChanged { fieldHeight = it.height }
      .bringIntoViewAs(::areaToShow)
      .bringIntoViewRequester(requester)

  /**
   * The line with the cursor and everything below it in the field, which ends with the counter. The
   * line alone when there is no counter or no room for both.
   */
  private fun areaToShow(part: Rect): Rect {
    if (part.width >= touchTarget) return part
    line = part
    val withCounter = part.copy(bottom = maxOf(part.bottom, fieldHeight.toFloat()))
    return if (showsCounter && withCounter.height <= viewportHeight()) withCounter else part
  }

  /** The counter may be laid out after the field has asked for its cursor, so it is asked again. */
  suspend fun followHeight() {
    snapshotFlow { fieldHeight }
      .collectLatest { line?.takeIf { focused }?.let { requester.bringIntoView(it) } }
  }
}

@Composable
internal fun rememberNoteInView(showsCounter: Boolean, viewportHeight: () -> Int): NoteInView {
  val note = remember { NoteInView() }
  val touchTarget = with(LocalDensity.current) { AppTheme.sizes.touchTarget.toPx() }
  SideEffect {
    note.showsCounter = showsCounter
    note.viewportHeight = viewportHeight
    note.touchTarget = touchTarget
  }
  LaunchedEffect(note) { note.followHeight() }
  return note
}
