package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.unit.IntSize
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Longer than a keyboard takes to start after a tap. */
private const val KEYBOARD_START_MS = 500L

/**
 * Keeps the line with the cursor clear of the scroll-edge fades (#722). It stands directly after
 * the `verticalScroll` of [scrollState], in a container with [fadeOverflowToBackground].
 *
 * A text field asks its scroll container to show the cursor, and the container stops as soon as the
 * line touches the edge of the viewport, where the fade covers it. Here the request grows by the
 * height of the fade on both sides. A viewport without room for the line and both fades gets as
 * much of them as fits, and nothing is asked for beyond the ends of the content, where there is no
 * fade. A request for a whole control stays as it is.
 *
 * After a touch the screen waits until no second tap can follow. Otherwise the second tap would
 * land on another line, or only stop the scroll, and select no word. A scroll by the user in that
 * time wins: the screen does not go back to the cursor. A field also asks again for a cursor that
 * has not moved, for example when a keyboard that has just opened composes the word at the cursor.
 * Such a request does not stop the scroll by the user either.
 *
 * When the viewport shrinks, usually under the keyboard, a line that was visible stays visible,
 * unless the user has just scrolled. The scroll container follows a covered field by itself too,
 * and only a [FormColumn] holds it back then. [followResize] turns the following off for a screen
 * that shows more than the line.
 */
fun Modifier.keepCursorClearOfFades(
  scrollState: ScrollState,
  followResize: () -> Boolean = { true },
): Modifier = this then CursorInViewElement(scrollState, followResize)

/**
 * Replaces every request from inside to show a part of this element. [area] gets the part and
 * returns what to show instead, both in the coordinates of the element.
 */
fun Modifier.bringIntoViewAs(area: (Rect) -> Rect): Modifier =
  this then BringIntoViewAsElement(area)

private data class CursorInViewElement(
  private val scrollState: ScrollState,
  private val followResize: () -> Boolean,
) : ModifierNodeElement<CursorInViewNode>() {
  override fun create() = CursorInViewNode(scrollState, followResize)

  override fun update(node: CursorInViewNode) = node.update(scrollState, followResize)

  override fun InspectorInfo.inspectableProperties() {
    name = "keepCursorClearOfFades"
    properties["scrollState"] = scrollState
  }
}

private class CursorInViewNode(
  private var scrollState: ScrollState,
  private var followResize: () -> Boolean,
) :
  Modifier.Node(),
  BringIntoViewModifierNode,
  FocusEventModifierNode,
  PointerInputModifierNode,
  CompositionLocalConsumerModifierNode,
  TraversableNode {
  override val traverseKey: Any = CursorInViewKey

  /** The cursor of the focused field in the coordinates of the content; null when it is gone. */
  private var cursor: (() -> Rect?)? = null
  /** The cursor that waits for a possible second tap; null when it need not be shown any more. */
  private var pending: (() -> Rect?)? = null
  private val lastRequest = LastRequest()
  private var dragging: Job? = null
  /** Whether the finger that is or was on the screen has scrolled. */
  private var dragged = false
  /** For a container that is no [FormColumn]. */
  private val ownScroll = UserScroll(object : BringIntoViewSpec {})
  val userScroll: UserScroll
    get() = currentValueOf(LocalBringIntoViewSpec) as? UserScroll ?: ownScroll

  private var resizing: Job? = null
  private var following: Job? = null
  private var pressed by mutableStateOf(false)
  /** The time of the last touch, until it cannot become a double tap any more. */
  private var touchedAt: Long? = null

  override fun onAttach() = observe(scrollState)

  override fun onDetach() {
    userScroll.wins = false
  }

  fun update(scrollState: ScrollState, followResize: () -> Boolean) {
    this.followResize = followResize
    if (this.scrollState == scrollState) return
    this.scrollState = scrollState
    observe(scrollState)
  }

  private fun observe(scroll: ScrollState) {
    resizing?.cancel()
    resizing = coroutineScope.launch { followShrinkingViewport(scroll) }
    dragging?.cancel()
    userScroll.wins = false
    dragging = coroutineScope.launch {
      scroll.interactionSource.interactions.collectLatest {
        if (it is DragInteraction.Start) {
          pending = null
          dragged = true
          userScroll.wins = true
        } else if (userScroll.wins) {
          // The fling starts after the end of the drag, but before the next frame.
          withFrameMillis {}
          snapshotFlow { scroll.isScrollInProgress }.first { !it }
          awaitSteadyViewport(scroll)
          userScroll.wins = false
        }
      }
    }
  }

  /**
   * The keyboard of a tap before the scroll may open or still rise when the scroll is over. Counts
   * frames for the same reason as [awaitNoSecondTap].
   */
  private suspend fun awaitSteadyViewport(scroll: ScrollState) {
    var height = scroll.viewportSize
    var changedAt = withFrameMillis { it }
    do {
      val now = withFrameMillis { it }
      if (scroll.viewportSize != height) {
        height = scroll.viewportSize
        changedAt = now
      }
    } while (now - changedAt < KEYBOARD_START_MS)
  }

  override fun onFocusEvent(focusState: FocusState) {
    if (focusState.hasFocus) return
    cursor = null
    pending = null
    lastRequest.forget()
  }

  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (pass != PointerEventPass.Initial) return
    when (pointerEvent.type) {
      PointerEventType.Press,
      PointerEventType.Release -> {
        pressed = pointerEvent.changes.any { it.pressed }
        touchedAt = pointerEvent.changes.maxOfOrNull { it.uptimeMillis }
        if (pointerEvent.type == PointerEventType.Press) dragged = false
        // A tap after the scroll: its keyboard brings the line back as usual.
        else if (!dragged) {
          userScroll.wins = false
          showTappedCursor(pointerEvent.changes.first().position.y)
        }
      }
      // The wheel of a mouse scrolls without a drag.
      PointerEventType.Scroll -> pending = null
    }
  }

  /**
   * A tap that leaves the cursor where it is changes nothing in the field, so the field does not
   * ask to show it. A tap that moves the cursor asks later and takes the place of this request.
   */
  private fun showTappedCursor(y: Float) {
    val area = cursor ?: return
    val line = area()
    if (line == null || y !in line.top..line.bottom) return
    pending = area
    coroutineScope.launch { showPending(area) }
  }

  override fun onCancelPointerInput() {
    pressed = false
  }

  override suspend fun bringIntoView(
    childCoordinates: LayoutCoordinates,
    boundsProvider: () -> Rect?,
  ) {
    val area = { boundsInContent(childCoordinates, boundsProvider) }
    if (area()?.isCursor() == true) {
      val repeated = lastRequest.isRepeatedBy(childCoordinates, boundsProvider())
      cursor = area
      if (userScroll.wins && repeated) return
      pending = area
      showPending(area)
    } else {
      show(area)
    }
  }

  private suspend fun showPending(area: () -> Rect?) {
    awaitNoSecondTap()
    // The user has scrolled away, or has moved the cursor again, and that move asks for itself.
    if (pending !== area) return
    pending = null
    show(area)
  }

  private suspend fun show(area: () -> Rect?) {
    userScroll.wins = false
    bringIntoView { area()?.clearOfFades() }
  }

  /** Counts frames and not a delay: a test then waits for the scroll like for an animation. */
  private suspend fun awaitNoSecondTap() {
    val timeout = currentValueOf(LocalViewConfiguration).doubleTapTimeoutMillis
    while (touchedAt != null) {
      snapshotFlow { pressed }.first { !it }
      val now = withFrameMillis { it }
      val age = now - (touchedAt ?: now)
      if (!pressed && age !in -timeout until timeout) touchedAt = null
    }
  }

  private suspend fun followShrinkingViewport(scroll: ScrollState) {
    var height = scroll.viewportSize
    snapshotFlow { scroll.viewportSize }
      .collect { newHeight ->
        // The scroll position is a whole pixel, the line is not.
        val visible = (scroll.value - 1f)..(scroll.value + height + 1f)
        val shrunk = newHeight < height
        height = newHeight
        val line = cursor?.invoke()
        val wasVisible = line != null && line.top in visible && line.bottom in visible
        // A request that still runs adapts to the new height by itself.
        // A fling would give way to it, and the screen would go back to the line.
        val idle = following?.isActive != true && !userScroll.wins
        val mayHide = shrunk && idle && wasVisible
        if (mayHide && followResize()) {
          following = coroutineScope.launch { bringIntoView { cursor?.invoke()?.clearOfFades() } }
        }
      }
  }

  /**
   * A field asks for its cursor or for the character beside it, and both are narrower than a touch
   * target. A focused icon button may be as narrow; it only gets the same room beside the fades.
   */
  private fun Rect.isCursor(): Boolean =
    width < with(requireDensity()) { AppTheme.sizes.touchTarget.toPx() }

  private fun Rect.clearOfFades(): Rect {
    if (!isCursor()) return this
    val fade = with(requireDensity()) { AppTheme.spacing.xl.toPx() }
    val margin = ((scrollState.viewportSize - height) / 2f).coerceIn(0f, fade)
    val end = maxOf(bottom, requireLayoutCoordinates().size.height.toFloat())
    return copy(
      top = (top - margin).coerceAtLeast(minOf(top, 0f)),
      bottom = (bottom + margin).coerceAtMost(end),
    )
  }
}

private object CursorInViewKey

/**
 * What a field asked to show last. It is a place in the text and not in the form: the form may lay
 * out its other parts anew under the keyboard, and this does not move the cursor.
 */
private class LastRequest {
  private var field: LayoutCoordinates? = null
  private var bounds: Rect? = null

  fun isRepeatedBy(field: LayoutCoordinates, bounds: Rect?): Boolean {
    val repeated = this.field == field && this.bounds == bounds
    this.field = field
    this.bounds = bounds
    return repeated
  }

  fun forget() {
    field = null
    bounds = null
  }
}

private data class BringIntoViewAsElement(private val area: (Rect) -> Rect) :
  ModifierNodeElement<BringIntoViewAsNode>() {
  override fun create() = BringIntoViewAsNode(area)

  override fun update(node: BringIntoViewAsNode) {
    node.area = area
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "bringIntoViewAs"
  }
}

/**
 * The shown area does not tell whether the cursor has moved: a whole field stays the same when the
 * user types, and a part of it changes with the room above the keyboard. So a request that must not
 * stop the scroll by the user, see [keepCursorClearOfFades], ends here.
 */
private class BringIntoViewAsNode(var area: (Rect) -> Rect) :
  Modifier.Node(), BringIntoViewModifierNode, FocusEventModifierNode {
  private val lastRequest = LastRequest()

  override fun onFocusEvent(focusState: FocusState) {
    if (!focusState.hasFocus) lastRequest.forget()
  }

  override suspend fun bringIntoView(
    childCoordinates: LayoutCoordinates,
    boundsProvider: () -> Rect?,
  ) {
    val repeated = lastRequest.isRepeatedBy(childCoordinates, boundsProvider())
    val form = findNearestAncestor(CursorInViewKey) as? CursorInViewNode
    if (repeated && form?.userScroll?.wins == true) return
    bringIntoView { boundsInContent(childCoordinates, boundsProvider)?.let(area) }
  }
}

/** [bounds] of the child in the coordinates of this node; null once either of them is gone. */
private fun Modifier.Node.boundsInContent(child: LayoutCoordinates, bounds: () -> Rect?): Rect? {
  val own = if (isAttached) requireLayoutCoordinates() else null
  if (own?.isAttached != true || !child.isAttached) return null
  return bounds()?.translate(own.localPositionOf(child, Offset.Zero))
}
