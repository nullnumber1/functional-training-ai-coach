package com.nullnumber1.aifit.core.ai.usecase.reworktest

import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.ContextSection
import com.nullnumber1.aifit.core.ai.prompt.ReworkMessages
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.ai.usecase.FakeEquipmentPool
import com.nullnumber1.aifit.core.ai.usecase.FakeJournal
import com.nullnumber1.aifit.core.ai.usecase.FakePlaces
import com.nullnumber1.aifit.core.ai.usecase.FakeProfile
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.ai.usecase.FakeWorkouts
import com.nullnumber1.aifit.core.ai.usecase.KEY
import com.nullnumber1.aifit.core.ai.usecase.QueuedChatClient
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.ReworkWorkout
import com.nullnumber1.aifit.core.ai.usecase.Saved
import com.nullnumber1.aifit.core.ai.usecase.ai
import com.nullnumber1.aifit.core.ai.usecase.catalog
import com.nullnumber1.aifit.core.ai.usecase.checkin
import com.nullnumber1.aifit.core.ai.usecase.fixedClock
import com.nullnumber1.aifit.core.ai.usecase.inventory
import com.nullnumber1.aifit.core.ai.usecase.placeWith
import com.nullnumber1.aifit.core.ai.usecase.profile
import com.nullnumber1.aifit.core.ai.usecase.success
import com.nullnumber1.aifit.core.ai.usecase.zone
import com.nullnumber1.aifit.core.ai.weather.FakeWeather
import com.nullnumber1.aifit.core.catalog.appTextLanguage
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val TODAY: LocalDate = LocalDate.parse("2026-12-06")

private val context =
  CoachContext(
    sections = listOf(ContextSection("Seed", "synthetic seed")),
    includedWorkoutIds = emptyList(),
    estimatedTokens = 12,
    overBudget = false,
  )

private val plan =
  WorkoutPlan(
    "Synthetic session",
    "Synthetic rationale.",
    40,
    listOf(
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(Item("squat", null, 3, 8, null, null, null, Load(40.0, null, null), 90, null)),
        null,
      ),
    ),
  )

private fun record() =
  WorkoutRecord(
    "w1",
    Instant.fromEpochMilliseconds(1_794_000_000_000L),
    WorkoutStatus.InProgress,
    checkin,
    plan,
    1,
    emptyList(),
    emptyList(),
    emptyList(),
    null,
    null,
  )

private fun firstLine(language: TextLanguage): String =
  ReworkMessages.build(context, record(), emptySet(), "feedback", TODAY, language)[1]
    .content
    .lines()
    .first()

class ReworkLanguageTest {
  @Test
  fun `russian and english app languages reach the rework request`() {
    assertEquals("Response language: Russian", firstLine(TextLanguage.RU))
    assertEquals("Response language: English", firstLine(TextLanguage.EN))
  }

  @Test
  fun `an unknown locale gives an english rework answer`() {
    val language = appTextLanguage(listOf(Locale.forLanguageTag("de")), Locale.forLanguageTag("ru"))

    assertEquals(TextLanguage.EN, language)
    assertEquals("Response language: English", firstLine(language))
  }

  @Test
  fun `the rework use case passes the app language into the request`() = runTest {
    val client = QueuedChatClient(listOf(success(Json.encodeToString(plan))))
    val reworker =
      ReworkWorkout(
        FakeSettings(ai, KEY),
        FakeProfile(profile),
        FakePlaces(listOf(placeWith(inventory))),
        FakeEquipmentPool(),
        FakeCatalog(catalog, TextLanguage.RU),
        FakeWorkouts(listOf(record()), mutableListOf<Saved>(), mutableListOf()),
        FakeJournal(null),
        ChatClientProvider { client },
        FakeWeather(),
        fixedClock,
        zone,
      )

    assertEquals(ReworkOutcome.Reworked, reworker.rework("w1", "make it lighter"))
    assertEquals(
      "Response language: Russian",
      client.calls.single().last { it.role == ChatRole.USER }.content.lines().first(),
    )
  }
}
