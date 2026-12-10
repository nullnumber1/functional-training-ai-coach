package com.nullnumber1.aifit.features.history.list

import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals

class HistoryGroupingTest {

  @Test
  fun `rows are grouped by month in supplied order`() {
    val dec28 = row("a", LocalDate.of(2026, 12, 28))
    val dec5 = row("b", LocalDate.of(2026, 12, 5))
    val nov30 = row("c", LocalDate.of(2026, 11, 30))

    assertEquals(
      listOf(
        YearMonth.of(2026, 12) to listOf(dec28, dec5),
        YearMonth.of(2026, 11) to listOf(nov30),
      ),
      groupByMonth(listOf(dec28, dec5, nov30)),
    )
  }

  @Test
  fun `order is not sorted or reversed`() {
    val older = row("a", LocalDate.of(2026, 11, 30))
    val newer = row("b", LocalDate.of(2026, 12, 5))

    assertEquals(
      listOf(
        YearMonth.of(2026, 11) to listOf(older),
        YearMonth.of(2026, 12) to listOf(newer),
      ),
      groupByMonth(listOf(older, newer)),
    )
  }

  @Test fun `empty input has no sections`() = assertEquals(emptyList(), groupByMonth(emptyList()))

  @Test
  fun `main kind skips the warm-up`() =
    assertEquals(BlockKind.Metcon, mainKind(listOf(BlockKind.Warmup, BlockKind.Metcon)))

  @Test
  fun `strength wins over metcon and mobility`() =
    assertEquals(
      BlockKind.Strength,
      mainKind(listOf(BlockKind.Mobility, BlockKind.Metcon, BlockKind.Strength)),
    )

  @Test
  fun `warm-up only workout is a warm-up`() =
    assertEquals(BlockKind.Warmup, mainKind(listOf(BlockKind.Warmup)))

  @Test fun `no blocks has no main kind`() = assertEquals(null, mainKind(emptyList()))

  private fun row(id: String, date: LocalDate) =
    HistoryRowUi(
      id = id,
      date = date,
      title = "Session $id",
      durationMinutes = 45,
      blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength),
      effort = 7,
      status = WorkoutStatus.Completed,
    )
}
