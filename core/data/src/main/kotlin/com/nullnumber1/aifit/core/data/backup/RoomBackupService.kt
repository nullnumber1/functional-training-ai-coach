package com.nullnumber1.aifit.core.data.backup

import androidx.room.withTransaction
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.CustomExerciseIds
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.CustomEquipmentEntity
import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.inventory.RoomCarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.RoomEquipmentPoolRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.place.RoomPlaceRepository
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.data.workout.decodeImportedRecords
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * F15 backup of everything the owner can change: history, custom movements, places, the equipment
 * pool, seed and coach journal. Settings and the AI key have no column here and never reach the
 * exported string.
 *
 * An import is decoded in full before any table is touched; the swap itself happens in one Room
 * transaction. A `null` profile in the file leaves the stored profile alone. Version 1 files are
 * upgraded with the gym place of the v3 Room migration.
 */
class RoomBackupService(
  private val db: AifitDatabase,
  private val workouts: WorkoutRepository,
  private val catalog: CatalogRepository,
  private val profile: ProfileRepository,
  private val journal: CoachJournalRepository,
  private val clock: Clock,
) : BackupService {
  private val places = RoomPlaceRepository(db.placeDao())
  private val pool = RoomEquipmentPoolRepository(db.customEquipmentDao())
  private val carried = RoomCarriedEquipmentRepository(db.carriedEquipmentDao())

  override suspend fun export(): String {
    val document =
      BackupDocument(
        schemaVersion = BackupDocument.CURRENT_VERSION,
        exportedAt = clock.now(),
        profile = profile.get(),
        places = exportPlaces(),
        customEquipment = pool.custom(),
        carriedEquipment = carried.current(),
        customExercises = catalog.custom(),
        workouts = workouts.all(),
        journal = journal.all(),
      )
    return DbJson.encodeToString(BackupDocument.serializer(), document)
  }

  override suspend fun import(text: String): ImportResult =
    try {
      val document = decodeBackup(text).document
      db.withTransaction {
        // Checked inside the transaction: replacing history would remove the running record and
        // silently stop set logging, so no gap may open between this read and the swap.
        if (workouts.observeNext().first()?.status == WorkoutStatus.InProgress) {
          throw RejectedImport(ImportResult.ActiveWorkout)
        }
        document.profile?.let { profile.save(it) }
        catalog.replaceCustom(document.customExercises)
        // Both versions replace every store: an import is a restore, not a merge with current data.
        replacePlaces(document.places)
        replacePool(document.customEquipment)
        carried.replaceAll(document.carriedEquipment)
        workouts.replaceAll(document.workouts)
        journal.replaceAll(document.journal)
      }
      ImportResult.Imported(
        workouts = document.workouts.size,
        customExercises = document.customExercises.size,
        journalEntries = document.journal.size,
      )
    } catch (e: RejectedImport) {
      e.outcome
    }

  /**
   * F1 needs at least one place in every file. An app that never wrote a place still has the gym of
   * the v3 migration, so an export of that state carries the same default place.
   */
  private suspend fun exportPlaces(): List<Place> =
    places.observeAll().first().ifEmpty {
      listOf(
        Place(
          id = DefaultInventory.GYM_ID,
          name = "Gym",
          type = PlaceType.Gym,
          inventory =
            DefaultInventory.statuses.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) },
        ),
      )
    }

  /** Deletes the places absent from the file together with their inventories. */
  private suspend fun replacePlaces(rows: List<Place>) {
    val dao = db.placeDao()
    dao.all().forEach { dao.delete(it.id) }
    rows.forEach { places.upsert(it) }
  }

  /** Custom pool ids are stable, so the stored rows keep the ids from the file. */
  private suspend fun replacePool(items: List<CustomEquipment>) {
    val dao = db.customEquipmentDao()
    dao.deleteAll()
    items.forEach { dao.upsert(CustomEquipmentEntity(it.id, it.name)) }
  }

  /** Carries the public outcome of a failed check out of the nested parsers. */
  private class RejectedImport(val outcome: ImportResult) : IllegalArgumentException()

  private fun invalid(message: String): Nothing =
    throw RejectedImport(ImportResult.Invalid(message))

  private fun unsupported(found: Int): Nothing =
    throw RejectedImport(ImportResult.UnsupportedVersion(found))

  /** The decoded file and, for version 1, the legacy inventory that becomes the gym place. */
  private data class DecodedBackup(
    val document: BackupDocument,
    val legacyEquipment: List<EquipmentEntry>?,
  )

  /** Strict decode and validation of the whole document; nothing is written until this returns. */
  private suspend fun decodeBackup(text: String): DecodedBackup {
    val root = parseRoot(text)
    val version = versionOf(root)
    val decoded =
      try {
        when (version) {
          BackupDocument.LEGACY_VERSION -> decodeLegacy(text, root)
          // A field added after version 2 has a default, so older current-format files still read.
          in (BackupDocument.LEGACY_VERSION + 1)..BackupDocument.CURRENT_VERSION ->
            decodeCurrent(text, root)
          else -> unsupported(version)
        }
      } catch (e: SerializationException) {
        invalid("Invalid backup: ${e.message.orEmpty()}")
      } catch (e: IllegalArgumentException) {
        invalid("Invalid backup: ${e.message.orEmpty()}")
      }
    checkInvariants(decoded.document, decoded.legacyEquipment)
    return withUsableCustomIds(decoded)
  }

  private fun parseRoot(text: String): JsonObject {
    val root =
      try {
        DbJson.parseToJsonElement(text)
      } catch (e: SerializationException) {
        invalid("Malformed backup JSON: ${e.message.orEmpty()}")
      }
    if (root !is JsonObject) invalid("Backup is not a JSON object")
    return root
  }

  /**
   * Normalizing at the boundary keeps the records handed to replaceAll identical to the ones the
   * service exports again. Old files have no place ids, so every workout belongs to the gym place.
   */
  private fun decodeRecords(root: JsonObject, legacy: Boolean): List<WorkoutRecord> =
    decodeImportedRecords(root.getValue("workouts").toString()).map(::normalizeWorkout).let { list
      ->
      if (legacy) list.map { it.copy(placeId = DefaultInventory.GYM_ID) } else list
    }

  private fun decodeJournal(root: JsonObject): List<CoachJournalEntry> =
    DbJson.decodeFromString<List<CoachJournalEntry>>(root.getValue("journal").toString())
      .map(::normalizeJournalEntry)

  private fun decodeCurrent(text: String, root: JsonObject): DecodedBackup =
    DecodedBackup(
      DbJson.decodeFromString(BackupDocument.serializer(), text)
        .copy(workouts = decodeRecords(root, legacy = false), journal = decodeJournal(root)),
      legacyEquipment = null,
    )

  /** Version 1 has one gym inventory and no place ids; both become the migrated gym place. */
  private fun decodeLegacy(text: String, root: JsonObject): DecodedBackup {
    val legacy = DbJson.decodeFromString(LegacyBackupDocument.serializer(), text)
    return DecodedBackup(
      BackupDocument(
        schemaVersion = BackupDocument.CURRENT_VERSION,
        exportedAt = legacy.exportedAt,
        profile = legacy.profile,
        places = listOf(legacy.gymPlace()),
        customEquipment = emptyList(),
        carriedEquipment = emptySet(),
        customExercises = legacy.customExercises,
        workouts = decodeRecords(root, legacy = true),
        journal = decodeJournal(root),
      ),
      legacyEquipment = legacy.equipment,
    )
  }

  /** The v3 migration starts from the default gym set and overlays the file's own overrides. */
  private fun LegacyBackupDocument.gymPlace() =
    Place(
      id = DefaultInventory.GYM_ID,
      name = "Gym",
      type = PlaceType.Gym,
      inventory =
        DefaultInventory.statuses
          .mapKeys { (item, _) -> EquipmentRef.BuiltIn(item) }
          .plus(equipment.associate { EquipmentRef.BuiltIn(it.equipment) to it.status }),
    )

  /** Repository invariants that JSON decoding alone cannot catch, checked before any write. */
  private fun checkInvariants(document: BackupDocument, legacyEquipment: List<EquipmentEntry>?) {
    legacyEquipment?.let(::checkLegacyInventory)
    val placeIds = checkPlaces(document)
    checkPoolItems(document)

    val exerciseIds = document.customExercises.map { it.id.value }
    if (exerciseIds.size != exerciseIds.toSet().size) invalid("Custom exercise ids must be unique")

    val workoutIds = document.workouts.map { it.id }
    if (workoutIds.size != workoutIds.toSet().size) invalid("Workout ids must be unique")

    document.journal.forEach(::checkJournalEntry)
    document.customExercises.forEach(::checkCustomExercise)
    document.workouts.forEach { checkWorkout(it, placeIds) }
    checkImportedPlans(document)
  }

  private fun checkLegacyInventory(entries: List<EquipmentEntry>) {
    val oldInventory = entries.map { it.equipment }
    if (Equipment.Bodyweight in oldInventory) invalid("Inventory must not contain bodyweight")
    if (oldInventory.size != oldInventory.toSet().size) invalid("Duplicate equipment entries")
  }

  private fun checkPlaces(document: BackupDocument): Set<String> {
    if (document.places.isEmpty()) invalid("Backup must contain at least one place")
    val placeIds = document.places.map(Place::id).toSet()
    if (placeIds.size != document.places.size) invalid("Duplicate place ids")
    document.places.forEach { place ->
      if (place.id.isBlank() || place.name.isBlank()) invalid("Place id and name must not be blank")
      if (EquipmentRef.BuiltIn(Equipment.Bodyweight) in place.inventory) {
        invalid("Inventory must not contain bodyweight")
      }
      checkPoolRefs(place.inventory.keys, document)
    }
    return placeIds
  }

  private fun checkPoolItems(document: BackupDocument) {
    val customIds = document.customEquipment.map(CustomEquipment::id)
    if (customIds.size != customIds.toSet().size) invalid("Custom equipment ids must be unique")
    document.customEquipment.forEach { item ->
      if (item.id.isBlank() || item.name.isBlank()) {
        invalid("Custom equipment must have an id and a name")
      }
    }
    checkPoolRefs(document.carriedEquipment, document)
  }

  /** Custom references must name a pool item that travels in the same file. */
  private fun checkPoolRefs(refs: Collection<EquipmentRef>, document: BackupDocument) {
    refs.forEach { ref ->
      if (ref == EquipmentRef.BuiltIn(Equipment.Bodyweight)) {
        invalid("Bodyweight is not a pool item")
      }
      if (
        ref is EquipmentRef.Custom && ref.id !in document.customEquipment.map(CustomEquipment::id)
      ) {
        invalid("Unknown custom equipment: ${ref.id}")
      }
    }
  }

  /**
   * A stored plan with an invalid timer breaks a run after import, so each plan goes through the
   * structure check shared with generation. History is an immutable snapshot: catalog, equipment
   * availability, doses, loads, texts and duration are generation rules and do not apply here — the
   * gym and the owner's data may have changed since the workout was performed.
   */
  private fun checkImportedPlans(document: BackupDocument) {
    val validator = WorkoutValidator(catalog = emptyMap(), availableEquipment = emptySet())
    document.workouts.forEach { record ->
      val problems = validator.validateStructure(record.plan)
      if (problems.isNotEmpty()) {
        invalid("Invalid workout plan ${record.id}: ${problems.joinToString("; ")}")
      }
    }
  }

  /** Drops the stale stamp written by exports made before restart cleared it (#496). */
  private fun normalizeWorkout(record: WorkoutRecord): WorkoutRecord =
    if (record.status == WorkoutStatus.Generated && record.startedAt != null) {
      record.copy(startedAt = null)
    } else {
      record
    }

  /** Room keeps journal times with millisecond precision, like workout times. */
  private fun normalizeJournalEntry(entry: CoachJournalEntry): CoachJournalEntry =
    entry.copy(createdAt = Instant.fromEpochMilliseconds(entry.createdAt.toEpochMilliseconds()))

  private fun checkJournalEntry(entry: CoachJournalEntry) {
    if (entry.text.isBlank()) invalid("Coach journal text must not be blank")
    if (entry.coveredCompletedCount < 0) {
      invalid("Coach journal covered completed count must be non-negative")
    }
  }

  private fun checkCustomExercise(exercise: Exercise) {
    if (exercise.id.value.isBlank()) invalid("Custom exercise id must not be blank")
    if (exercise.name.isBlank()) invalid("Custom exercise name must not be blank")
    if (exercise.equipment.isEmpty()) invalid("Custom exercise equipment must not be empty")
  }

  private fun checkWorkout(record: WorkoutRecord, placeIds: Set<String>) {
    if (record.id.isBlank()) invalid("Workout id must not be blank")
    if (record.placeId != null && record.placeId !in placeIds) {
      invalid("Workout ${record.id} refers to an unknown place: ${record.placeId}")
    }
    if (record.plan.blocks.isEmpty()) invalid("Workout plan must contain blocks")
    val blockIndices = record.plan.blocks.indices
    checkCompletedBlocks(record, blockIndices)
    checkSetLogs(record, blockIndices)
    checkMetconResults(record, blockIndices)
    checkBlockRatings(record, blockIndices)
    if (record.status == WorkoutStatus.Generated) checkGeneratedHasNoFacts(record)
  }

  private fun checkGeneratedHasNoFacts(record: WorkoutRecord) {
    if (record.completedBlocks.isNotEmpty()) {
      invalid("Generated workout must not have completed blocks: ${record.id}")
    }
    if (record.setLogs.isNotEmpty()) {
      invalid("Generated workout must not have set logs: ${record.id}")
    }
    if (record.metconResults.isNotEmpty()) {
      invalid("Generated workout must not have metcon results: ${record.id}")
    }
  }

  private fun checkCompletedBlocks(record: WorkoutRecord, blockIndices: IntRange) {
    record.completedBlocks.forEach { index ->
      if (index !in blockIndices) {
        invalid("Completed block $index is outside the plan of ${record.id}")
      }
    }
  }

  private fun checkSetLogs(record: WorkoutRecord, blockIndices: IntRange) {
    val keys = mutableSetOf<Triple<Int, Int, Int>>()
    record.setLogs.forEach { log ->
      if (log.blockIndex !in blockIndices) {
        invalid("Set log block ${log.blockIndex} is outside the plan of ${record.id}")
      }
      if (log.itemIndex !in record.plan.blocks[log.blockIndex].items.indices) {
        invalid("Set log item ${log.itemIndex} is outside block ${log.blockIndex} of ${record.id}")
      }
      if (!keys.add(Triple(log.blockIndex, log.itemIndex, log.setIndex))) {
        invalid(
          "Duplicate set log at block ${log.blockIndex}, item ${log.itemIndex}, " +
            "set ${log.setIndex} of ${record.id}",
        )
      }
    }
  }

  private fun checkMetconResults(record: WorkoutRecord, blockIndices: IntRange) {
    val blocks = mutableSetOf<Int>()
    record.metconResults.forEach { result ->
      if (result.blockIndex !in blockIndices) {
        invalid("Metcon result block ${result.blockIndex} is outside the plan of ${record.id}")
      }
      if (!blocks.add(result.blockIndex)) {
        invalid("Duplicate metcon result at block ${result.blockIndex} of ${record.id}")
      }
    }
  }

  private fun checkBlockRatings(record: WorkoutRecord, blockIndices: IntRange) {
    record.feedback?.blockRatings?.keys?.forEach { index ->
      if (index !in blockIndices) {
        invalid("Block rating $index is outside the plan of ${record.id}")
      }
    }
  }

  /**
   * Keeps an own export importable after a catalog update. A stored custom id may now be used by a
   * bundled asset, and older data may lack the reserved prefix: both are renamed to a fresh
   * `custom_` id, with every plan reference carried over. Nothing else in the document changes.
   */
  private suspend fun withUsableCustomIds(decoded: DecodedBackup): DecodedBackup {
    val document = decoded.document
    val assetIds = assetIds()
    val taken = assetIds.toMutableSet()
    document.customExercises.forEach { taken.add(it.id.value) }

    val renames = mutableMapOf<String, String>()
    document.customExercises.forEach { exercise ->
      val id = exercise.id.value
      if (!ExerciseId(id).isCustom() || id in assetIds) {
        val replacement = CustomExerciseIds.unique(exercise.name, taken)
        renames[id] = replacement
        taken.add(replacement)
      }
    }
    if (renames.isEmpty()) return decoded

    return decoded.copy(
      document =
        document.copy(
          customExercises =
            document.customExercises.map { exercise ->
              renames[exercise.id.value]?.let { exercise.copy(id = ExerciseId(it)) } ?: exercise
            },
          workouts =
            document.workouts.map { workout ->
              workout.copy(
                plan = workout.plan.remapExerciseIds(renames),
                edits =
                  workout.edits.map { edit ->
                    edit.copy(
                      before = edit.before.remapExerciseIds(renames),
                      after = edit.after.remapExerciseIds(renames),
                    )
                  },
              )
            },
        ),
    )
  }

  /**
   * The catalog merges bundled assets with stored custom rows without deduplication. An id is an
   * asset id when it occurs more often in [CatalogRepository.all] than in
   * [CatalogRepository.custom] — a stored custom row may carry an id that a newer catalog also uses
   * as an asset. Those ids need a fresh one on import.
   */
  private suspend fun assetIds(): Set<String> {
    val all = catalog.all().groupingBy { it.id.value }.eachCount()
    val custom = catalog.custom().groupingBy { it.id.value }.eachCount()
    return buildSet {
      all.forEach { (id, count) ->
        if (count > (custom[id] ?: 0)) add(id)
      }
    }
  }

  private fun versionOf(root: JsonObject): Int {
    val field = root["schema_version"] ?: invalid("Missing schema_version")
    if (field !is JsonPrimitive || field.isString || field is JsonNull) {
      invalid("schema_version must be a number")
    }
    val found =
      field.content.toIntOrNull() ?: invalid("schema_version is not an integer: ${field.content}")
    if (found !in BackupDocument.LEGACY_VERSION..BackupDocument.CURRENT_VERSION) unsupported(found)
    return found
  }
}

/** Applies custom id renames to every exercise reference in a plan. */
private fun WorkoutPlan.remapExerciseIds(renames: Map<String, String>): WorkoutPlan =
  copy(
    blocks =
      blocks.map { block ->
        block.copy(
          items =
            block.items.map { item ->
              val renamed = item.exerciseId?.let { renames[it] }
              if (renamed == null) item else item.copy(exerciseId = renamed)
            },
        )
      },
  )
