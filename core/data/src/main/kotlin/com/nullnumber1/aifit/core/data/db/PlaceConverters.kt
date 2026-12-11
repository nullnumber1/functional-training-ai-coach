package com.nullnumber1.aifit.core.data.db

import androidx.room.TypeConverter
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.PlaceType

/** Room column adapters for the place tables (F2, F17). */
internal class PlaceTypeConverters {
  @TypeConverter fun placeTypeToText(value: PlaceType): String = enumText(value)

  @TypeConverter fun textToPlaceType(value: String): PlaceType = textEnum(value)
}

internal class EquipmentRefConverters {
  @TypeConverter fun refToText(value: EquipmentRef): String = value.asText()

  @TypeConverter fun textToRef(value: String): EquipmentRef = EquipmentRef.fromText(value)
}
