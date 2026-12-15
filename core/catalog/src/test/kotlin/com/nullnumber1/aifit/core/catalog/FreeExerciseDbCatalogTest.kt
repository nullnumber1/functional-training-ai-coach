package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseLevel
import com.nullnumber1.aifit.core.model.MovementPattern
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Integrity of the generated free-exercise-db asset (#17). Decoding already rejects patterns and
 * equipment outside `MovementPattern` and `Equipment`, so every exercise has both.
 */
class FreeExerciseDbCatalogTest {

  private val assets = File("src/main/assets")
  private val opener = AssetOpener { path -> File(assets, path).inputStream() }
  private val exercises: List<Exercise> by lazy {
    CatalogSource(opener, CatalogSource.FREE_EXERCISE_DB_PATH).load()
  }
  private val byId by lazy { exercises.associateBy { it.id.value } }

  @Test
  fun `asset keeps the generated selection with unique ids`() {
    assertTrue(exercises.size >= MIN_EXERCISES, "Only ${exercises.size} exercises")
    assertEquals(exercises.size, byId.size)
  }

  @Test
  fun `every exercise has the fields the catalog screen and the AI need`() {
    exercises.forEach { exercise ->
      val id = exercise.id.value
      assertTrue(exercise.name.isNotBlank(), "Blank name for $id")
      assertTrue(exercise.equipment.isNotEmpty(), "No equipment for $id")
      assertEquals(exercise.equipment.distinct(), exercise.equipment, "Repeated equipment: $id")
      assertTrue(exercise.primaryMuscles.isNotEmpty(), "No primary muscles for $id")
      assertTrue(exercise.instructions.isNotEmpty(), "No instructions for $id")
      assertTrue(exercise.instructions.none { it.isBlank() }, "Blank instruction for $id")
    }
  }

  @Test
  fun `shown English names never capitalise a minor word after the first`() {
    exercises.forEach { exercise ->
      exercise.name.split(' ').drop(1).forEach { word ->
        val lowercase = word.lowercase(Locale.ROOT)
        assertFalse(
          lowercase in MINOR_WORDS && word != lowercase,
          "${exercise.id.value}: ${exercise.name}",
        )
      }
    }
  }

  @Test
  fun `the reported names are shown in title case`() {
    assertEquals(
      "Chest and Front of Shoulder Stretch",
      byId.getValue("Chest_And_Front_Of_Shoulder_Stretch").name,
    )
    assertEquals("Ankle on the Knee", byId.getValue("Ankle_On_The_Knee").name)
    assertEquals("Back Flyes - with Bands", byId.getValue("Back_Flyes_-_With_Bands").name)
    assertEquals("IT Band and Glute Stretch", byId.getValue("IT_Band_and_Glute_Stretch").name)
  }

  @Test
  fun `every exercise carries the level from the source`() {
    exercises.forEach { exercise ->
      assertNotNull(exercise.level, "No level for ${exercise.id.value}")
    }
    assertEquals(ExerciseLevel.Beginner, byId.getValue("3_4_Sit-Up").level)
  }

  @Test
  fun `partner exercises decode the field and optional partner exercises stay solo`() {
    val expected =
      setOf(
        "Adductor_Groin",
        "Behind_Head_Chest_Stretch",
        "Lying_Bent_Leg_Groin",
        "Lying_Crossover",
        "Lying_Glute",
        "Lying_Hamstring",
        "Lying_Prone_Quadriceps",
        "Medicine_Ball_Full_Twist",
        "One_Arm_Floor_Press",
        "Overhead_Lat",
        "Overhead_Triceps",
        "Prone_Manual_Hamstring",
        "Return_Push_from_Stance",
        "Seated_Biceps",
        "Seated_Front_Deltoid",
        "Seated_Glute",
        "Seated_Hamstring",
        "Standing_Towel_Triceps_Extension",
      )
    assertEquals(expected, exercises.filter { it.requiresPartner }.map { it.id.value }.toSet())
    // A wall is an alternative here, so the movement can still be done alone.
    assertFalse(byId.getValue("Backward_Medicine_Ball_Throw").requiresPartner)
    assertFalse(byId.getValue("Barbell_Squat").requiresPartner)
  }

  @Test
  fun `ids are disjoint from the other bundled assets and from custom movements`() {
    val others =
      CatalogSource.BUNDLED_PATHS.filter { it != CatalogSource.FREE_EXERCISE_DB_PATH }
        .flatMap { CatalogSource(opener, it).load() }
        .map { it.id.value }
        .toSet()
    val colliding = byId.keys.intersect(others)
    assertTrue(colliding.isEmpty(), "Colliding ids: $colliding")
    assertTrue(byId.keys.none { it.startsWith("custom_") }, "custom_ is reserved")
  }

  @Test
  fun `bundled sources cover every catalog asset`() {
    val requested = mutableListOf<String>()
    val sources =
      CatalogSource.bundled(
        AssetOpener { path ->
          requested.add(path)
          File(assets, path).inputStream()
        },
      )
    val all = sources.flatMap(CatalogSource::load)
    assertEquals(CatalogSource.BUNDLED_PATHS, requested)
    assertEquals(all.size, all.map { it.id }.toSet().size)
  }

  @Test
  fun `each exercise has one JPEG image within the per-image budget`() {
    exercises.forEach { exercise ->
      val id = exercise.id.value
      assertEquals(listOf("catalog/free_exercise_db/$id.jpg"), exercise.images, "Images of $id")
      val image = File(assets, exercise.images.single())
      assertTrue(image.isFile, "Missing image for $id")
      assertTrue(image.length() <= MAX_IMAGE_BYTES, "$id image is ${image.length()} bytes")
      val header = image.inputStream().use { it.readNBytes(2) }
      assertTrue(header.contentEquals(JPEG_MAGIC), "$id image is not a JPEG")
    }
  }

  @Test
  fun `all images fit the total budget and none is orphaned`() {
    val files = File(assets, "catalog/free_exercise_db").listFiles().orEmpty().toList()
    val total = files.sumOf { it.length() }
    assertTrue(total <= MAX_TOTAL_IMAGE_BYTES, "Images take $total bytes")
    val referenced = exercises.flatMap { it.images }.map { it.substringAfterLast('/') }.toSet()
    assertEquals(referenced, files.map { it.name }.toSet())
  }

  @Test
  fun `ambiguous source records get the intended pattern`() {
    val expected =
      mapOf(
        "Barbell_Deadlift" to MovementPattern.Hinge,
        "Clean_Deadlift" to MovementPattern.Olympic,
        "Front_Squat_Clean_Grip" to MovementPattern.Squat,
        "Overhead_Squat" to MovementPattern.Squat,
        "Push_Press_-_Behind_the_Neck" to MovementPattern.PushVertical,
        "Bent_Over_Barbell_Row" to MovementPattern.PullHorizontal,
        "Upright_Barbell_Row" to MovementPattern.PullVertical,
        "Side_Lateral_Raise" to MovementPattern.PushVertical,
        "Gorilla_Chin_Crunch" to MovementPattern.Core,
        "Pullups" to MovementPattern.PullVertical,
        "Rowing_Stationary" to MovementPattern.Cardio,
        "Knee_Tuck_Jump" to MovementPattern.Locomotion,
        "Childs_Pose" to MovementPattern.Mobility,
      )
    expected.forEach { (id, pattern) -> assertEquals(pattern, byId.getValue(id).pattern, id) }
  }

  @Test
  fun `equipment follows the inventory names`() {
    val expected =
      mapOf(
        "Rowing_Stationary" to listOf(Equipment.Rower),
        "Running_Treadmill" to listOf(Equipment.Treadmill),
        "Jogging_Treadmill" to listOf(Equipment.Treadmill),
        "Walking_Treadmill" to listOf(Equipment.Treadmill),
        "Barbell_Bench_Press_-_Medium_Grip" to listOf(Equipment.Barbell, Equipment.Bench),
        "Pullups" to listOf(Equipment.PullUpBar),
        "Inverted_Row" to listOf(Equipment.Barbell),
        "Childs_Pose" to listOf(Equipment.Bodyweight),
      )
    expected.forEach { (id, equipment) -> assertEquals(equipment, byId.getValue(id).equipment, id) }
  }

  @Test
  fun `dumbbell only movements with a named alternative get a kettlebell option`() {
    val affected = listOf("One-Arm_Dumbbell_Row", "Dumbbell_Lunges", "Vertical_Swing")
    affected.forEach { id ->
      assertEquals(
        listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
        byId.getValue(id).equipmentOptions,
        id,
      )
    }
    assertEquals(
      listOf(listOf(Equipment.Kettlebell)),
      byId.getValue("Goblet_Squat").equipmentOptions,
      "A kettlebell-only exercise must not gain a second option",
    )
  }

  @Test
  fun `exercises the inventory or the patterns cannot cover are left out`() {
    val leftOut =
      listOf(
        "Smith_Incline_Shoulder_Raise",
        "Squat_with_Chains",
        "Standing_Barbell_Calf_Raise",
        "Farmers_Walk",
        "Burpees",
        "Push_Press",
      )
    assertTrue(leftOut.none { it in byId }, "Unexpected: ${leftOut.filter { it in byId }}")
  }

  private companion object {
    const val MIN_EXERCISES = 600
    const val MAX_IMAGE_BYTES = 32L * 1024
    const val MAX_TOTAL_IMAGE_BYTES = 14L * 1024 * 1024
    val MINOR_WORDS =
      setOf("a", "an", "and", "at", "for", "in", "of", "on", "or", "the", "to", "with")
    val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
  }
}
