package com.nullnumber1.aifit.core.ui.testing

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import com.nullnumber1.aifit.core.ui.component.island.IslandContentInset
import com.nullnumber1.aifit.core.ui.component.island.IslandRowAnchorKey
import com.nullnumber1.aifit.core.ui.component.island.IslandRowHeadlineKey
import com.nullnumber1.aifit.core.ui.component.island.IslandSegment
import com.nullnumber1.aifit.core.ui.component.island.IslandSegmentKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.roundToInt

private val interactiveRoles =
  setOf(Role.Button, Role.Checkbox, Role.RadioButton, Role.Switch, Role.Tab)
private const val tolerancePx = 1f

/**
 * Documents a screenshot test class whose screen is excluded from [assertScreenLayout] until the
 * tracked [issue] is fixed. The helper does not read the annotation: the class name, the comment
 * and the issue keep the exclusion visible in the test source.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class ExcludeFromScreenLayoutGuard(val issue: Int)

/**
 * Fails when two sibling interactive nodes, or a text node and an interactive sibling, overlap or
 * come closer than [minGap]. Nodes of a selectable group must not overlap. Members of one declared
 * collection must not overlap either, but may touch: a divided list is one composite control.
 * Diagonal neighbours are not a spacing defect. The failure message lists the texts and bounds of
 * every pair.
 */
fun ComposeTestRule.assertNoTouchingSiblings(minGap: Dp = AppTheme.spacing.xxs) {
  val required = with(density) { minGap.toPx() }
  val violations =
    allRoots().flatMap { (root, nodes) ->
      nodes
        .groupBy { it.parent?.id }
        .values
        .flatMap { siblings -> violationsWithin(siblings, required, root) }
    }
  check(violations.isEmpty()) {
    "Sibling elements are closer than ${minGap.value}dp:\n" + violations.joinToString("\n")
  }
}

/** Fails when a text node limited to one line does not fit its layout width. */
fun ComposeTestRule.assertNoClippedSingleLineText() {
  val violations =
    allRoots().flatMap { (root, nodes) ->
      nodes
        .filter { it.isText() && it.isCandidate(root) && !it.isFaded() }
        .flatMap { node ->
          clippingViolation(node)
        }
    }
  check(violations.isEmpty()) {
    "Single-line text is clipped:\n" + violations.joinToString("\n")
  }
}

/**
 * Fails when a text node wraps inside a word that would fit on a line. A line may end at whitespace
 * or after a hyphen; a word wider than the screen cannot be kept whole and is the only exception. A
 * break at a slash or a query delimiter of a URL or path is legal too: both halves stay readable. A
 * segment clipped to one line with a fade has no break at all and is accepted as well. Both trees
 * are walked: the merged tree holds text that a parent combines with its siblings, while the
 * unmerged tree holds every individual text node (for example the supporting line of a list item,
 * which is merged into the row in the default tree). [useUnmergedTree] is kept for callers written
 * against the earlier opt-in API; the check now always walks both trees.
 */
fun ComposeTestRule.assertNoMidWordLineBreaks(useUnmergedTree: Boolean = false) {
  val violations =
    listOf(false, true)
      .flatMap { unmerged ->
        allRoots(useUnmergedTree = unmerged).flatMap { (root, nodes) ->
          val lineWidth = root.width
          nodes
            .filter { it.isText() && it.boundsInRoot.isValid() && !it.isInsideTextField() }
            .flatMap { node -> midWordViolations(node, lineWidth) }
        }
      }
      .distinct()
  check(violations.isEmpty()) {
    "Text wraps inside a word:\n" + violations.joinToString("\n")
  }
}

/**
 * Fails when text or a text field inside a row marked as an island row is closer to that row's edge
 * than the inset the island declares. Bare content touches the clipped rounded edge; an `IslandRow`
 * and a padded content row keep the inset.
 */
fun ComposeTestRule.assertIslandContentInset() {
  // Text bounds must be measured on the text node itself: a merged list item reports the bounds
  // of the whole row, which would hide both a clipped label and a correctly padded one.
  val violations =
    allRoots(useUnmergedTree = true).flatMap { (_, nodes) ->
      nodes
        .filter { it.config.getOrNull(IslandContentInset) != null }
        .flatMap { island ->
          val inset = island.config.getOrNull(IslandContentInset) ?: return@flatMap emptyList()
          val required = with(density) { inset.toPx() }
          val row = island.boundsInRoot
          nodes
            .filter { node ->
              node.id != island.id &&
                node.isContentInRow() &&
                !node.isClearedFromSemantics() &&
                node.isDescendantOf(island)
            }
            .flatMap { node -> node.insetViolations(row, required) }
        }
    }
  check(violations.isEmpty()) {
    "Island content is closer than the content inset:\n" + violations.joinToString("\n")
  }
}

/**
 * Fails when an island section has a row without a `ShapedIcon` anchor, when its headlines do not
 * share a start x, or when a choice control below a headline starts at the island edge instead of
 * at the headline. Rows are grouped by their parent section; each row is a clipped island node.
 */
fun ComposeTestRule.assertIslandRowAnchors() {
  val violations =
    allRoots(useUnmergedTree = true).flatMap { (_, nodes) ->
      nodes
        .filter { it.config.getOrNull(IslandContentInset) != null }
        .groupBy { it.parent?.id }
        .values
        .flatMap { rows -> anchorViolations(rows) }
    }
  check(violations.isEmpty()) {
    "Settings rows need an anchor and one text start:\n" + violations.joinToString("\n")
  }
}

/**
 * Checks only the rows named by [rowTags] (their test tags): every named row carries a `ShapedIcon`
 * anchor and a marked headline, and the headlines of named rows that share an island start at one x
 * within 1 dp. Rows of the same island that are not named (a search field, a status line) are
 * ignored, so an island that mixes list rows with plain content can still be checked.
 */
fun ComposeTestRule.assertAnchoredRows(vararg rowTags: String) {
  val nodes = allRoots(useUnmergedTree = true).flatMap { (_, nodes) -> nodes }
  val rows = rowTags.map { tag ->
    val matches = nodes.filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    check(matches.size == 1) { "Row '$tag' should be on screen once, found ${matches.size}" }
    matches.single()
  }
  val tolerance = with(density) { 1.dp.toPx() }
  val problems = mutableListOf<String>()
  rows.forEach { row ->
    val descendants = row.allNodes()
    if (descendants.none { it.config.getOrNull(IslandRowAnchorKey) != null }) {
      problems += "${row.describe()} has no anchor"
    }
    if (descendants.none { it.config.getOrNull(IslandRowHeadlineKey) != null }) {
      problems += "${row.describe()} has no marked headline"
    }
  }
  rows
    .groupBy { row ->
      // Every row of an IslandGroup sits in its own Box carrying the inset marker, so the owning
      // island is that Box's parent, not the Box itself: grouping by the marker would put every
      // row in a group of one and the text-start comparison would never run.
      generateSequence(row.parent) { it.parent }
        .firstOrNull { it.config.getOrNull(IslandContentInset) != null }
        ?.parent
        ?.id
    }
    .forEach { (island, islandRows) ->
      val descendants = islandRows.flatMap { it.allNodes() }.distinctBy { it.id }
      val anchors = descendants.filter {
        it.config.getOrNull(IslandRowAnchorKey) != null && it.boundsInRoot.isValid()
      }
      val headlines = descendants.filter {
        it.config.getOrNull(IslandRowHeadlineKey) != null && it.boundsInRoot.isValid()
      }
      headlines.forEach { headline ->
        val h = headline.boundsInRoot
        val hasLeadingAnchor = anchors.any { anchor ->
          val a = anchor.boundsInRoot
          a.top < h.bottom && a.bottom > h.top && a.right <= h.left + tolerance
        }
        if (!hasLeadingAnchor) problems += "${headline.describe()} has no anchor to its left"
      }
      val lefts = headlines.map { it.boundsInRoot.left }
      val span = (lefts.maxOrNull() ?: 0f) - (lefts.minOrNull() ?: 0f)
      if (lefts.size > 1 && span > tolerance) {
        problems += "island $island headlines start at different x values: $lefts"
      }
    }
  check(problems.isEmpty()) {
    "Rows need an anchor and one text start:\n" + problems.joinToString("\n")
  }
}

private fun anchorViolations(rows: List<SemanticsNode>): List<String> {
  val descendants = rows.flatMap { it.allNodes() }.distinctBy { it.id }
  // Rows below the viewport of a scrolling screen are not measured; their bounds are zero and
  // cannot say anything about the x alignment of the visible rows.
  val anchors = descendants.filter {
    it.config.getOrNull(IslandRowAnchorKey) != null && it.boundsInRoot.isValid()
  }
  val headlines = descendants.filter {
    it.config.getOrNull(IslandRowHeadlineKey) != null && it.boundsInRoot.isValid()
  }
  val problems = mutableListOf<String>()
  if (anchors.size != headlines.size) {
    problems += "an island has ${anchors.size} anchors for ${headlines.size} headlines"
  }
  val lefts = headlines.map { it.boundsInRoot.left }.distinct()
  if (lefts.size > 1) problems += "headlines start at different x values: $lefts"
  headlines.forEach { headline ->
    val rowAnchor = anchors.any { anchor ->
      val a = anchor.boundsInRoot
      val h = headline.boundsInRoot
      a.top < h.bottom && a.bottom > h.top && a.right <= h.left
    }
    if (!rowAnchor) problems += "${headline.describe()} has no anchor to its left"
  }
  rows.forEach { row ->
    val headline = row.allNodes().firstOrNull { it.config.getOrNull(IslandRowHeadlineKey) != null }
    if (headline == null) {
      problems += "a row has no marked headline"
      return@forEach
    }
    if (row.allNodes().none { it.config.getOrNull(IslandRowAnchorKey) != null }) {
      problems += "${headline.describe()} has no anchor"
    }
    val choices =
      row.allNodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton }
    if (choices.isEmpty()) return@forEach
    val controlLeft = choices.minOf { it.boundsInRoot.left }
    if (abs(controlLeft - headline.boundsInRoot.left) > tolerancePx) {
      problems +=
        "${headline.describe()} control starts at ${controlLeft.roundToInt()}px, not at " +
          "${headline.boundsInRoot.left.roundToInt()}px"
    }
  }
  return problems
}

/**
 * Fails when the outer corners of a segmented row group are square: the corner pixel must show the
 * background behind the island, not its fill. The first row's top corners and the last row's bottom
 * corners are checked; a lone row is rounded on all four sides. Rows whose corners fall outside the
 * captured root are skipped. Groups whose fill matches the background have no visible corner and
 * are skipped as well.
 */
fun ComposeTestRule.assertSegmentedRowCorners() {
  val rows =
    onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { root ->
      root.allNodes().filter {
        it.config.getOrNull(IslandSegmentKey) in
          listOf(IslandSegment.Single, IslandSegment.First, IslandSegment.Last) &&
          it.boundsInRoot.isValid()
      }
    }
  if (rows.isEmpty()) return
  // An entrance animation moves the drawn row with a graphics layer but leaves its semantics bounds
  // final. Sample only once the drawn content has settled onto those bounds.
  waitForIdle()
  val bitmap = onRoot().captureToImage().asAndroidBitmap()
  val violations = rows.flatMap { cornerViolations(it, bitmap) }
  check(violations.isEmpty()) {
    "Segmented rows have square outer corners:\n" + violations.joinToString("\n")
  }
}

private data class CornerSample(
  val name: String,
  val x: Float,
  val y: Float,
  val outsideY: Float,
  val fillY: Float,
)

private fun cornerViolations(row: SemanticsNode, bitmap: Bitmap): List<String> {
  val bounds = row.boundsInRoot
  val inset = 2f
  val outside = 4f
  val centerY = (bounds.top + bounds.bottom) / 2
  val samples = mutableListOf<CornerSample>()
  fun add(name: String, x: Float, y: Float, outsideY: Float) {
    samples += CornerSample(name, x, y, outsideY, centerY)
  }
  val position = row.config.getOrNull(IslandSegmentKey) ?: return emptyList()
  if (
    (position == IslandSegment.Single || position == IslandSegment.First) &&
      !row.isClippedByViewport(top = true)
  ) {
    add("top start", bounds.left + inset, bounds.top + inset, bounds.top - outside)
    add("top end", bounds.right - inset, bounds.top + inset, bounds.top - outside)
  }
  if (
    (position == IslandSegment.Single || position == IslandSegment.Last) &&
      !row.isClippedByViewport(top = false)
  ) {
    add("bottom start", bounds.left + inset, bounds.bottom - inset, bounds.bottom + outside)
    add("bottom end", bounds.right - inset, bounds.bottom - inset, bounds.bottom + outside)
  }
  return samples.mapNotNull { sample ->
    val x = sample.x.roundToInt()
    val y = sample.y.roundToInt()
    val outsideY = sample.outsideY.roundToInt()
    val fillY = sample.fillY.roundToInt()
    if (
      x !in 0 until bitmap.width ||
        y !in 0 until bitmap.height ||
        outsideY !in 0 until bitmap.height ||
        fillY !in 0 until bitmap.height
    ) {
      return@mapNotNull null
    }
    val corner = Color(bitmap[x, y])
    val background = Color(bitmap[x, outsideY])
    if (!sameColor(corner, background)) {
      "${row.describe()} ${sample.name} corner shows ${corner.toHex()}, background at y=$outsideY is ${background.toHex()}"
    } else null
  }
}

/**
 * A row can start above a scroll viewport's top edge (or end below its bottom edge). Its visible
 * edge is a straight cut, not the row's own corner, so that edge carries no shape information.
 */
private fun SemanticsNode.isClippedByViewport(top: Boolean): Boolean {
  var current = parent
  while (current != null) {
    if (current.isScrollContainer()) {
      val viewport = current.boundsInRoot
      if (top && boundsInRoot.top <= viewport.top + 1f) return true
      if (!top && boundsInRoot.bottom >= viewport.bottom - 1f) return true
    }
    current = current.parent
  }
  return false
}

/** Compares drawn pixels with a small tolerance for a slowly changing tonal background. */
private fun sameColor(first: Color, second: Color, tolerance: Float = 6f): Boolean =
  maxOf(
    abs(first.red - second.red),
    abs(first.green - second.green),
    abs(first.blue - second.blue),
  ) * 255f <= tolerance

private fun Color.toHex(): String =
  "${(red * 255).roundToInt().toString(16).padStart(2, '0')}" +
    "${(green * 255).roundToInt().toString(16).padStart(2, '0')}" +
    "${(blue * 255).roundToInt().toString(16).padStart(2, '0')}"

/** Runs the layout guards with the shared spacing tokens. */
fun ComposeTestRule.assertScreenLayout(minGap: Dp = AppTheme.spacing.xxs) {
  assertNoTouchingSiblings(minGap)
  assertNoClippedSingleLineText()
  assertIslandContentInset()
  assertSegmentedRowCorners()
}

private fun SemanticsNode.isDescendantOf(ancestor: SemanticsNode): Boolean {
  var current = parent
  while (current != null) {
    if (current.id == ancestor.id) return true
    current = current.parent
  }
  return false
}

/**
 * Text under `clearAndSetSemantics` (for example a measurement-only copy in a `SubcomposeLayout`)
 * is hidden from the semantics tree. The unmerged tree still holds it, but it is not part of the
 * screen this guard inspects.
 */
private fun SemanticsNode.isClearedFromSemantics(): Boolean {
  var current: SemanticsNode? = this
  while (current != null) {
    if (current.config.isClearingSemantics) return true
    current = current.parent
  }
  return false
}

/** A text field is checked as a whole; its own label and placeholder are inside that node. */
private fun SemanticsNode.isContentInRow(): Boolean =
  (isText() && !isInsideTextField()) || isTextField()

private fun SemanticsNode.isTextField(): Boolean =
  config.getOrNull(SemanticsProperties.EditableText) != null ||
    config.getOrNull(SemanticsActions.SetText) != null ||
    config.getOrNull(SemanticsProperties.Password) != null

private fun SemanticsNode.insetViolations(row: Rect, required: Float): List<String> {
  val bounds = boundsInRoot
  if (!bounds.isValid() || !bounds.intersectsRoot(row)) return emptyList()
  val left = bounds.left - row.left
  val right = row.right - bounds.right
  return buildList {
    if (left < required - tolerancePx) {
      add("${describe()} is ${left.roundToInt()}px from the island's left edge")
    }
    if (right < required - tolerancePx) {
      add("${describe()} is ${right.roundToInt()}px from the island's right edge")
    }
  }
}

private fun ComposeTestRule.allRoots(
  useUnmergedTree: Boolean = false,
): List<Pair<Rect, List<SemanticsNode>>> =
  onAllNodes(isRoot(), useUnmergedTree = useUnmergedTree).fetchSemanticsNodes().map { root ->
    val bounds = Rect(0f, 0f, root.size.width.toFloat(), root.size.height.toFloat())
    bounds to root.allNodes()
  }

private fun SemanticsNode.allNodes(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.allNodes() }

private fun List<SemanticsNode>.isSelectableGroup(): Boolean =
  firstOrNull()?.parent?.config?.getOrNull(SemanticsProperties.SelectableGroup) != null

/** Only two items of the very same declared list form one composite control. */
private fun SemanticsNode.isListItemOfSameCollection(other: SemanticsNode): Boolean {
  if (
    config.getOrNull(SemanticsProperties.CollectionItemInfo) == null ||
      other.config.getOrNull(SemanticsProperties.CollectionItemInfo) == null
  ) {
    return false
  }
  return sameCollectionOwner(nearestCollectionAncestor()?.id, other.nearestCollectionAncestor()?.id)
}

/** True only when both items resolve to the same declared collection. */
fun sameCollectionOwner(firstOwnerId: Int?, secondOwnerId: Int?): Boolean =
  firstOwnerId != null && firstOwnerId == secondOwnerId

private fun SemanticsNode.nearestCollectionAncestor(): SemanticsNode? {
  var current = parent
  while (current != null) {
    if (current.config.getOrNull(SemanticsProperties.CollectionInfo) != null) return current
    current = current.parent
  }
  return null
}

private fun violationsWithin(
  siblings: List<SemanticsNode>,
  required: Float,
  root: Rect,
): List<String> {
  val candidates = siblings.filter { it.isCandidate(root) }
  val groupLimit = if (siblings.isSelectableGroup()) 0f else required
  val violations = mutableListOf<String>()
  for (first in candidates.indices) {
    for (second in first + 1 until candidates.size) {
      val a = candidates[first]
      val b = candidates[second]
      if (!a.isInteractive() && !b.isInteractive()) continue
      val gap = edgeGap(a.boundsInRoot, b.boundsInRoot) ?: continue
      val limit = if (a.isListItemOfSameCollection(b)) 0f else groupLimit
      val threshold = if (limit == 0f) 0f else limit - tolerancePx
      if (gap < threshold) {
        violations += "${a.describe()} and ${b.describe()}: gap ${gap.toInt()}px"
      }
    }
  }
  return violations
}

private fun SemanticsNode.isCandidate(root: Rect): Boolean =
  (isInteractive() || isText()) &&
    boundsInRoot.isValid() &&
    boundsInRoot.intersectsRoot(root) &&
    !isScrollContainer() &&
    !isInsideTextField()

private fun SemanticsNode.isInteractive(): Boolean =
  config.getOrNull(SemanticsProperties.Role) in interactiveRoles ||
    config.getOrNull(SemanticsActions.OnClick) != null ||
    config.getOrNull(SemanticsActions.OnLongClick) != null ||
    config.getOrNull(SemanticsActions.SetText) != null ||
    config.getOrNull(SemanticsActions.SetProgress) != null ||
    config.getOrNull(SemanticsProperties.Selected) != null ||
    config.getOrNull(SemanticsProperties.ToggleableState) != null ||
    config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null ||
    config.getOrNull(SemanticsProperties.EditableText) != null

private fun SemanticsNode.isText(): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true

private fun SemanticsNode.isScrollContainer(): Boolean =
  config.getOrNull(SemanticsActions.ScrollBy) != null ||
    config.getOrNull(SemanticsActions.ScrollByOffset) != null ||
    config.getOrNull(SemanticsActions.ScrollToIndex) != null ||
    config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null ||
    config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null

internal fun SemanticsNode.isInsideTextField(): Boolean {
  // Start at the node: the editable node itself holds the text, not only its descendants.
  var current: SemanticsNode? = this
  while (current != null) {
    if (
      current.config.getOrNull(SemanticsProperties.EditableText) != null ||
        current.config.getOrNull(SemanticsActions.SetText) != null ||
        current.config.getOrNull(SemanticsProperties.Password) != null
    ) {
      return true
    }
    current = current.parent
  }
  return false
}

/** Null for diagonal neighbours: only pairs that overlap on the other axis have an edge gap. */
private fun edgeGap(a: Rect, b: Rect): Float? {
  val horizontalOverlap = a.left < b.right && b.left < a.right
  val verticalOverlap = a.top < b.bottom && b.top < a.bottom
  return when {
    horizontalOverlap && verticalOverlap ->
      -minOf(
        minOf(a.right, b.right) - maxOf(a.left, b.left),
        minOf(a.bottom, b.bottom) - maxOf(a.top, b.top),
      )
    horizontalOverlap -> if (a.bottom <= b.top) b.top - a.bottom else a.top - b.bottom
    verticalOverlap -> if (a.right <= b.left) b.left - a.right else a.left - b.right
    else -> null
  }
}

private fun Rect.intersectsRoot(root: Rect): Boolean =
  left < root.right && right > root.left && top < root.bottom && bottom > root.top

internal fun Rect.isValid(): Boolean =
  width > 0f &&
    height > 0f &&
    left.isFinite() &&
    top.isFinite() &&
    right.isFinite() &&
    bottom.isFinite()

private fun SemanticsNode.isFaded(): Boolean {
  var current: SemanticsNode? = this
  while (current != null) {
    if (current.config.getOrNull(FadedOverflow) == true) return true
    current = current.parent
  }
  return false
}

/**
 * Shared with [ComposeTestRule.assertLayoutInvariants] so mid-word breaks have one detector. A
 * break at whitespace or a hyphen is legal, and so is one at a URL or path delimiter. When
 * [lineWidth] is supplied, a word that is wider than that line is exempt: it cannot be kept whole.
 * Pass null to report every break, which is what a root-scoped invariant check needs because its
 * bounds may be narrower than the box the text actually wraps in.
 */
internal fun midWordViolations(node: SemanticsNode, lineWidth: Float? = null): List<String> {
  val action =
    node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return emptyList()
  val layouts = mutableListOf<TextLayoutResult>()
  if (!action(layouts)) return emptyList()
  return layouts.flatMap { layout ->
    val input = layout.layoutInput
    val text = input.text.text
    if (text.isEmpty() || (lineWidth != null && lineWidth <= 0f)) return@flatMap emptyList()
    val measurer =
      TextMeasurer(
        input.fontFamilyResolver,
        input.defaultLocaleList,
        input.density,
        input.layoutDirection,
        Int.MAX_VALUE,
      )
    (0 until layout.lineCount - 1).mapNotNull { line ->
      val end = layout.getLineEnd(line, visibleEnd = true)
      if (
        end <= 0 ||
          end >= text.length ||
          text[end].isWordBreak() ||
          text[end - 1] == '-' ||
          text[end - 1] == '\u200B' ||
          isUrlBoundary(text, end)
      )
        return@mapNotNull null
      // The whole word is measured with the text's own style. A word wider than the line cannot be
      // moved as a whole, so that exemption applies only when a line width was supplied.
      var start = end
      while (start > 0 && !text[start - 1].isWordBreak()) start--
      var stop = end
      while (stop < text.length && !text[stop].isWordBreak()) stop++
      val word = text.substring(start, stop)
      val fits =
        lineWidth == null ||
          measurer.measure(word, input.style).size.width <= lineWidth + tolerancePx
      if (fits) "${node.describe()} wraps inside '$word' at $end" else null
    }
  }
}

private fun Char.isWordBreak(): Boolean = isWhitespace() || this == '-' || this == '\u200B'

private val queryDelimiters = setOf('?', '&', '=')

/**
 * A slash is a legal boundary on either side of the break; a query delimiter starts one. Both are
 * accepted only inside a token that looks like a URL or a path. Plain words have none of these
 * characters, so splitting one still fails the guard.
 */
private fun isUrlBoundary(text: String, end: Int): Boolean {
  val legal = text[end] == '/' || text[end] in queryDelimiters || text[end - 1] == '/'
  if (!legal) return false
  var start = end
  while (start > 0 && !text[start - 1].isWhitespace()) start--
  var stop = end
  while (stop < text.length && !text[stop].isWhitespace()) stop++
  val token = text.substring(start, stop)
  return token.contains('/') && (token.contains("://") || token.count { it == '/' } > 1)
}

private fun clippingViolation(node: SemanticsNode): List<String> {
  val action =
    node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return emptyList()
  val layouts = mutableListOf<TextLayoutResult>()
  if (!action(layouts)) return emptyList()
  // The full single-line width is the one that gets cut off; minIntrinsicWidth only measures the
  // longest word, so it misses an ordinary clipped label whose words each fit on their own.
  return layouts
    .filter { it.layoutInput.maxLines == 1 && it.isActuallyClipped() }
    .map { "${node.describe()} clips in ${it.size}" }
}

/**
 * `hasVisualOverflow` is also true for healthy text in a full-width column: the paragraph fills the
 * available space while the glyphs are narrower. Comparing the intrinsic width with the measured
 * width tells a real clip from that false positive.
 */
internal fun TextLayoutResult.isActuallyClipped(): Boolean =
  multiParagraph.intrinsics.maxIntrinsicWidth > size.width + tolerancePx

private fun SemanticsNode.describe(): String {
  val text =
    config
      .getOrNull(SemanticsProperties.Text)
      ?.joinToString(" ") { it.text }
      ?.takeIf { it.isNotBlank() }
      ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf {
        it.isNotBlank()
      }
      ?: allNodes()
        .mapNotNull {
          it.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { t -> t.text }
        }
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .takeIf { it.isNotBlank() }
      ?: "<no text>"
  return "$text at ${boundsInRoot}"
}
