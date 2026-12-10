package com.nullnumber1.aifit.features.catalog.list

import com.nullnumber1.aifit.core.catalog.searchKey
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern

/** Search text and chip selections. Empty sets mean "no restriction". */
data class CatalogFilter(
  val query: String = "",
  val patterns: Set<MovementPattern> = emptySet(),
  val equipment: Set<Equipment> = emptySet(),
)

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
