package com.nullnumber1.aifit.features.settings.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.model.limitInventoryNote
import kotlinx.serialization.json.Json

/**
 * The draft of a place that is not stored yet, kept across process death (#701). A stored place is
 * never kept here: its text goes to storage when the app stops.
 */
internal class NewPlaceDraft(private val savedState: SavedStateHandle) {
  /** The draft of the sheet that was open when the process died. */
  val restored: PlaceDraft? = savedState.get<String>(KEY_NEW_PLACE)?.let(::decode)

  fun save(draft: PlaceDraft?) {
    if (draft == null) savedState.remove<String>(KEY_NEW_PLACE)
    else savedState[KEY_NEW_PLACE] = Json.encodeToString(PlaceDraft.serializer(), draft)
  }

  /** A value of another app version that cannot be read opens no sheet. */
  private fun decode(encoded: String): PlaceDraft? =
    try {
      val draft = Json.decodeFromString(PlaceDraft.serializer(), encoded)
      draft.copy(
        name = draft.name.limitFreeText(),
        inventoryNote = draft.inventoryNote.limitInventoryNote(),
      )
    } catch (_: IllegalArgumentException) {
      null
    }
}

internal const val KEY_NEW_PLACE = "settings_new_place"
