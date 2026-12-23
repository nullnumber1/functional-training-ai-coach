package com.nullnumber1.aifit.acceptance

import androidx.navigation3.runtime.NavKey
import com.nullnumber1.aifit.navigation.Destination
import com.nullnumber1.aifit.openTodayPreview
import com.nullnumber1.aifit.popIfNotRoot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val PREVIEWED = "previewed-workout"
private const val OTHER_PREVIEWED = "other-workout"

/** Acceptance tests of #717, part 2: quick taps on Today open one preview of a workout. */
class OnePreviewAcceptanceTest {
  @Test fun `the hero and then a block row`() = assertFirstTapWins(null, 2)

  @Test fun `a block row and then the hero`() = assertFirstTapWins(2, null)

  @Test fun `two different block rows`() = assertFirstTapWins(0, 2)

  @Test fun `several quick taps`() = assertFirstTapWins(1, null, 2, 0, 1)

  @Test fun `two taps on one block row`() = assertFirstTapWins(2, 2)

  @Test
  fun `Back after two quick taps returns to Today`() {
    val stack = home()
    openTodayPreview(stack, PREVIEWED, null)
    openTodayPreview(stack, PREVIEWED, 2)

    popIfNotRoot(stack)

    assertEquals(home(), stack)
  }

  @Test
  fun `another block opens after Back`() {
    val stack = home()
    openTodayPreview(stack, PREVIEWED, 1)
    popIfNotRoot(stack)

    openTodayPreview(stack, PREVIEWED, 2)

    assertEquals(home() + Destination.WorkoutPreview(PREVIEWED, 2), stack)
  }

  @Test
  fun `the preview of another workout opens`() {
    val stack = home()
    openTodayPreview(stack, PREVIEWED, 1)

    openTodayPreview(stack, OTHER_PREVIEWED, 1)

    assertEquals(Destination.WorkoutPreview(OTHER_PREVIEWED, 1), stack.last())
    assertEquals(3, stack.size)
  }

  @Test
  fun `a stack saved with two previews still opens and leads back to Today`() {
    val saved =
      listOf<Destination>(
        Destination.Home,
        Destination.WorkoutPreview(PREVIEWED),
        Destination.WorkoutPreview(PREVIEWED, 2),
      )
    val format = ListSerializer(Destination.serializer())
    val restored = Json.decodeFromString(format, Json.encodeToString(format, saved))
    val stack = restored.toMutableList<NavKey>()
    assertEquals<List<NavKey>>(saved, stack)

    repeat(2) { popIfNotRoot(stack) }

    assertEquals(home(), stack)
  }

  private fun assertFirstTapWins(vararg blocks: Int?) {
    val stack = home()

    blocks.forEach { openTodayPreview(stack, PREVIEWED, it) }

    assertEquals(home() + Destination.WorkoutPreview(PREVIEWED, blocks.first()), stack)
  }

  private fun home(): MutableList<NavKey> = mutableListOf(Destination.Home)
}
