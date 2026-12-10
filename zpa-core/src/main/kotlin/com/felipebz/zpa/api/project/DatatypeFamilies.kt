//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.OracleIdentifier
import com.felipebz.zpa.project.QualifiedName
import java.util.*

/** Outcome of passing an actual of one family to a formal of another. Only [INCOMPATIBLE] may ever eliminate. */
internal enum class DatatypeCompatibility {
    /** A single candidate with this pairing compiles (it says nothing about overload preference). */
    COMPATIBLE,

    /** No implicit conversion exists: a candidate with this pairing is never chosen. */
    INCOMPATIBLE,

    /** The outcome depends on the PLSQL_IMPLICIT_CONVERSION_BOOL setting of the calling unit. */
    ENVIRONMENT_DEPENDENT,

    /** Not decidable from family identity (interval kinds, nominal composite identity) or not classified. */
    UNKNOWN
}

/**
 * Exact built-in name classification and Oracle's actual-to-formal compatibility relation. Unknown or ambiguous
 * names stay unclassified (null); nothing is inferred from spelling similarity, categories or expressions.
 */
@OptIn(ZpaExperimentalApi::class)
internal object DatatypeFamilies {
    private const val LONG_RAW = "LONG RAW"

    private val names: Map<String, ProjectDatatypeFamily> = buildMap {
        fun put(family: ProjectDatatypeFamily, vararg names: String) = names.forEach { put(it, family) }
        put(
            ProjectDatatypeFamily.NUMERIC, "NUMBER", "INTEGER", "INT", "SMALLINT", "DEC", "DECIMAL", "NUMERIC", "FLOAT", "REAL",
            // DOUBLE is the retained leading word of DOUBLE PRECISION.
            "DOUBLE", "PLS_INTEGER", "BINARY_INTEGER", "NATURAL", "NATURALN", "POSITIVE", "POSITIVEN", "SIGNTYPE",
            "SIMPLE_INTEGER", "BINARY_FLOAT", "BINARY_DOUBLE", "SIMPLE_FLOAT", "SIMPLE_DOUBLE"
        )
        put(
            ProjectDatatypeFamily.CHARACTER, "VARCHAR2", "VARCHAR", "LONG", "CHAR", "CHARACTER", "STRING", "NCHAR", "NVARCHAR2",
            // The subtypes of DBMS_STANDARD, visible as predefined names as those of STANDARD are.
            "DBMS_ID", "DBMS_QUOTED_ID", "DBMS_ID_30", "DBMS_QUOTED_ID_30", "DBMS_ID_128", "DBMS_QUOTED_ID_128"
        )
        put(ProjectDatatypeFamily.CLOB, "CLOB", "NCLOB")
        put(ProjectDatatypeFamily.BLOB, "BLOB")
        put(ProjectDatatypeFamily.RAW, "RAW", LONG_RAW)
        // TIMESTAMP covers WITH [LOCAL] TIME ZONE: every variant behaves as DATE.
        put(ProjectDatatypeFamily.DATETIME, "DATE", "TIMESTAMP", "TIMESTAMP_UNCONSTRAINED", "TIMESTAMP_TZ_UNCONSTRAINED", "TIMESTAMP_LTZ_UNCONSTRAINED")
        // INTERVAL is the retained leading word of both DAY TO SECOND and YEAR TO MONTH.
        put(ProjectDatatypeFamily.INTERVAL, "INTERVAL", "DSINTERVAL_UNCONSTRAINED", "YMINTERVAL_UNCONSTRAINED")
        put(ProjectDatatypeFamily.BOOLEAN, "BOOLEAN", "BOOL")
        put(ProjectDatatypeFamily.JSON, "JSON")
        put(ProjectDatatypeFamily.ROWID, "ROWID", "UROWID")
        put(ProjectDatatypeFamily.BFILE, "BFILE")
        // Not classified: REF CURSOR, owned types.
    }

    /**
     * The multi-word built-in spellings recognized as text (precision and length groups removed, single spaces).
     * STANDARD declares LONG as a subtype of VARCHAR2 and LONG RAW as a subtype of RAW.
     */
    private val multiWord: Map<String, ProjectDatatypeFamily> = mapOf(
        LONG_RAW to ProjectDatatypeFamily.RAW,
        "TIMESTAMP WITH TIME ZONE" to ProjectDatatypeFamily.DATETIME,
        "TIMESTAMP WITH LOCAL TIME ZONE" to ProjectDatatypeFamily.DATETIME,
        "INTERVAL DAY TO SECOND" to ProjectDatatypeFamily.INTERVAL,
        "INTERVAL YEAR TO MONTH" to ProjectDatatypeFamily.INTERVAL,
        "DOUBLE PRECISION" to ProjectDatatypeFamily.NUMERIC
    )

    /**
     * Family of a built-in type name written in source: exactly one unquoted segment naming a supported built-in.
     * A quoted or qualified name is a user-defined type, whatever its spelling.
     */
    fun ofName(name: QualifiedName): ProjectDatatypeFamily? {
        val segment = name.segments.singleOrNull() ?: return null
        if (segment.quoted) return null
        return names[segment.lookupName]
    }

    /**
     * Family of a built-in type spelled as text (a dictionary DATA_TYPE or a caller-supplied name): length, precision
     * and scale groups are ignored, a single word goes through [ofName], and only the known LONG RAW, TIMESTAMP,
     * INTERVAL and DOUBLE PRECISION phrases are accepted among multi-word spellings. Quotes, dots or anything else stay unclassified.
     */
    fun ofTypeName(text: String): ProjectDatatypeFamily? {
        if (text.contains('"') || text.contains('.')) return null
        val stripped = stripGroups(text) ?: return null
        val words = stripped.trim().split(WHITESPACE).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        if (words.size > 1) return multiWord[words.joinToString(" ").uppercase(Locale.ROOT)]
        val word = words.single()
        if (!word.all { it.isLetterOrDigit() || it == '_' || it == '$' || it == '#' }) return null
        return ofName(QualifiedName(OracleIdentifier.fromSource(word)))
    }

    /**
     * The names of the types and subtypes STANDARD and DBMS_STANDARD declare, with the leading word of each other multi-word
     * name, without SYS_REFCURSOR and ORA_NAME_LIST_T; TABLE is the pseudo-type
     * of a polymorphic table function.
     */
    private val predefinedScalarNames = setOf(
        "BOOLEAN", "BOOL", "DATE", "NUMBER", "FLOAT", "REAL", "DOUBLE", "INTEGER", "INT", "SMALLINT", "DECIMAL", "NUMERIC", "DEC",
        "BINARY_INTEGER", "NATURAL", "NATURALN", "POSITIVE", "POSITIVEN", "SIGNTYPE", "PLS_INTEGER", "SIMPLE_INTEGER",
        "BINARY_FLOAT", "BINARY_DOUBLE", "SIMPLE_FLOAT", "SIMPLE_DOUBLE", "BINARY",
        "VARCHAR2", "VARCHAR", "STRING", "LONG", LONG_RAW, "RAW", "ROWID", "UROWID", "CHAR", "CHARACTER", "NATIONAL", "NCHAR", "NVARCHAR2",
        "MLSLABEL", "BLOB", "CLOB", "NCLOB", "BFILE", "JSON", "VECTOR",
        "TIME", "TIMESTAMP", "INTERVAL", "TIME_UNCONSTRAINED", "TIME_TZ_UNCONSTRAINED", "TIMESTAMP_UNCONSTRAINED",
        "TIMESTAMP_TZ_UNCONSTRAINED", "TIMESTAMP_LTZ_UNCONSTRAINED", "YMINTERVAL_UNCONSTRAINED", "DSINTERVAL_UNCONSTRAINED",
        "DBMS_ID", "DBMS_QUOTED_ID", "DBMS_ID_30", "DBMS_QUOTED_ID_30", "DBMS_ID_128", "DBMS_QUOTED_ID_128", "TABLE"
    )

    /**
     * The composite kind of a type written as the unquoted one-segment [name] that no local or package declaration
     * declares: SYS_REFCURSOR is a ref cursor; any name that is not a predefined type names a schema object (a type
     * created with CREATE TYPE, or a synonym of one), since schema-level types never shadow predefined names; a
     * predefined name otherwise (a scalar, the collection ORA_NAME_LIST_T) is null.
     */
    fun undeclaredTypeKind(name: OracleIdentifier): CompositeKind? = when {
        name.quoted -> null
        name.lookupName == "SYS_REFCURSOR" -> CompositeKind.REF_CURSOR
        name.lookupName == "ORA_NAME_LIST_T" || name.lookupName in predefinedScalarNames -> null
        else -> CompositeKind.SCHEMA_OBJECT
    }

    /** Whether [name] is an undeclared type name that is not a scalar predefined type (see [undeclaredTypeKind]). */
    fun isNonScalarTypeName(name: OracleIdentifier): Boolean =
        !name.quoted && (name.lookupName == "ORA_NAME_LIST_T" || undeclaredTypeKind(name) != null)

    /** A described composite that is a type created with CREATE TYPE (a schema object), or null. */
    fun compositeKind(description: ProjectExternalTypeDescription): CompositeKind? =
        if (description.status == ProjectExternalTypeDescription.Status.NOT_EXTERNAL &&
            description.source.status == ProjectTypeDescription.Status.DECLARED_TYPE &&
            description.source.declaration.orElse(null)?.kind == ProjectDeclarationKind.STANDALONE_TYPE
        ) CompositeKind.SCHEMA_OBJECT else null

    fun declaredCompositeType(description: ProjectExternalTypeDescription): DeclaredCompositeType? {
        if (description.status != ProjectExternalTypeDescription.Status.NOT_EXTERNAL) return null
        if (description.anchor.orElse(null) == ProjectTypeReference.Anchor.ROWTYPE) return null
        val source = description.source
        if (source.status != ProjectTypeDescription.Status.DECLARED_TYPE) return null
        val type = source.declaration.orElse(null) as? ProjectPackageTypeView ?: return null
        val shape = type.shape.orElse(null)
        return when (shape) {
            ProjectTypeShape.RECORD -> DeclaredCompositeType.Project(type.id, record = true)
            ProjectTypeShape.COLLECTION -> DeclaredCompositeType.Project(type.id, record = false)
            else -> null
        }
    }

    /** The object type or collection created with CREATE TYPE that [description] reaches in the project, or null. */
    fun objectType(description: ProjectExternalTypeDescription): ProjectDeclarationId? {
        if (description.status != ProjectExternalTypeDescription.Status.NOT_EXTERNAL) return null
        if (description.anchor.orElse(null) == ProjectTypeReference.Anchor.ROWTYPE) return null
        val source = description.source
        if (source.status != ProjectTypeDescription.Status.DECLARED_TYPE) return null
        val type = source.declaration.orElse(null) as? ProjectStandaloneTypeView ?: return null
        return type.id.takeIf { type.shape.orElse(null) == ProjectTypeShape.OBJECT || type.shape.orElse(null) == ProjectTypeShape.COLLECTION }
    }

    /** The overload rank of a built-in type spelled as text, read as [ofTypeName] reads it; null when not known. */
    fun rankOfTypeName(text: String): OverloadRank? {
        if (text.contains('"') || text.contains('.')) return null
        val stripped = stripGroups(text) ?: return null
        val words = stripped.trim().split(WHITESPACE).filter { it.isNotEmpty() }.map { it.uppercase(Locale.ROOT) }
        return OverloadRank.ofText(words)
    }

    /** Family of a dictionary datatype: owner-less, known spellings only (see [ofTypeName]). */
    fun ofExternal(datatype: ProjectExternalDatatype): ProjectDatatypeFamily? {
        if (datatype.typeOwner.isPresent) return null
        return ofTypeName(datatype.name)
    }

    /**
     * The overload rank of a dictionary datatype: owner-less, its `DATA_TYPE` without the parenthesized groups
     * (`TIMESTAMP(6) WITH TIME ZONE` is TIMESTAMP WITH TIME ZONE, `INTERVAL DAY(2) TO SECOND(6)` is INTERVAL DAY TO
     * SECOND, `FLOAT` is NUMBER); null for an owned type or a spelling the rank tables do not know.
     */
    fun rankOfExternal(datatype: ProjectExternalDatatype): OverloadRank? {
        if (datatype.typeOwner.isPresent) return null
        val text = datatype.name
        if (text.contains('"') || text.contains('.')) return null
        val stripped = stripGroups(text) ?: return null
        val words = stripped.trim().split(WHITESPACE).filter { it.isNotEmpty() }.map { it.uppercase(Locale.ROOT) }
        return OverloadRank.ofDictionaryText(words)
    }

    /** The overload rank of a column `%TYPE` resolved from external metadata ([rankOfExternal]); null for any other description. */
    fun externalRank(description: ProjectExternalTypeDescription): OverloadRank? {
        if (description.status != ProjectExternalTypeDescription.Status.RESOLVED) return null
        if (description.anchor.orElse(null) != ProjectTypeReference.Anchor.TYPE) return null
        return description.lookup.flatMap { it.column }.flatMap { it.datatype }.orElse(null)?.let { rankOfExternal(it) }
    }

    private val fieldBaseNames = mapOf(
        "NCHAR" to FieldBase.NATIONAL_CHARACTER, "NVARCHAR2" to FieldBase.NATIONAL_CHARACTER, "NCLOB" to FieldBase.NCLOB,
        "ROWID" to FieldBase.CHARACTER, "UROWID" to FieldBase.UROWID
    )

    private fun fieldBaseOfWords(words: List<String>, rank: OverloadRank?): FieldBase? =
        words.singleOrNull()?.let(fieldBaseNames::get) ?: rank?.let(FieldBase::of)

    private fun wordsOf(text: String): List<String>? {
        if (text.contains('"') || text.contains('.')) return null
        return stripGroups(text)?.trim()?.split(WHITESPACE)?.filter { it.isNotEmpty() }?.map { it.uppercase(Locale.ROOT) }
    }

    /** The field base of a built-in type spelled as text, with [rank] the exact type read from the written type when it is more than the name. */
    fun fieldBaseOfTypeName(text: String, rank: OverloadRank?): FieldBase? {
        if (text.none { it == '(' || it == ' ' }) {
            fieldBaseNames[text.uppercase(Locale.ROOT)]?.let { return it }
            if (rank != null) return FieldBase.of(rank)
        }
        val words = wordsOf(text) ?: return null
        return fieldBaseOfWords(words, rank ?: OverloadRank.ofText(words))
    }

    /** The field base of a dictionary datatype: owner-less, its `DATA_TYPE` read as [rankOfExternal] reads it. */
    fun fieldBaseOfExternal(datatype: ProjectExternalDatatype): FieldBase? {
        if (datatype.typeOwner.isPresent) return null
        val words = wordsOf(datatype.name) ?: return null
        return fieldBaseOfWords(words, OverloadRank.ofDictionaryText(words))
    }

    /**
     * The field base of the type [description] reaches: a source walk ending at a built-in, or a resolved column `%TYPE`.
     * A built-in name a package member may shadow is not checked here.
     */
    fun fieldBase(description: ProjectExternalTypeDescription): FieldBase? = when (description.status) {
        ProjectExternalTypeDescription.Status.NOT_EXTERNAL -> builtInName(description, null)?.let { name ->
            name.name.segments.singleOrNull()?.takeUnless { it.quoted }?.let { segment ->
                fieldBaseOfWords(
                    listOf(segment.lookupName), OverloadRank.of(name.name, description.source.terminalReference.map { it.writtenIdentity }.orElse(null))
                )
            }
        }
        ProjectExternalTypeDescription.Status.RESOLVED ->
            if (description.anchor.orElse(null) != ProjectTypeReference.Anchor.TYPE) null
            else description.lookup.flatMap { it.column }.flatMap { it.datatype }.orElse(null)?.let { fieldBaseOfExternal(it) }
        else -> null
    }

    /** Removes balanced, non-nested `( … )` groups whose content is digits, commas, spaces and length semantics. */
    private fun stripGroups(text: String): String? {
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val c = text[index]
            when (c) {
                '(' -> {
                    val close = text.indexOf(')', index)
                    if (close < 0) return null
                    val content = text.substring(index + 1, close).uppercase(Locale.ROOT)
                    if (!GROUP_CONTENT.matches(content)) return null
                    out.append(' ')
                    index = close + 1
                }
                ')' -> return null
                else -> {
                    out.append(c)
                    index++
                }
            }
        }
        return out.toString()
    }

    private val WHITESPACE = Regex("\\s+")
    private val GROUP_CONTENT = Regex("\\s*(\\d+|\\*)\\s*(,\\s*-?\\d+\\s*)?(BYTE|CHAR)?\\s*")

    /**
     * Family of a type described through the source/external composition, for the request [startReference] (a retained
     * reference) or [startName] (a name query). Only conclusive statuses classify:
     * - `NOT_EXTERNAL` with a source built-in (terminal reference, else the request name), or with a source RECORD,
     *   COLLECTION or OBJECT declaration;
     * - `RESOLVED` column `%TYPE` with an owner-less datatype, or `RESOLVED` `%ROWTYPE`;
     * - `REMOTE` `%ROWTYPE` (a row on any database). A `REMOTE` `%TYPE` has no family: its column is not known here.
     *
     * A retained reference written with `%ROWTYPE` is COMPOSITE whatever its resolution: any declaration that compiles
     * with it holds a record (table, view or cursor row), and one that does not compile cannot receive a call. The shape
     * names no relation or field, so it can only separate composite from scalar, never one composite from another.
     *
     * A built-in name is classified as the predefined type; callers holding the declaring package must still check
     * that no package member shadows it ([builtInName] gives the name to check).
     */
    fun ofDescription(description: ProjectExternalTypeDescription, startName: ProjectQualifiedName?, startReference: ProjectTypeReference?): ProjectDatatypeFamily? {
        if (isRowtypeReference(startReference)) return ProjectDatatypeFamily.COMPOSITE
        val source = description.source
        return when (description.status) {
            ProjectExternalTypeDescription.Status.NOT_EXTERNAL -> when (source.status) {
                ProjectTypeDescription.Status.BUILT_IN -> builtInName(description, startName)?.let { ofName(it.name) }
                ProjectTypeDescription.Status.DECLARED_TYPE -> {
                    val shape = (source.declaration.get() as? ProjectShapedTypeView)?.shape?.orElse(null)
                    if (shape == ProjectTypeShape.RECORD || shape == ProjectTypeShape.COLLECTION || shape == ProjectTypeShape.OBJECT) {
                        ProjectDatatypeFamily.COMPOSITE
                    } else null
                }
                else -> null
            }
            ProjectExternalTypeDescription.Status.RESOLVED -> when (description.anchor.orElse(null)) {
                ProjectTypeReference.Anchor.ROWTYPE -> ProjectDatatypeFamily.COMPOSITE
                ProjectTypeReference.Anchor.TYPE -> description.lookup.flatMap { it.column }.flatMap { it.datatype }.orElse(null)?.let { ofExternal(it) }
                null -> null
            }
            ProjectExternalTypeDescription.Status.REMOTE ->
                if (description.anchor.orElse(null) == ProjectTypeReference.Anchor.ROWTYPE) ProjectDatatypeFamily.COMPOSITE else null
            else -> null
        }
    }

    /** True when [reference] is a retained reference written with `%ROWTYPE`. */
    fun isRowtypeReference(reference: ProjectTypeReference?): Boolean =
        reference != null && reference.kind == ProjectTypeReference.Kind.ANCHORED &&
            reference.anchor.orElse(null) == ProjectTypeReference.Anchor.ROWTYPE

    /** The built-in name a conclusive source walk stopped at, or null when the walk did not end at a built-in. */
    fun builtInName(description: ProjectExternalTypeDescription, startName: ProjectQualifiedName?): ProjectQualifiedName? {
        if (description.status != ProjectExternalTypeDescription.Status.NOT_EXTERNAL) return null
        val source = description.source
        if (source.status != ProjectTypeDescription.Status.BUILT_IN) return null
        return source.terminalReference.map { it.name }.orElse(null) ?: startName
    }

    /**
     * The package whose scope resolved the built-in name: the owner of the last followed step (for a field, the package
     * of the record type that declares it), else [requestOwner].
     */
    fun builtInScope(description: ProjectExternalTypeDescription, requestOwner: QualifiedName?): QualifiedName? =
        when (val last = description.source.steps.lastOrNull()) {
            is ProjectPackageValueView -> last.owner.name
            is ProjectSubtypeView -> last.owner.name
            is ProjectPackageTypeView -> last.owner.name
            null -> requestOwner
            else -> null
        }

    /**
     * True when [description] identifies a type: a source walk ending at a built-in or a declared type, or a resolved
     * external reading. Its family may still be unsupported (REF CURSOR, owned types).
     */
    fun isConclusive(description: ProjectExternalTypeDescription): Boolean = when (description.status) {
        ProjectExternalTypeDescription.Status.RESOLVED -> true
        ProjectExternalTypeDescription.Status.NOT_EXTERNAL -> description.source.status == ProjectTypeDescription.Status.BUILT_IN ||
            description.source.status == ProjectTypeDescription.Status.DECLARED_TYPE
        else -> false
    }

    private const val C = 'C'
    private const val X = 'X'
    private const val E = 'E'

    /**
     * Rows: actual family; columns: formal family, both in [ProjectDatatypeFamily] order. `C` compiles, `X` is rejected
     * (PLS-00306) for every member pair and parameter mode, `E` depends on PLSQL_IMPLICIT_CONVERSION_BOOL,
     * `U` is not decidable: interval day/second versus year/month is not retained, and composite identity is nominal
     * (a `%ROWTYPE` formal even accepts a same-shaped record).
     */
    private val matrix = arrayOf(
        //          NUM CHR CLB BLB RAW DTM INT BOO JSN RID CMP BFL
        /* NUM */ "CCXXXXXEXXXX",
        /* CHR */ "CCCXCCCEXCXX",
        /* CLB */ "XCCXXXXXXXXX",
        /* BLB */ "XXXCCXXXXXXX",
        /* RAW */ "XCXCCXXXXXXX",
        /* DTM */ "XCXXXCXXXXXX",
        /* INT */ "XCXXXXUXXXXX",
        /* BOO */ "EEXXXXXCXXXX",
        /* JSN */ "XXXXXXXXCXXX",
        /* RID */ "XCXXXXXXXCXX",
        /* CMP */ "XXXXXXXXXXUX",
        /* BFL */ "XXXXXXXXXXXC"
    )

    init {
        val size = ProjectDatatypeFamily.entries.size
        check(matrix.size == size && matrix.all { it.length == size }) { "Malformed compatibility matrix" }
    }

    /** Compatibility of an actual of family [actual] with a formal of family [formal]; unclassified sides are UNKNOWN. */
    fun compatibility(actual: ProjectDatatypeFamily?, formal: ProjectDatatypeFamily?): DatatypeCompatibility {
        if (actual == null || formal == null) return DatatypeCompatibility.UNKNOWN
        return when (matrix[actual.ordinal][formal.ordinal]) {
            C -> DatatypeCompatibility.COMPATIBLE
            X -> DatatypeCompatibility.INCOMPATIBLE
            E -> DatatypeCompatibility.ENVIRONMENT_DEPENDENT
            else -> DatatypeCompatibility.UNKNOWN
        }
    }
}
