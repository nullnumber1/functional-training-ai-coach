package com.nullnumber1.aifit.features.history.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The shared-element header uses TwoRowsTopAppBar, but its date must sit exactly where the
 * LargeFlexibleTopAppBar of the other screens puts it. The reference is measured in this test,
 * never hard-coded, so an offset compensation (draw-only shift with a reserved gap) fails it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryHeaderSpacingTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `summary gap matches large flexible header at normal font`() = checkGap()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1.15f)
  fun `summary gap matches large flexible header at font scale 1 15`() = checkGap()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1.3f)
  fun `summary gap matches large flexible header at font scale 1 3`() = checkGap()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1.5f)
  fun `summary gap matches large flexible header at font scale 1 5`() = checkGap()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1.8f)
  fun `summary gap matches large flexible header at font scale 1 8`() = checkGap()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `summary gap matches large flexible header at large font`() = checkGap()

  private fun checkGap() {
    var reference by mutableStateOf(true)
    compose.setContent {
      AppTheme {
        Surface {
          if (reference) LargeFlexibleReference() else HistoryDetailScreen(sampleDetailContent, {})
        }
      }
    }
    compose.waitForIdle()
    val referenceGap = gapToCard(REFERENCE_CARD)
    val referenceCardTop = cardTop(REFERENCE_CARD)

    reference = false
    compose.waitForIdle()
    val actualGap = gapToCard(HISTORY_SUMMARY_CARD_TAG)
    val actualCardTop = cardTop(HISTORY_SUMMARY_CARD_TAG)

    val tolerancePx = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      abs(actualGap - referenceGap) <= tolerancePx,
      "date-to-summary gap $actualGap differs from LargeFlexibleTopAppBar $referenceGap",
    )
    assertTrue(
      abs(actualCardTop - referenceCardTop) <= tolerancePx,
      "first summary card top $actualCardTop differs from LargeFlexibleTopAppBar $referenceCardTop",
    )
  }

  private fun gapToCard(tag: String): Float =
    cardTop(tag) -
      compose
        .onNodeWithText(ENGLISH_DATE_FORMATTER.full(sampleDetailContent.date))
        .fetchSemanticsNode()
        .boundsInRoot
        .bottom

  private fun cardTop(tag: String): Float =
    compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top

  @Composable
  private fun ReferenceTitle() {
    val compact = LocalTextStyle.current.fontSize <= MaterialTheme.typography.titleLarge.fontSize
    Text(
      sampleDetailContent.title,
      style =
        if (compact) MaterialTheme.typography.titleLarge
        else MaterialTheme.typography.headlineLarge,
    )
  }

  @Composable
  private fun ReferenceSubtitle() {
    val compact = LocalTextStyle.current.fontSize <= MaterialTheme.typography.labelMedium.fontSize
    Text(
      ENGLISH_DATE_FORMATTER.full(sampleDetailContent.date),
      style =
        if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
      modifier = if (compact) Modifier.padding(bottom = AppTheme.spacing.s) else Modifier,
    )
  }

  /** Same title, date, icons, colours, scroll behaviour and content padding as the real screen. */
  @Composable
  private fun LargeFlexibleReference() {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize()) {
      LargeFlexibleTopAppBar(
        // The reference follows the real screen's compact collapsed title; the expanded title keeps
        // the same headline style, so the measured expanded date-to-card gap stays comparable.
        title = { ReferenceTitle() },
        subtitle = { ReferenceSubtitle() },
        navigationIcon = {
          IconButton({}) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
        },
        actions = { IconButton({}) { Icon(Icons.Outlined.Delete, contentDescription = null) } },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
          ),
        scrollBehavior = scroll,
      )
      ReferenceBody(scroll)
    }
  }

  @Composable
  private fun ReferenceBody(scroll: TopAppBarScrollBehavior) {
    Column(
      Modifier.fillMaxWidth()
        .nestedScroll(scroll.nestedScrollConnection)
        .verticalScroll(rememberScrollState())
        .padding(AppTheme.spacing.l),
    ) {
      Box(Modifier.testTag(REFERENCE_CARD).fillMaxWidth().height(64.dp))
    }
  }

  private companion object {
    const val REFERENCE_CARD = "reference_summary_card"
    val ENGLISH_DATE_FORMATTER = AppDateFormatter(Locale.ENGLISH)
  }
}
