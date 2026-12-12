//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.semantics

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/**
 * What a plain name written in an expression (or the name of a call in a PL/SQL expression, the cursor of `OPEN`,
 * `FETCH` or `CLOSE`, or a segment of a qualified name) binds among the file's declarations, in PL/SQL or in SQL inside PL/SQL,
 * as the local name resolution decides it. Built-ins (`SYSDATE`, `USER`…) and schema objects are not declarations of
 * the file: a caller that knows one decides with [NothingLocal].
 */
@ZpaExperimentalApi
public sealed interface NameBinding {
    /**
     * A declaration of the file named by the name; in SQL, no relation of the statement can have a column of that name
     * (the only relations are the `DUAL` table, and the name is not `DUMMY`).
     */
    public class Local(public val declaration: NameDeclaration) : NameBinding {
        override fun equals(other: Any?): Boolean = other is Local && declaration == other.declaration

        override fun hashCode(): Int = declaration.hashCode()

        override fun toString(): String = "Local($declaration)"
    }

    /**
     * In SQL: a column of a relation in scope would take the name before [declaration], which binds it otherwise (a
     * declaration of the file, or of the package's specification in another project file). For the first segment of a
     * qualified name, a relation named like it takes it when it has the column of the next segment. This answer does not
     * read the relations' columns; `columnBinding` does, with the scan's external metadata.
     */
    public class ColumnOrLocal(public val declaration: NameDeclaration) : NameBinding {
        override fun equals(other: Any?): Boolean = other is ColumnOrLocal && declaration == other.declaration

        override fun hashCode(): Int = declaration.hashCode()

        override fun toString(): String = "ColumnOrLocal($declaration)"
    }

    /**
     * Proven: no declaration of the file is visible under the name. [sqlColumnPossible] is true in SQL when a relation
     * of the statement could have a column of that name (any relation but the `DUAL` table, or the name `DUMMY`), or
     * takes the first name of a qualified one (`alias.col`).
     */
    public class NothingLocal(public val sqlColumnPossible: Boolean) : NameBinding {
        override fun equals(other: Any?): Boolean = other is NothingLocal && sqlColumnPossible == other.sqlColumnPossible

        override fun hashCode(): Int = sqlColumnPossible.hashCode()

        override fun toString(): String = if (sqlColumnPossible) "NothingLocal(column possible)" else "NothingLocal"
    }

    /**
     * Not decided; [reasons] says what the analysis could not see. Never a proof.
     *
     * [candidate] is the one declaration the name would bind if the [reasons] did not apply, as far as the declarations
     * already visible tell: for a qualified name, the one its last segment would bind (never its qualifier when the
     * member is missing). It is null when no declaration is visible, when several are (overloads, duplicates), or when
     * the one found is declared after the name. It is a hint, not a binding: it takes no part in the textual form.
     */
    public class Unknown(reasons: Set<Uncertainty>, public val candidate: NameDeclaration? = null) : NameBinding {
        public val reasons: Set<Uncertainty> = reasons.toSet()

        override fun equals(other: Any?): Boolean = other is Unknown && reasons == other.reasons && candidate == other.candidate

        override fun hashCode(): Int = reasons.hashCode() * 31 + candidate.hashCode()

        override fun toString(): String = "Unknown$reasons"
    }

    /** No evidence: the file was not analyzed, or the node is not such a name. */
    public class Unavailable(public val reason: Unavailability) : NameBinding {
        override fun equals(other: Any?): Boolean = other is Unavailable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unavailable($reason)"
    }
}

/**
 * A declaration that a name binds: its kind and position. In this file ([fileId] null) the position is its name's; a
 * member of the package specification in another project file [fileId] is placed at the start of its declaration.
 */
@ZpaExperimentalApi
public class NameDeclaration internal constructor(public val kind: NameDeclarationKind, public val line: Int, public val column: Int, public val fileId: String? = null) {
    override fun equals(other: Any?): Boolean = other is NameDeclaration && kind == other.kind && line == other.line && column == other.column &&
        fileId == other.fileId

    override fun hashCode(): Int = ((kind.hashCode() * 31 + line) * 31 + column) * 31 + fileId.hashCode()

    override fun toString(): String = "$kind@" + (fileId?.let { "$it:" } ?: "") + "$line:$column"
}

/** The kind of a declaration a name binds. */
@ZpaExperimentalApi
public enum class NameDeclarationKind {
    /** A variable or constant. */
    VARIABLE,

    /** A subprogram or cursor parameter. */
    PARAMETER,

    /** The index of a `FOR` loop, or the record of a cursor `FOR` loop. */
    LOOP_INDEX,

    /** A function: the name calls it without arguments. */
    FUNCTION,

    PROCEDURE,
    CURSOR,
    EXCEPTION,

    /** A subtype, a record, collection or ref cursor type, or an object type. */
    TYPE,

    /** An attribute of an object type. */
    ATTRIBUTE,

    /** A label, package, trigger or type body. */
    OTHER
}
