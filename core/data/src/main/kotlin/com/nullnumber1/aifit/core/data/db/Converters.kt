package com.nullnumber1.aifit.core.data.db

import androidx.room.TypeConverter
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BlockRatingsSerializer
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.time.Instant
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer

/**
 * The one [Json] for everything stored in the database. Repositories and backup use the same
 * instance, so a value written by one path is read back by any other.
 *
 * `encodeDefaults = true` (D17): a stored row is an immutable snapshot. If a model later acquires a
 * default value, writing it explicitly keeps old rows from silently changing meaning on read.
 */
internal val DbJson: Json = Json {
  ignoreUnknownKeys = false
  encodeDefaults = true
}

/** Room column adapters for time: epoch milliseconds. */
internal class TimeConverters {
  @TypeConverter fun instantToMillis(value: Instant): Long = value.toEpochMilliseconds()

  @TypeConverter fun millisToInstant(value: Long): Instant = Instant.fromEpochMilliseconds(value)
}

/**
 * Room column adapters for enums: their `@SerialName` values, the same strings as in JSON files.
 */
internal class EnumConverters {
  @TypeConverter fun statusToText(value: WorkoutStatus): String = enumText(value)

  @TypeConverter fun textToStatus(value: String): WorkoutStatus = textEnum(value)

  @TypeConverter fun sourceToText(value: EditSource): String = enumText(value)

  @TypeConverter fun textToSource(value: String): EditSource = textEnum(value)

  @TypeConverter fun patternToText(value: MovementPattern): String = enumText(value)

  @TypeConverter fun textToPattern(value: String): MovementPattern = textEnum(value)

  @TypeConverter fun equipmentToText(value: Equipment): String = enumText(value)

  @TypeConverter fun textToEquipment(value: String): Equipment = textEnum(value)

  @TypeConverter fun availabilityToText(value: EquipmentStatus): String = enumText(value)

  @TypeConverter fun textToAvailability(value: String): EquipmentStatus = textEnum(value)
}

internal inline fun <reified T : Enum<T>> enumText(value: T): String =
  DbJson.encodeToJsonElement(serializer<T>(), value).jsonPrimitive.content

internal inline fun <reified T : Enum<T>> textEnum(value: String): T =
  DbJson.decodeFromJsonElement(serializer<T>(), JsonPrimitive(value))

/** Room column adapters for structured values: JSON text written with [DbJson]. */
internal class JsonConverters {
  @TypeConverter
  fun planToJson(value: WorkoutPlan): String =
    DbJson.encodeToString(WorkoutPlan.serializer(), value)

  @TypeConverter
  fun jsonToPlan(value: String): WorkoutPlan =
    DbJson.decodeFromString(WorkoutPlan.serializer(), value)

  @TypeConverter
  fun checkinToJson(value: Checkin): String = DbJson.encodeToString(Checkin.serializer(), value)

  @TypeConverter
  fun jsonToCheckin(value: String): Checkin = DbJson.decodeFromString(Checkin.serializer(), value)

  @TypeConverter
  fun equipmentListToJson(value: List<Equipment>): String =
    DbJson.encodeToString(equipmentList, value)

  @TypeConverter
  fun jsonToEquipmentList(value: String): List<Equipment> =
    DbJson.decodeFromString(equipmentList, value)

  @TypeConverter fun indicesToJson(value: Set<Int>): String = DbJson.encodeToString(indices, value)

  @TypeConverter
  fun jsonToIndices(value: String): Set<Int> = DbJson.decodeFromString(indices, value)

  @TypeConverter
  fun ratingsToJson(value: Map<Int, BlockRating>): String =
    DbJson.encodeToString(BlockRatingsSerializer, value)

  @TypeConverter
  fun jsonToRatings(value: String): Map<Int, BlockRating> =
    DbJson.decodeFromString(BlockRatingsSerializer, value)

  private companion object {
    val equipmentList = ListSerializer(Equipment.serializer())
    val indices = SetSerializer(Int.serializer())
  }
}

/**
 * Follow-up turns of the debrief as JSON (v6). A separate converter keeps [JsonConverters] within
 * the detekt function-count limit.
 */
internal class FollowUpConverters {
  @TypeConverter
  fun followUpToJson(value: List<FollowUpTurn>): String = DbJson.encodeToString(followUp, value)

  @TypeConverter
  fun jsonToFollowUp(value: String): List<FollowUpTurn> = DbJson.decodeFromString(followUp, value)

  private companion object {
    val followUp = ListSerializer(FollowUpTurn.serializer())
  }
}
