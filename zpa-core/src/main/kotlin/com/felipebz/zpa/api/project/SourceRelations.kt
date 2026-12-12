//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.*
import java.util.*

/**
 * The tables created in the project's sources, by schema and name. A table written without an owner is in its file's
 * schema; a file without one contributes no such table. Of two tables with the same schema and name, the first in file
 * order is kept. A table the sources change with `ALTER TABLE` keeps its columns when the change only adds constraints;
 * otherwise it is not complete: it keeps the columns of its CREATE TABLE unless a column changes, and their nullability
 * is unknown once a constraint changes ([TableChange]).
 */
@OptIn(ZpaExperimentalApi::class)
internal class SourceRelations private constructor(val byName: Map<Pair<ProjectIdentifier, ProjectIdentifier>, ProjectExternalRelation>) {
    companion object {
        val NONE = SourceRelations(emptyMap())

        fun of(
            tablesByFile: Map<FileId, List<SourceTable>>,
            alteredByFile: Map<FileId, List<AlteredTable>>,
            schemasByFile: Map<FileId, OracleIdentifier>
        ): SourceRelations {
            if (tablesByFile.isEmpty()) return NONE
            val changes = HashMap<Pair<OracleIdentifier, OracleIdentifier>, MutableSet<TableChange>>()
            val notNull = HashMap<Pair<OracleIdentifier, OracleIdentifier>, MutableSet<OracleIdentifier>>()
            for ((fileId, altered) in alteredByFile) {
                for (table in altered) {
                    val schema = table.owner ?: schemasByFile[fileId] ?: continue
                    changes.getOrPut(schema to table.name) { EnumSet.noneOf(TableChange::class.java) } += table.changes
                    notNull.getOrPut(schema to table.name, ::HashSet) += table.notNull
                }
            }
            val relations = LinkedHashMap<Pair<ProjectIdentifier, ProjectIdentifier>, ProjectExternalRelation>()
            for ((fileId, tables) in tablesByFile.entries.sortedBy { it.key.value }) {
                for (table in tables) {
                    val schema = table.owner ?: schemasByFile[fileId] ?: continue
                    val key = stored(schema, "schema") to stored(table.name, "relation")
                    if (key in relations) continue
                    relations[key] = relation(key, table, changes[schema to table.name].orEmpty(), notNull[schema to table.name].orEmpty())
                }
            }
            return SourceRelations(Collections.unmodifiableMap(relations))
        }

        private fun relation(
            key: Pair<ProjectIdentifier, ProjectIdentifier>,
            table: SourceTable,
            changes: Set<TableChange>,
            addedNotNull: Set<OracleIdentifier>
        ): ProjectExternalRelation {
            if (TableChange.COLUMNS in changes) return ProjectExternalRelation.fromSource(key.first, key.second, false, emptyList())
            val nullabilityKnown = TableChange.CONSTRAINTS !in changes
            var position = 0
            val columns = table.columns.map { column ->
                ProjectExternalColumn.fromSource(
                    stored(column.name, "column"),
                    if (column.invisible) null else ++position,
                    column.datatype?.let(::datatype),
                    if (nullabilityKnown) !(column.notNull || column.name in addedNotNull) else null
                )
            }
            val complete = table.columnsComplete && changes.all { it == TableChange.ADDS_CONSTRAINTS }
            return ProjectExternalRelation.fromSource(key.first, key.second, complete, columns)
        }

        /**
         * A written datatype as the dictionary describes the column: the length and its unit apart for the character
         * types and `RAW` (`CHAR` and `NCHAR` alone are 1; `VARCHAR` is `VARCHAR2`), the precision and scale apart for
         * `NUMBER` (`*` is no precision). The unit of a length written without `CHAR` or `BYTE` depends on the session
         * that ran the script, so it stays unknown. Any other datatype keeps its written text.
         */
        private fun datatype(written: String): ProjectExternalDatatype {
            val match = SIZED.matchEntire(written) ?: return ProjectExternalDatatype.of(written, null, null, null, null, null)
            val base = match.groupValues[1].let { if (it == "VARCHAR") "VARCHAR2" else it }
            val arguments = match.groups[2]?.value?.split(',')?.map { it.trim() }
            if (base == "NUMBER") {
                val precision = arguments?.getOrNull(0)?.toIntOrNull()
                val scale = arguments?.getOrNull(1)?.toIntOrNull() ?: if (precision != null) 0 else null
                return ProjectExternalDatatype.of(base, null, null, null, precision, scale)
            }
            val size = arguments?.singleOrNull()?.split(' ')
            val length = size?.firstOrNull()?.toIntOrNull() ?: if (arguments == null && base.endsWith("CHAR")) 1 else null
            val semantics = when {
                length == null || base == "RAW" -> null
                base.startsWith("N") || size?.getOrNull(1) == "CHAR" -> ProjectExternalDatatype.LengthSemantics.CHAR
                size?.getOrNull(1) == "BYTE" -> ProjectExternalDatatype.LengthSemantics.BYTE
                else -> null
            }
            return ProjectExternalDatatype.of(base, null, length, semantics, null, null)
        }

        private val SIZED = Regex("""(VARCHAR2|VARCHAR|NVARCHAR2|NCHAR|CHAR|RAW|NUMBER)(?:\((.*)\))?""")

        /** [name] as Oracle stores it: an unquoted name in upper case, a quoted one as written. */
        private fun stored(name: OracleIdentifier, what: String) = dictionaryIdentifier(name.lookupName, what)
    }
}
