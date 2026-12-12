package com.nullnumber1.aifit.features.onboarding

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Keyboard insets keep the place field and the picker field with their actions reachable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingPlacesKeyboardTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `places step keeps the place name field and Next above the keyboard`() {
    compose.mainClock.autoAdvance = false
    lateinit var hostView: View
    compose.setContent {
      hostView = LocalView.current
      AppTheme {
        OnboardingContent(
          state = placesState,
          onEvent = {},
          onCheckConnection = {},
          onFinish = {},
        )
      }
    }
    settleSheet()
    val screenBottom = compose.onRoot().getBoundsInRoot().bottom

    applyImeInsets(hostView)

    val name = compose.onNodeWithTag(PlaceEditorTags.NAME)
    name.performScrollTo().performClick()
    name.assertIsFocused()
    val keyboardTop = keyboardTop(screenBottom)
    val nameBounds = name.getBoundsInRoot()
    val nextBounds = compose.onNodeWithText(label(R.string.onboarding_next)).getBoundsInRoot()
    assertTrue(
      "place name field is covered by the keyboard: $nameBounds, top=$keyboardTop",
      nameBounds.bottom <= keyboardTop,
    )
    assertTrue(
      "Next is covered by the keyboard: $nextBounds, top=$keyboardTop",
      nextBounds.bottom <= keyboardTop,
    )
  }

  @Test
  fun `equipment picker keeps the search field and Done above the keyboard`() {
    lateinit var hostView: View
    compose.setContent {
      hostView = LocalView.current
      AppTheme {
        OnboardingContent(
          state = placesState,
          onEvent = {},
          onCheckConnection = {},
          onFinish = {},
        )
      }
    }
    compose.waitForIdle()
    val screenBottom = compose.onRoot().getBoundsInRoot().bottom

    compose.onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT).performScrollTo().performClick()
    compose.waitForIdle()
    applyImeInsets(hostView)

    val search = compose.onNodeWithTag(PlaceEditorTags.SEARCH)
    search.performScrollTo().performClick()
    search.assertIsFocused()
    val keyboardTop = keyboardTop(screenBottom)
    val searchBounds = search.getBoundsInRoot()
    val doneBounds =
      compose
        .onNodeWithText(label(com.nullnumber1.aifit.core.ui.R.string.place_editor_done))
        .getBoundsInRoot()
    assertTrue(
      "picker search field is covered by the keyboard: $searchBounds, top=$keyboardTop",
      searchBounds.bottom <= keyboardTop,
    )
    assertTrue(
      "Done is covered by the keyboard: $doneBounds, top=$keyboardTop",
      doneBounds.bottom <= keyboardTop,
    )
  }

  @Test
  fun `picker keeps the search field and the add custom row above the keyboard`() {
    lateinit var hostView: View
    compose.setContent {
      hostView = LocalView.current
      AppTheme {
        OnboardingContent(
          state = placesState,
          onEvent = {},
          onCheckConnection = {},
          onFinish = {},
          pool = listOf(EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Kettlebell))),
        )
      }
    }
    compose.waitForIdle()
    val screenBottom = compose.onRoot().getBoundsInRoot().bottom

    compose.onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT).performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).performTextInput("zebra")
    applyImeInsets(hostView)

    val keyboardTop = keyboardTop(screenBottom)
    val searchBounds = compose.onNodeWithTag(PlaceEditorTags.SEARCH).getBoundsInRoot()
    val addBounds = compose.onNodeWithText("Add zebra as custom item").getBoundsInRoot()
    assertTrue(
      "picker search field is covered by the keyboard: $searchBounds, top=$keyboardTop",
      searchBounds.bottom <= keyboardTop,
    )
    assertTrue(
      "add custom row is covered by the keyboard: $addBounds, top=$keyboardTop",
      addBounds.bottom <= keyboardTop,
    )
  }

  private fun settleSheet() {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(OPEN_ANIMATION_MS)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
  }

  private fun applyImeInsets(hostView: View) {
    compose.runOnIdle {
      WindowCompat.setDecorFitsSystemWindows((hostView.context as Activity).window, false)
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, IME_INSET_PX))
          .setVisible(WindowInsetsCompat.Type.ime(), true)
          .build()
      // The picker is a modal dialog: its decor view is a second window root, so the keyboard
      // insets must be delivered there as well as to the content host.
      WindowInspector.getGlobalWindowViews()
        .map { it.rootView }
        .forEach { ViewCompat.dispatchApplyWindowInsets(it, insets) }
    }
    compose.waitForIdle()
  }

  private fun keyboardTop(screenBottom: Dp): Dp =
    screenBottom - with(compose.density) { IME_INSET_PX.toDp() }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private companion object {
    const val OPEN_ANIMATION_MS = 2_000L
    const val IME_INSET_PX = 600

    val placesState =
      OnboardingUiState(
        step = OnboardingStep.Places,
        places =
          listOf(
            PlaceDraft(
              id = "home",
              name = "Home",
              type = PlaceType.Home,
              weatherMatters = false,
              inventory =
                mapOf(EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified),
            ),
          ),
      )
  }
}
