//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.ProjectBindingCompatibility.Outcome
import com.felipebz.zpa.project.OracleIdentifier
import com.felipebz.zpa.project.PackageTypeDeclaration
import com.felipebz.zpa.project.QualifiedName
import com.felipebz.zpa.project.ProjectTypeShape as RecordShape

/**
 * The base type of a record field, as Oracle pairs the fields of two records: a `%ROWTYPE` record takes a record of
 * another kind with the same number of fields when each pair of fields has the same base type. Lengths, precisions and
 * names do not count. CHAR, LONG and ROWID are VARCHAR2 here, LONG RAW is RAW, and FLOAT and INTEGER are NUMBER;
 * PLS_INTEGER is not NUMBER, RAW and the national character types are not VARCHAR2, and NCLOB is not CLOB.
 */
internal enum class FieldBase {
    NUMBER, PLS_INTEGER, BINARY_FLOAT, BINARY_DOUBLE, CHARACTER, NATIONAL_CHARACTER, RAW, CLOB, NCLOB, BLOB, DATE, TIMESTAMP,
    TIMESTAMP_TZ, TIMESTAMP_LTZ, INTERVAL_DS, INTERVAL_YM, BOOLEAN, UROWID;

    companion object {
        fun of(rank: OverloadRank): FieldBase? = when (rank) {
            OverloadRank.NUMBER -> NUMBER
            OverloadRank.PLS_INTEGER -> PLS_INTEGER
            OverloadRank.BINARY_FLOAT -> BINARY_FLOAT
            OverloadRank.BINARY_DOUBLE -> BINARY_DOUBLE
            OverloadRank.VARCHAR2 -> CHARACTER
            OverloadRank.RAW -> RAW
            OverloadRank.CLOB -> CLOB
            OverloadRank.BLOB -> BLOB
            OverloadRank.DATE -> DATE
            OverloadRank.TIMESTAMP -> TIMESTAMP
            OverloadRank.TIMESTAMP_TZ -> TIMESTAMP_TZ
            OverloadRank.TIMESTAMP_LTZ -> TIMESTAMP_LTZ
            OverloadRank.INTERVAL_DS -> INTERVAL_DS
            OverloadRank.INTERVAL_YM -> INTERVAL_YM
            OverloadRank.BOOLEAN -> BOOLEAN
            else -> null
        }
    }
}

/**
 * The base types of the fields of a record value or formal, in order, read when first asked. The list is null when the
 * fields are not known, and an element is null for a field whose type is not known.
 */
@OptIn(ZpaExperimentalApi::class)
internal class RecordFields private constructor(read: () -> List<FieldBase?>?) {
    val bases: List<FieldBase?>? by lazy(LazyThreadSafetyMode.NONE, read)

    companion object {
        fun of(read: () -> List<FieldBase?>?) = RecordFields(read)

        /**
         * The fields of the `%ROWTYPE` record [description] gives when it resolves to a relation whose columns the
         * metadata supplies in full; null for any other description, and for an object table or view, whose row is an
         * instance of a type.
         */
        fun ofRelationRow(description: ProjectExternalTypeDescription): RecordFields? {
            if (description.status != ProjectExternalTypeDescription.Status.RESOLVED) return null
            if (description.anchor.orElse(null) != ProjectTypeReference.Anchor.ROWTYPE) return null
            val relation = description.lookup.flatMap { it.relation }.orElse(null) ?: return null
            if (!relation.isColumnsComplete || relation.rowObjectType.isPresent) return null
            return of { relation.rowFields.map { column -> column.datatype.orElse(null)?.let(DatatypeFamilies::fieldBaseOfExternal) } }
        }

        /** The fields of the record type [id] declared in a package specification of [snapshot]; null for any other declaration. */
        fun ofProjectRecord(
            snapshot: ProjectSnapshot,
            id: ProjectDeclarationId,
            metadata: ProjectExternalMetadata,
            shadowed: (QualifiedName, OracleIdentifier) -> Boolean
        ): RecordFields? {
            val occurrence = snapshot.occurrenceOf(id) ?: return null
            val type = occurrence.declaration as? PackageTypeDeclaration ?: return null
            if (type.shape != RecordShape.RECORD) return null
            val owner = ProjectQualifiedName.wrap(type.owner)
            val schema = snapshot.projectIndex.effectiveSchema(occurrence)?.let(ProjectIdentifier::wrap)
            return of {
                type.recordFields.map { field ->
                    val description = snapshot.describeExternalType(ProjectTypeReference.from(field.typeRef), owner, metadata, schema)
                    val builtIn = DatatypeFamilies.builtInName(description, null)
                    val name = builtIn?.name?.segments?.singleOrNull()
                    val scope = builtIn?.let { DatatypeFamilies.builtInScope(description, owner.name) }
                    if (builtIn != null && (name == null || scope != null && shadowed(scope, name))) null else DatatypeFamilies.fieldBase(description)
                }
            }
        }

        /**
         * Whether a record with the fields [actual] goes to a formal record with the fields [formal]: incompatible when
         * the counts differ or a pair of fields of known types differ, compatible when every pair is known and equal,
         * null when a type, or a side's fields, are not known and no pair proves them different.
         */
        fun compare(actual: RecordFields, formal: RecordFields): Outcome? {
            val actualBases = actual.bases ?: return null
            val formalBases = formal.bases ?: return null
            if (actualBases.size != formalBases.size) return Outcome.INCOMPATIBLE
            var unknown = false
            for (index in actualBases.indices) {
                val a = actualBases[index]
                val f = formalBases[index]
                if (a == null || f == null) unknown = true
                else if (a != f) return Outcome.INCOMPATIBLE
            }
            return if (unknown) null else Outcome.COMPATIBLE
        }
    }
}
