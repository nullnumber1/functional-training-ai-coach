package com.nullnumber1.aifit.features.catalog.list

import androidx.compose.runtime.saveable.Saver
import com.nullnumber1.aifit.core.catalog.searchKey
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.limitFreeText

/** Search text and chip selections. Empty sets mean "no restriction". */
data class CatalogFilter(
  val query: String = "",
  val patterns: Set<MovementPattern> = emptySet(),
  val equipment: Set<Equipment> = emptySet(),
) {
  companion object {
    /**
     * The filter in the saved state (#712): the text, the pattern names and the equipment names.
     * The text is cut because the saved state is small. A name that this version does not know is
     * ignored.
     */
    internal val Saver: Saver<CatalogFilter, Any> =
      Saver(
        save = { filter ->
          arrayListOf(
            filter.query.limitFreeText(),
            filter.patterns.mapTo(ArrayList()) { it.name },
            filter.equipment.mapTo(ArrayList()) { it.name },
          )
        },
        restore = { saved ->
          val parts = saved as? List<*>
          val patterns = (parts?.getOrNull(1) as? List<*>).orEmpty()
          val equipment = (parts?.getOrNull(2) as? List<*>).orEmpty()
          CatalogFilter(
            query = parts?.firstOrNull() as? String ?: "",
            patterns = MovementPattern.entries.filterTo(mutableSetOf()) { it.name in patterns },
            equipment = Equipment.entries.filterTo(mutableSetOf()) { it.name in equipment },
          )
        },
      )
  }
}

/** Either name matches, ignoring case and `ё`/`е`; chips work as before. */
fun applyFilter(rows: List<ExerciseRowUi>, filter: CatalogFilter): List<ExerciseRowUi> {
  val query = searchKey(filter.query.trim())
  return rows.filter { row ->
    (query.isEmpty() ||
      searchKey(row.name).contains(query) ||
      row.nameEnglish?.let { searchKey(it).contains(query) } == true) &&
      (filter.patterns.isEmpty() || row.pattern in filter.patterns) &&
      (filter.equipment.isEmpty() || row.equipment.any { it in filter.equipment })
  }
}
