package com.nullnumber1.aifit.core.ai.structured

private const val BLOCKS_KEY = "blocks"
private const val ROOT_OBJECT_DEPTH = 1
private const val BLOCKS_ARRAY_DEPTH = 2
private const val BLOCK_OBJECT_DEPTH = 3
private const val NO_KEY_MATCH = -1

/** Coarse stage of a streaming workout generation or rework request. */
enum class WorkoutStreamStage {
  Connecting,
  Receiving,
  Validating,
  Repairing,
}

/** Live progress snapshot emitted while a workout plan streams from the model. */
data class WorkoutStreamProgress(
  val stage: WorkoutStreamStage,
  val receivedChars: Int = 0,
  val completedBlocks: Int = 0,
)

/**
 * Incremental character-by-character scanner over an incomplete `WorkoutPlan` JSON stream. Counts
 * closed top-level block objects inside the root `"blocks"` array in O(delta.length) per [feed]
 * call without regular expressions and without throwing on malformed or truncated input.
 */
internal class PartialWorkoutBlocksCounter {
  private enum class RootState {
    BeforeRoot,
    InRoot,
    Done,
  }

  private enum class BlocksState {
    Searching,
    AwaitingColon,
    AwaitingArrayOpen,
    InBlocksArray,
    Finished,
  }

  private var rootState = RootState.BeforeRoot
  private var blocksState = BlocksState.Searching
  private var depth = 0
  private var inString = false
  private var escaped = false
  private var expectRootKey = false
  private var inBlockObject = false
  private var keyMatchIndex = NO_KEY_MATCH

  var completedBlocks: Int = 0
    private set

  /** Consumes the next stream [delta] and returns the updated [completedBlocks] count. */
  fun feed(delta: String): Int {
    for (ch in delta) {
      step(ch)
    }
    return completedBlocks
  }

  /** Clears the block count and restores the scanner to its initial state. */
  fun reset() {
    rootState = RootState.BeforeRoot
    blocksState = BlocksState.Searching
    depth = 0
    inString = false
    escaped = false
    expectRootKey = false
    inBlockObject = false
    keyMatchIndex = NO_KEY_MATCH
    completedBlocks = 0
  }

  private fun step(ch: Char) {
    when (rootState) {
      RootState.BeforeRoot ->
        if (ch == '{') {
          rootState = RootState.InRoot
          depth = ROOT_OBJECT_DEPTH
          expectRootKey = true
        }
      RootState.InRoot -> if (inString) consumeStringChar(ch) else consumeStructuralChar(ch)
      RootState.Done -> Unit
    }
  }

  private fun consumeStringChar(ch: Char) {
    when {
      escaped -> {
        escaped = false
        keyMatchIndex = NO_KEY_MATCH
      }
      ch == '\\' -> {
        escaped = true
        keyMatchIndex = NO_KEY_MATCH
      }
      ch == '"' -> finishString()
      keyMatchIndex >= 0 -> advanceKeyMatch(ch)
    }
  }

  private fun finishString() {
    inString = false
    if (keyMatchIndex == BLOCKS_KEY.length) {
      blocksState = BlocksState.AwaitingColon
    }
    keyMatchIndex = NO_KEY_MATCH
    if (depth == ROOT_OBJECT_DEPTH && expectRootKey) {
      expectRootKey = false
    }
  }

  private fun advanceKeyMatch(ch: Char) {
    keyMatchIndex =
      if (keyMatchIndex < BLOCKS_KEY.length && ch == BLOCKS_KEY[keyMatchIndex]) {
        keyMatchIndex + 1
      } else {
        NO_KEY_MATCH
      }
  }

  private fun consumeStructuralChar(ch: Char) {
    if (ch.isWhitespace() || advanceBlocksHeader(ch)) return
    when (ch) {
      '"' -> startString()
      '{' -> openObject()
      '}' -> closeObject()
      '[' -> depth++
      ']' -> closeArray()
      ',' -> if (depth == ROOT_OBJECT_DEPTH) expectRootKey = true
    }
  }

  private fun advanceBlocksHeader(ch: Char): Boolean =
    when (blocksState) {
      BlocksState.AwaitingColon -> {
        blocksState = if (ch == ':') BlocksState.AwaitingArrayOpen else BlocksState.Searching
        ch == ':'
      }
      BlocksState.AwaitingArrayOpen -> {
        if (ch == '[') {
          depth++
          blocksState = BlocksState.InBlocksArray
          true
        } else {
          blocksState = BlocksState.Searching
          false
        }
      }
      BlocksState.Searching,
      BlocksState.InBlocksArray,
      BlocksState.Finished -> false
    }

  private fun startString() {
    inString = true
    keyMatchIndex =
      if (depth == ROOT_OBJECT_DEPTH && expectRootKey && blocksState == BlocksState.Searching) {
        0
      } else {
        NO_KEY_MATCH
      }
  }

  private fun openObject() {
    if (blocksState == BlocksState.InBlocksArray && depth == BLOCKS_ARRAY_DEPTH) {
      inBlockObject = true
    }
    depth++
  }

  private fun closeObject() {
    if (depth == BLOCK_OBJECT_DEPTH && blocksState == BlocksState.InBlocksArray && inBlockObject) {
      completedBlocks++
      inBlockObject = false
    }
    closeContainer()
  }

  private fun closeArray() {
    closeContainer()
  }

  private fun closeContainer() {
    depth--
    if (depth <= BLOCKS_ARRAY_DEPTH) {
      inBlockObject = false
    }
    if (blocksState == BlocksState.InBlocksArray && depth < BLOCKS_ARRAY_DEPTH) {
      blocksState = BlocksState.Finished
    }
    if (depth <= 0) {
      depth = 0
      rootState = RootState.Done
    }
  }
}
