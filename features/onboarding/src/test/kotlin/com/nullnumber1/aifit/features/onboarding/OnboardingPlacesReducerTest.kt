package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.onboarding.OnboardingReducer.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** F1/F17: the Places step requires at least one named place and edits it immutably. */
class OnboardingPlacesReducerTest {

  @Test
  fun `Places step starts empty and cannot continue`() {
    val state = OnboardingUiState(step = OnboardingStep.Places)
    assertFalse(state.canContinue)

    val added = reduce(state, OnboardingEvent.AddPlace)
    assertFalse(added.canContinue)
    assertEquals(1, added.places.size)
    assertEquals("", added.places.single().name)
    assertEquals(PlaceType.Gym, added.places.single().type)
    // F2: pinned items from the documented starting gym set.
    assertEquals(
      EquipmentStatus.Available,
      added.places.single().inventory[EquipmentRef.BuiltIn(Equipment.Barbell)],
    )
    assertEquals(
      EquipmentStatus.Unverified,
      added.places.single().inventory[EquipmentRef.BuiltIn(Equipment.Rings)],
    )
    assertNull(added.places.single().inventory[EquipmentRef.BuiltIn(Equipment.RunningRoute)])
  }

  @Test
  fun `a named place can continue and inventory edits are per place`() {
    val added = reduce(OnboardingUiState(step = OnboardingStep.Places), OnboardingEvent.AddPlace)
    val id = added.places.single().id
    val named = reduce(added, OnboardingEvent.PlaceName(id, "Apartment"))
    val home = reduce(named, OnboardingEvent.PlaceTypeChanged(id, PlaceType.Home))
    val withItem =
      reduce(
        home,
        OnboardingEvent.PlaceEquipmentAdded(id, EquipmentRef.BuiltIn(Equipment.Kettlebell)),
      )
    val checked =
      reduce(
        withItem,
        OnboardingEvent.PlaceEquipmentStatus(
          id,
          EquipmentRef.BuiltIn(Equipment.Kettlebell),
          EquipmentStatus.Available,
        ),
      )

    assertTrue(named.canContinue)
    assertEquals(PlaceType.Home, withItem.places.single().type)
    assertEquals(
      EquipmentStatus.Unverified,
      withItem.places.single().inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
    )
    assertEquals(
      EquipmentStatus.Available,
      checked.places.single().inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
    )
    // The original state is untouched: the reducer never mutates its input.
    assertEquals("", added.places.single().name)
    assertEquals("Apartment", named.places.single().name)

    val noted = reduce(checked, OnboardingEvent.PlaceInventoryNote(id, "One 28 kg kettlebell"))
    assertEquals("One 28 kg kettlebell", noted.places.single().inventoryNote)
  }

  @Test
  fun `re-adding an item already in the inventory does not change its status`() {
    val added = reduce(OnboardingUiState(step = OnboardingStep.Places), OnboardingEvent.AddPlace)
    val id = added.places.single().id
    val home = reduce(added, OnboardingEvent.PlaceTypeChanged(id, PlaceType.Home))
    val ref = EquipmentRef.Custom("outdoor_leg_press")
    val first = reduce(home, OnboardingEvent.PlaceEquipmentAdded(id, ref))
    val checked =
      reduce(
        first,
        OnboardingEvent.PlaceEquipmentStatus(id, ref, EquipmentStatus.Available),
      )

    val again = reduce(checked, OnboardingEvent.PlaceEquipmentAdded(id, ref))

    assertEquals(1, again.places.single().inventory.size)
    assertEquals(EquipmentStatus.Available, again.places.single().inventory[ref])
  }

  @Test
  fun `removing the last place blocks Continue again`() {
    val added = reduce(OnboardingUiState(step = OnboardingStep.Places), OnboardingEvent.AddPlace)
    val id = added.places.single().id
    val named = reduce(added, OnboardingEvent.PlaceName(id, "Apartment"))
    assertTrue(named.canContinue)

    val removed = reduce(named, OnboardingEvent.RemovePlace(id))
    assertFalse(removed.canContinue)
    assertTrue(removed.places.isEmpty())
  }
}
