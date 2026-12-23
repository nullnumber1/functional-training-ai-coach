package com.nullnumber1.aifit.features.catalog.acceptance

import android.content.Context
import android.os.Parcel
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.R
import com.nullnumber1.aifit.features.catalog.list.FILTERS_BUTTON_TAG
import com.nullnumber1.aifit.features.catalog.vm.CatalogRoute
import com.nullnumber1.aifit.features.catalog.vm.CatalogViewModel
import com.nullnumber1.aifit.features.catalog.vm.FakeCatalog
import com.nullnumber1.aifit.features.catalog.vm.FakeConfirmer
import com.nullnumber1.aifit.features.catalog.vm.FakeEquipment
import com.nullnumber1.aifit.features.catalog.vm.FakeWorkouts
import java.io.IOException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

internal const val BACK_SQUAT = "Back squat"
internal const val GOBLET_SQUAT = "Goblet squat"
internal const val RING_DIP = "Ring dip"
internal const val BEAR_CRAWL = "Bear crawl"
internal val EVERY_EXERCISE = listOf(BACK_SQUAT, GOBLET_SQUAT, RING_DIP, BEAR_CRAWL)

/**
 * The exercise list in an app whose process can be killed. Like the navigation of the app, it keeps
 * the saved state of the list while an exercise card is open above it.
 */
internal class CatalogProcess(private val compose: ComposeContentTestRule) {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val catalog = SometimesUnreadableCatalog()
  private var viewModel = newViewModel()
  private var restored: Map<String, List<Any?>> = emptyMap()
  private lateinit var registry: SaveableStateRegistry
  private var shown by mutableStateOf(true)
  private var cardOpen by mutableStateOf(false)

  fun open() {
    compose.setContent { AppTheme { Surface { if (shown) Host() } } }
    compose.waitForIdle()
  }

  fun failToRead(fails: Boolean) {
    catalog.fails = fails
  }

  fun openCard() {
    compose.runOnIdle { cardOpen = true }
    compose.waitForIdle()
    compose.onNodeWithText(CARD).assertExists()
  }

  fun closeCard() {
    compose.runOnIdle { cardOpen = false }
    compose.waitForIdle()
  }

  /** The activity is recreated; the ViewModel stays. */
  fun rotate() {
    val saved = leave()
    enter(saved)
    compose.waitForIdle()
  }

  /** Only the bytes of the saved state are left; [change] may alter them. */
  fun kill(change: (ByteArray) -> ByteArray = { it }) {
    prepareRestart(change)
    show()
    compose.waitForIdle()
  }

  /** Everything of [kill] up to the first frame of the new process. */
  fun prepareRestart(change: (ByteArray) -> ByteArray = { it }) {
    val saved = change(leave())
    viewModel.viewModelScope.cancel()
    viewModel = newViewModel()
    restored = saved.toState()
  }

  fun show() {
    compose.runOnUiThread { shown = true }
  }

  fun field(): SemanticsNodeInteraction =
    compose.onNode(
      hasSetTextAction() and
        hasContentDescription(context.getString(R.string.catalog_search_label)),
    )

  fun fieldText(): String? =
    field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

  /** Names of the exercises that are now in the list. */
  fun names(): List<String> = EVERY_EXERCISE.filter { name ->
    compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
  }

  /** What the Filters button says, for example "Filters, 3 selected". */
  fun filtersDescription(): String? =
    compose
      .onNodeWithTag(FILTERS_BUTTON_TAG)
      .fetchSemanticsNode()
      .config
      .getOrNull(SemanticsProperties.ContentDescription)
      ?.first()

  fun filtersDescription(count: Int): String =
    context.resources.getQuantityString(R.plurals.catalog_filters_count, count, count)

  fun chip(pattern: MovementPattern, exercises: Int): SemanticsNodeInteraction =
    chip(pattern.labelRes(), exercises)

  fun chip(equipment: Equipment, exercises: Int): SemanticsNodeInteraction =
    chip(equipment.labelRes(), exercises)

  fun clearFilters() {
    openFilters()
    tap(compose.onNodeWithText(context.getString(R.string.catalog_clear_filters)))
  }

  fun retry() {
    compose.onNodeWithText(context.getString(R.string.catalog_error_title)).assertExists()
    tap(compose.onNodeWithText(context.getString(R.string.catalog_retry)))
  }

  /** Taps without scrolling: the sheet is higher than a small window. */
  fun tap(node: SemanticsNodeInteraction) {
    node.performSemanticsAction(SemanticsActions.OnClick)
    compose.waitForIdle()
  }

  /** Two taps before the screen can redraw. */
  fun tapTwice(node: SemanticsNodeInteraction) {
    node.performSemanticsAction(SemanticsActions.OnClick) { click ->
      check(click())
      check(click())
    }
    compose.waitForIdle()
  }

  private fun chip(label: Int, exercises: Int): SemanticsNodeInteraction {
    openFilters()
    val description =
      context.resources.getQuantityString(
        R.plurals.catalog_filter_option_description,
        exercises,
        context.getString(label),
        exercises,
      )
    return compose.onNodeWithContentDescription(description)
  }

  /** The sheet may still be open from the previous step. */
  private fun openFilters() {
    val sheetTitle = context.getString(R.string.catalog_filter_patterns)
    if (compose.onAllNodesWithText(sheetTitle).fetchSemanticsNodes().isEmpty()) {
      tap(compose.onNodeWithTag(FILTERS_BUTTON_TAG))
    }
  }

  private fun leave(): ByteArray {
    val saved = compose.runOnIdle { registry.performSave().toBytes() }
    compose.runOnIdle { shown = false }
    compose.waitForIdle()
    return saved
  }

  private fun enter(saved: ByteArray) {
    restored = saved.toState()
    show()
  }

  private fun newViewModel() =
    CatalogViewModel(catalog, FakeEquipment(), FakeWorkouts(), FakeConfirmer())

  @Composable
  private fun Host() {
    val platform = checkNotNull(LocalSaveableStateRegistry.current) { "setup: no saved state" }
    val current = remember { SaveableStateRegistry(restored, platform::canBeSaved) }
    registry = current
    CompositionLocalProvider(LocalSaveableStateRegistry provides current) {
      val screens = rememberSaveableStateHolder()
      val card = cardOpen
      screens.SaveableStateProvider(if (card) CARD else "list") {
        if (card) Text(CARD) else CatalogRoute(viewModel, onOpen = {})
      }
    }
  }

  private companion object {
    const val CARD = "Synthetic exercise card"
  }
}

/** The library of [FakeCatalog] that cannot be read while [fails] is set. */
private class SometimesUnreadableCatalog(private val readable: CatalogRepository = FakeCatalog()) :
  CatalogRepository by readable {
  var fails = false

  override fun observeAll(): Flow<List<Exercise>> =
    if (fails) flow { throw IOException("synthetic") } else readable.observeAll()
}

private fun Map<String, List<Any?>>.toBytes(): ByteArray {
  val parcel = Parcel.obtain()
  try {
    parcel.writeValue(this)
    return parcel.marshall()
  } finally {
    parcel.recycle()
  }
}

private fun ByteArray.toState(): Map<String, List<Any?>> {
  val parcel = Parcel.obtain()
  try {
    parcel.unmarshall(this, 0, size)
    parcel.setDataPosition(0)
    val state = parcel.readValue(CatalogProcess::class.java.classLoader) as Map<*, *>
    return state.entries.associate { it.key as String to it.value as List<*> }
  } finally {
    parcel.recycle()
  }
}
