package com.nullnumber1.aifit.core.data.db

import androidx.room.TypeConverter
import com.nullnumber1.aifit.core.model.history.FactSource

/**
 * Origin of a saved fact, stored as its `@SerialName` (v4). A separate converter keeps
 * [EnumConverters] within the detekt function-count limit.
 */
internal class FactConverters {
  @TypeConverter fun factSourceToText(value: FactSource): String = enumText(value)

  @TypeConverter fun textToFactSource(value: String): FactSource = textEnum(value)
}
