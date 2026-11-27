//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.semantics

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/**
 * The field a segment written after a value names (`code` of `g_rec.code`, `items` of `g_rows(1).items`, `inner`
 * and `code` of `l_out.inner.code`): a field of a record type, an attribute of an object type, or an item of the select
 * list a cursor row follows, as zpa resolves it from the value's declared type. A guess is never a [Field].
 */
@ZpaExperimentalApi
public sealed interface FieldBinding {
    /** The segment names [declaration]. */
    public class Field(public val declaration: FieldDeclaration) : FieldBinding {
        override fun equals(other: Any?): Boolean = other is Field && declaration == other.declaration

        override fun hashCode(): Int = declaration.hashCode()

        override fun toString(): String = "Field($declaration)"
    }

    /** Not decided; [reasons] says what the analysis could not see. Never a proof that the segment is not a field. */
    public class Unknown(reasons: Set<Uncertainty>) : FieldBinding {
        public val reasons: Set<Uncertainty> = reasons.toSet()

        override fun equals(other: Any?): Boolean = other is Unknown && reasons == other.reasons

        override fun hashCode(): Int = reasons.hashCode()

        override fun toString(): String = "Unknown$reasons"
    }

    /**
     * A proven absence: the value's type is known completely and has no field or attribute of that name. That type is a
     * record type of this file, a cursor row whose select list names every item, or an object type whose whole
     * supertype chain is known. Oracle rejects the reference (PLS-00302).
     */
    public data object NoSuchField : FieldBinding

    /**
     * Not a field, and no proof of a missing one: the node is not a segment written after a value (the first name of a
     * chain), or the segment is proven something else (a collection or object method, a name a collection type does not
     * have, a column of a table's or view's `%ROWTYPE`, a segment of a record whose select list repeats a name), or the
     * file was not analyzed.
     */
    public class Unavailable(public val reason: Unavailability) : FieldBinding {
        override fun equals(other: Any?): Boolean = other is Unavailable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unavailable($reason)"
    }
}

/**
 * A field of a record type, an attribute of an object type, or an item of a cursor's select list, [ordinal] zero-based
 * in written order (an attribute among its own type's attributes, an item among the select list's). Declared in this
 * file ([fileId] null), the position is the field name's, as [NameDeclaration] places a name; declared in another
 * project file [fileId], it is the start of the field as the project's declaration views give it
 * (`ProjectRecordFieldView.sourceRange`, `ProjectSelectItemView.sourceRange`). A select item is placed at its alias or
 * column name, one without a name at its start.
 */
@ZpaExperimentalApi
public class FieldDeclaration internal constructor(
    public val kind: FieldDeclarationKind,
    public val ordinal: Int,
    public val line: Int,
    public val column: Int,
    public val fileId: String? = null
) {
    override fun equals(other: Any?): Boolean = other is FieldDeclaration && kind == other.kind && ordinal == other.ordinal &&
        line == other.line && column == other.column && fileId == other.fileId

    override fun hashCode(): Int = (((kind.hashCode() * 31 + ordinal) * 31 + line) * 31 + column) * 31 + fileId.hashCode()

    override fun toString(): String = "$kind#$ordinal@" + (fileId?.let { "$it:" } ?: "") + "$line:$column"
}

/** A field of a record type declared in this file: its [name] as written, and the [declaration] [FieldBinding.Field] gives for it. */
@ZpaExperimentalApi
public class DeclaredField internal constructor(public val name: String, public val declaration: FieldDeclaration) {
    override fun toString(): String = "$name=$declaration"
}

/** What a [FieldDeclaration] is a member of. */
@ZpaExperimentalApi
public enum class FieldDeclarationKind {
    /** A field of a record type. */
    RECORD_FIELD,

    /** An attribute of an object type. */
    ATTRIBUTE,

    /**
     * An item of the select list of a cursor's query (or of the query of a cursor `FOR` loop): Oracle names the row's
     * field after the item's alias or column.
     */
    SELECT_ITEM
}
