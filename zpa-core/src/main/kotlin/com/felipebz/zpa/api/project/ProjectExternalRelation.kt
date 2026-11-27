//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.immutableList
import java.util.*

/**
 * Detached external relation (table or view) identified by its exact dictionary schema and name. It is not a project
 * declaration: it has no file, source range or declaration ID.
 */
@ZpaExperimentalApi
public class ProjectExternalRelation private constructor(
    public val schema: ProjectIdentifier,
    public val name: ProjectIdentifier,
    /**
     * Every user-generated column (visible and invisible, i.e. every `ALL_TAB_COLUMNS` row) is supplied. System-generated
     * hidden columns are outside this guarantee.
     */
    public val isColumnsComplete: Boolean,
    columns: List<ProjectExternalColumn>,
    rowObjectType: ProjectExternalDatatype?,
    /** Whether the relation is a view (`ALL_VIEWS`) rather than a table. */
    public val isView: Boolean
) {
    /** `[schema, name]`, each one segment. */
    public val qualifiedName: ProjectQualifiedName = ProjectQualifiedName.ofIdentifiers(listOf(schema, name))

    /** Positioned columns in ascending `COLUMN_ID`, then unpositioned (invisible) columns in supplied order. Runtime-unmodifiable. */
    public val columns: List<ProjectExternalColumn> = immutableList(columns.filter { it.position.isPresent }.sortedBy { it.position.asInt } + columns.filter { !it.position.isPresent })

    /** The `%ROWTYPE` fields: positioned columns only, in ascending `COLUMN_ID`. Runtime-unmodifiable. */
    public val rowFields: List<ProjectExternalColumn> = immutableList(this.columns.filter { it.position.isPresent })

    /**
     * Present only for an object table or an object view (including an `XMLTYPE` view), whose `%ROWTYPE` is an instance
     * of this type rather than a record; [rowFields] then lists only the supplied top-level attribute columns.
     */
    public val rowObjectType: Optional<ProjectExternalDatatype> = Optional.ofNullable(rowObjectType)

    private val byName: Map<ProjectIdentifier, ProjectExternalColumn> = this.columns.associateBy { it.name }

    @JvmSynthetic
    internal fun column(name: ProjectIdentifier): ProjectExternalColumn? = byName[name]

    override fun equals(other: Any?): Boolean = other is ProjectExternalRelation && schema == other.schema &&
        name == other.name && isColumnsComplete == other.isColumnsComplete && columns == other.columns &&
        rowObjectType == other.rowObjectType && isView == other.isView

    override fun hashCode(): Int = Objects.hash(schema, name, isColumnsComplete, columns, rowObjectType, isView)

    override fun toString(): String =
        "$qualifiedName (${if (isView) "view, " else ""}${columns.size} columns${if (isColumnsComplete) "" else ", partial"})"

    public companion object {
        /**
         * @param dictionarySchema `OWNER` exactly as in the data dictionary
         * @param dictionaryName `TABLE_NAME` exactly as in the data dictionary
         * @param columnsComplete whether every user-generated column is supplied
         * @throws IllegalArgumentException for invalid names, duplicate column names or duplicate positions
         */
        @JvmStatic
        public fun of(dictionarySchema: String, dictionaryName: String, columnsComplete: Boolean, columns: List<ProjectExternalColumn>): ProjectExternalRelation =
            create(dictionarySchema, dictionaryName, columnsComplete, columns, null, view = false)

        /** As [of], for an object table whose row is an instance of [rowType]. */
        @JvmStatic
        public fun objectTable(
            dictionarySchema: String,
            dictionaryName: String,
            rowType: ProjectExternalDatatype,
            columnsComplete: Boolean,
            columns: List<ProjectExternalColumn>
        ): ProjectExternalRelation = create(dictionarySchema, dictionaryName, columnsComplete, columns, rowType, view = false)

        /** As [of], for a view. */
        @JvmStatic
        public fun view(dictionarySchema: String, dictionaryName: String, columnsComplete: Boolean, columns: List<ProjectExternalColumn>): ProjectExternalRelation =
            create(dictionarySchema, dictionaryName, columnsComplete, columns, null, view = true)

        /** As [view], for an object view whose row is an instance of [rowType]. */
        @JvmStatic
        public fun objectView(
            dictionarySchema: String,
            dictionaryName: String,
            rowType: ProjectExternalDatatype,
            columnsComplete: Boolean,
            columns: List<ProjectExternalColumn>
        ): ProjectExternalRelation = create(dictionarySchema, dictionaryName, columnsComplete, columns, rowType, view = true)

        /** A table created in a project source; the names are as the source writes them, read as Oracle reads them. */
        @JvmSynthetic
        internal fun fromSource(schema: ProjectIdentifier, name: ProjectIdentifier, columnsComplete: Boolean, columns: List<ProjectExternalColumn>) =
            ProjectExternalRelation(schema, name, columnsComplete, columns, null, false)

        private fun create(
            schema: String,
            name: String,
            columnsComplete: Boolean,
            columns: List<ProjectExternalColumn>,
            rowType: ProjectExternalDatatype?,
            view: Boolean
        ): ProjectExternalRelation {
            val nullableColumns: List<ProjectExternalColumn?> = columns
            val copy = ArrayList<ProjectExternalColumn>(nullableColumns.size)

            for ((index, column) in nullableColumns.withIndex()) {
                copy += requireNotNull(column) {
                    "The column at index $index must not be null"
                }
            }

            val duplicateName = copy.groupBy { it.name }.entries.firstOrNull { it.value.size > 1 }
            require(duplicateName == null) { "Duplicate column name: ${duplicateName!!.key}" }
            val duplicatePosition = copy.filter { it.position.isPresent }.groupBy { it.position.asInt }.entries.firstOrNull { it.value.size > 1 }
            require(duplicatePosition == null) { "Duplicate column position: ${duplicatePosition!!.key}" }
            return ProjectExternalRelation(dictionaryIdentifier(schema, "schema"), dictionaryIdentifier(name, "relation"), columnsComplete, copy, rowType, view)
        }
    }
}
