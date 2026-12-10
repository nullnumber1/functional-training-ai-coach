package com.nullnumber1.aifit.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Collects the critical user journey for the app. The flow starts with a cold launch and only uses
 * local data: onboarding is completed without an AI provider, and the remaining screens are reached
 * through their labels. A workout detail is only opened when the device already has a stored
 * workout; history without one has no detail screen to exercise.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
  @get:Rule val baselineProfileRule = BaselineProfileRule()

  @Test
  fun criticalUserJourney() =
    baselineProfileRule.collect(packageName = APP_PACKAGE) {
      pressHome()
      startActivityAndWait()

      val device = this.device
      completeOnboardingIfShown(device)
      awaitLabel(device, TODAY_LABELS)
      openHistoryAndDetail(device)
      searchExercises(device)
      awaitLabel(device, SETTINGS_LABELS).click()
    }
}

internal const val APP_PACKAGE = "com.nullnumber1.aifit"
private const val UI_TIMEOUT_MS = 5_000L
private const val SEARCH_QUERY = "squat"
private const val EDIT_TEXT_CLASS = "android.widget.EditText"

private val TODAY_LABELS = listOf("Today", "Сегодня")
private val HISTORY_LABELS = listOf("History", "История")
private val EXERCISES_LABELS = listOf("Exercises", "Упражнения")
private val SETTINGS_LABELS = listOf("Settings", "Настройки")
private val SEED_HINTS =
  listOf(
    "Tell the coach about yourself: goals, experience, limits",
    "Цели, опыт и ограничения",
  )
private val NEXT_LABELS = listOf("Next", "Далее")
private val FINISH_LABELS = listOf("Finish", "Готово")
private val FREQUENCY_TWO = listOf("2 per week", "2 раза")
private val EMPTY_HISTORY = listOf("No workouts yet", "Тренировок пока нет")
private val WORKOUT_STATUSES =
  listOf(
    "Completed",
    "Generated",
    "In progress",
    "Cancelled",
    "Завершена",
    "Создана",
    "В процессе",
    "Отменена",
  )
private val DETAIL_SECTIONS = listOf("Blocks", "Блоки")
private val SEARCH_HINTS = listOf("Search exercises", "Поиск упражнений")
private val SEARCH_RESULT_TITLES = listOf("Squat", "Приседания")
private val START_TEXT =
  Pattern.compile(
    ".*(?:" + (SEED_HINTS + TODAY_LABELS).joinToString("|") { Pattern.quote(it) } + ").*",
  )

/** Returns the first matching label, waiting for the screen to settle without a fixed sleep. */
private fun awaitLabel(device: UiDevice, labels: List<String>): UiObject2 =
  labels.firstNotNullOfOrNull { label ->
    device.wait(Until.findObject(By.text(label)), UI_TIMEOUT_MS)
  } ?: error("No label from $labels was shown")

/** Same as [awaitLabel] for text merged into a composite row by Compose semantics. */
private fun awaitContaining(device: UiDevice, labels: List<String>): UiObject2? =
  labels.firstNotNullOfOrNull { label ->
    device.wait(Until.findObject(By.textContains(label)), UI_TIMEOUT_MS)
  }

private fun clickLabel(device: UiDevice, labels: List<String>) {
  awaitLabel(device, labels).click()
}

private fun completeOnboardingIfShown(device: UiDevice) {
  // The pre-filled seed and the default inventory make every step valid without an AI provider.
  val firstScreen =
    device.wait(Until.findObject(By.text(START_TEXT)), UI_TIMEOUT_MS)
      ?: error("Neither onboarding nor Today was shown after the cold launch")
  if (firstScreen.text in TODAY_LABELS) return
  clickLabel(device, NEXT_LABELS)
  clickLabel(device, FREQUENCY_TWO)
  clickLabel(device, NEXT_LABELS)
  clickLabel(device, NEXT_LABELS)
  clickLabel(device, FINISH_LABELS)
  awaitLabel(device, TODAY_LABELS)
}

private fun openHistoryAndDetail(device: UiDevice) {
  clickLabel(device, HISTORY_LABELS)
  if (awaitContaining(device, EMPTY_HISTORY) != null) return
  val row = awaitContaining(device, WORKOUT_STATUSES) ?: return
  row.click()
  awaitLabel(device, DETAIL_SECTIONS)
  device.pressBack()
}

private fun searchExercises(device: UiDevice) {
  clickLabel(device, EXERCISES_LABELS)
  // The hint is a placeholder Text inside the field; setting text on it is a no-op, so type into
  // the editable node instead.
  awaitLabel(device, SEARCH_HINTS).click()
  val field =
    device.wait(Until.findObject(By.clazz(EDIT_TEXT_CLASS)), UI_TIMEOUT_MS)
      ?: error("Exercise search field is not editable")
  field.text = SEARCH_QUERY
  checkNotNull(awaitContaining(device, SEARCH_RESULT_TITLES)) {
    "Search for $SEARCH_QUERY produced no visible exercise"
  }
  // The bottom navigation is hidden while the keyboard is open.
  device.pressBack()
}
