package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsBudgetLocaleTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(qualifiers = "ru")
  fun `budget uses Russian number grouping`() {
    renderSettings()

    val budget = budgetText()
    assertTrue("Unexpected Russian budget: $budget", RUSSIAN_GROUPING.containsMatchIn(budget))
    assertFalse("English grouping in Russian budget: $budget", "16,000" in budget)
  }

  @Test
  @Config(qualifiers = "en")
  fun `budget uses English number grouping`() {
    renderSettings()

    val budget = budgetText()
    assertTrue("Unexpected English budget: $budget", "16,000" in budget)
    assertFalse(
      "Russian grouping in English budget: $budget",
      RUSSIAN_GROUPING.containsMatchIn(budget),
    )
  }

  private fun renderSettings() {
    compose.setContent {
      AppTheme { Surface { NoOpSettingsContent(previewSettingsUiState, Modifier.fillMaxSize()) } }
    }
  }

  /** The supporting text of the budget row is the only one naming tokens. */
  private fun budgetText(): String =
    compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().texts().firstOrNull {
      "token" in it || "токен" in it
    } ?: error("Budget row text not found")

  private fun SemanticsNode.texts(): List<String> =
    listOfNotNull(config.getOrNull(SemanticsProperties.Text)?.joinToString()) +
      children.flatMap { it.texts() }

  private companion object {
    val RUSSIAN_GROUPING = Regex("16[\\u00A0\\u202F]000")
  }
}
