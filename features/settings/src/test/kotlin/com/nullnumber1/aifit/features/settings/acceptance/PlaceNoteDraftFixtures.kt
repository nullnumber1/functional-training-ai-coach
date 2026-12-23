package com.nullnumber1.aifit.features.settings.acceptance

import android.os.Looper
import android.os.Parcel
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ActivityScenario
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.SettingsTags
import com.nullnumber1.aifit.features.settings.vm.FakeCarried
import com.nullnumber1.aifit.features.settings.vm.FakePlaces
import com.nullnumber1.aifit.features.settings.vm.FakePool
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewAi
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDeps
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDocumentIo
import com.nullnumber1.aifit.features.settings.vm.SettingsRoute
import com.nullnumber1.aifit.features.settings.vm.SettingsSheet
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState
import java.time.ZoneId
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/** Stored places; a write can be held to see what happens before it reaches the storage. */
internal class PlaceNoteStore(
  places: List<Place>,
  private val base: FakePlaces = FakePlaces(places),
) : PlaceRepository by base {
  var held: CompletableDeferred<Unit>? = null

  val rows: List<Place>
    get() = base.snapshot

  /** Whole places written so far. */
  val writes: Int
    get() = base.upsertedNames.size

  fun place(id: String): Place = rows.single { it.id == id }

  override suspend fun upsert(place: Place) {
    held?.await()
    base.upsert(place)
  }
}

/**
 * Settings in a real activity, because the sheet is a window of its own: Home, a rotation and a
 * killed process are the steps of this activity.
 */
internal class PlaceNoteDraftStage(private val compose: ComposeTestRule, places: List<Place>) {
  var store = PlaceNoteStore(places)
    private set

  private var savedState = SavedStateHandle()
  private var viewModel = settingsViewModel(store, savedState)
  private var scenario = launch()

  val sheet: SettingsSheet?
    get() = ready().sheet

  val draft: PlaceDraft
    get() = assertNotNull(ready().placeDraft, "the draft of the open place")

  val note: SemanticsNodeInteraction
    get() = compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE)

  val name: SemanticsNodeInteraction
    get() = compose.onNodeWithTag(PlaceEditorTags.NAME)

  init {
    show()
  }

  fun openPlace(id: String) = tap(SettingsTags.placeRow(id))

  fun addPlace() = tap(SettingsTags.ADD_PLACE)

  fun tap(tag: String) {
    compose.onNodeWithTag(tag).performScrollTo().performClick()
    compose.waitForIdle()
  }

  /** Both taps land before the screen can react to the first one. */
  fun tapTwice(tag: String) {
    val node = compose.onNodeWithTag(tag).performScrollTo().fetchSemanticsNode()
    val tap = checkNotNull(node.config[SemanticsActions.OnClick].action) { "setup: no action" }
    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()
  }

  fun typeNote(text: String) = type(note, text)

  fun typeName(text: String) = type(name, text)

  fun send(event: SettingsEvent) {
    compose.runOnIdle { viewModel.onEvent(event) }
    compose.waitForIdle()
  }

  fun pressBack() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "setup: no sheet is shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "setup: the sheet has no back dispatcher"
      }
    compose.runOnUiThread { owner.onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()
  }

  /** Home: the activity stops. No node can be looked up until [returnToApp]. */
  fun goHome() {
    scenario.moveToState(Lifecycle.State.CREATED)
    shadowOf(Looper.getMainLooper()).idle()
  }

  fun returnToApp() {
    scenario.moveToState(Lifecycle.State.RESUMED)
    compose.waitForIdle()
  }

  fun rotate() {
    scenario.recreate()
    show()
  }

  /**
   * The process is killed in the background and the app is opened again. Only the stored places and
   * the bytes of the saved state are left. Closing the old activity can still write to the old
   * store, so the new one is copied before that.
   */
  fun killAndReopen() {
    goHome()
    val disk = PlaceNoteStore(store.rows)
    val saved = savedState.afterProcessDeath()
    scenario.close()
    store = disk
    savedState = saved
    viewModel = settingsViewModel(disk, saved)
    scenario = launch()
    show()
  }

  fun close() = scenario.close()

  private fun type(field: SemanticsNodeInteraction, text: String) {
    field.performScrollTo().performTextReplacement(text)
    compose.waitForIdle()
  }

  private fun ready(): SettingsVmUiState.Ready =
    assertIs<SettingsVmUiState.Ready>(viewModel.state.value)

  private fun launch(): ActivityScenario<ComponentActivity> =
    ActivityScenario.launch(ComponentActivity::class.java)

  private fun show() {
    val shown = viewModel
    scenario.onActivity { activity ->
      activity.setContent { AppTheme { Surface { SettingsRoute(shown) } } }
    }
    compose.waitForIdle()
  }
}

/**
 * The ViewModel gets its saved state through a constructor parameter that only the fix adds, so the
 * arguments are matched by their types. Without the parameter the saved state stays empty.
 */
private fun settingsViewModel(
  places: PlaceRepository,
  savedState: SavedStateHandle,
): SettingsViewModel {
  val deps = SettingsPreviewDeps()
  val known =
    listOf(
      deps,
      deps.profile,
      deps.backup,
      SettingsPreviewAi(),
      SettingsPreviewDocumentIo(),
      Clock.System,
      ZoneId.of("UTC"),
      CoroutineScope(Dispatchers.Unconfined),
      places,
      FakePool(),
      FakeCarried(),
      savedState,
    )
  val constructor =
    SettingsViewModel::class
      .java
      .constructors
      .filterNot { it.isSynthetic }
      .maxBy { it.parameterCount }
  // The rest is optional: dictation, speech models and the geocoder.
  val arguments = constructor.parameterTypes.map { type -> known.firstOrNull(type::isInstance) }
  return constructor.newInstance(*arguments.toTypedArray()) as SettingsViewModel
}

/** Only bytes survive the process, so every saved value goes through a parcel. */
private fun SavedStateHandle.afterProcessDeath(): SavedStateHandle {
  val values = keys().associateWith { get<Any>(it) }
  val written = Parcel.obtain()
  val read = Parcel.obtain()
  try {
    written.writeValue(values)
    val bytes = written.marshall()
    read.unmarshall(bytes, 0, bytes.size)
    read.setDataPosition(0)
    val restored = read.readValue(PlaceNoteStore::class.java.classLoader) as Map<*, *>
    return SavedStateHandle(restored.entries.associate { it.key as String to it.value })
  } finally {
    written.recycle()
    read.recycle()
  }
}
