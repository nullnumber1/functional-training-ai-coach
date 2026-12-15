package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.vm.PlaceDraft
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The place form's Save control must end above the navigation bar after scrolling to the bottom.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h480dp-xxhdpi")
class PlaceSheetBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `save clears the gesture navigation bar`() = checkSaveClearsNavigationBar(24)

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `save clears the button navigation bar at double font size`() =
    checkSaveClearsNavigationBar(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi")
  fun `Russian save clears the button navigation bar`() = checkSaveClearsNavigationBar(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `Russian save clears the gesture navigation bar at double font size`() =
    checkSaveClearsNavigationBar(24)

  private fun checkSaveClearsNavigationBar(navBarDp: Int) {
    render(navBarDp) {
      PlaceSheet(
        draft = draft(),
        canDelete = true,
        showDelete = true,
        pool = emptyList(),
        onEvent = {},
        onDismiss = {},
      )
    }
    val saveLabel =
      ApplicationProvider.getApplicationContext<Context>()
        .getString(com.nullnumber1.aifit.core.ui.R.string.place_editor_save)
    val save = compose.onNodeWithText(saveLabel)
    save.performScrollTo()
    compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
    compose.waitForIdle()
    save.assertIsDisplayed()
    val bottomPx = save.fetchSemanticsNode().boundsInRoot.bottom
    val rootBottomPx =
      compose.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
    val limitPx = rootBottomPx - with(compose.density) { navBarDp.dp.toPx() }
    val tolerancePx = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      bottomPx <= limitPx + tolerancePx,
      "the save control ends under the navigation bar: bottom $bottomPx, limit $limitPx",
    )
  }

  private fun render(navBarDp: Int, content: @Composable () -> Unit) {
    val bottomPx = with(compose.density) { navBarDp.dp.toPx().roundToInt() }
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottomPx))
        .build()
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme { Surface { content() } }
      }
    }
    compose.waitForIdle()
  }

  private fun draft() =
    PlaceDraft(
      id = "gym",
      name = "Gym",
      type = PlaceType.Gym,
      weatherMatters = false,
      inventory =
        mapOf(
          EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
          EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified,
          EquipmentRef.BuiltIn(Equipment.Dumbbell) to EquipmentStatus.Missing,
          EquipmentRef.BuiltIn(Equipment.PullUpBar) to EquipmentStatus.Available,
        ),
    )
}
