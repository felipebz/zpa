//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

import com.felipebz.zpa.api.project.OverloadRank

public enum class TypeAnchor {
    TYPE,
    ROWTYPE
}

/** Unresolved, AST-free type syntax retained for a later semantic resolution phase. */
public sealed interface TypeRef {
    public val sourceRange: SourceRange
    public val name: QualifiedName

    public fun structuralKey(): String
}

public class NamedTypeRef private constructor(
    override val name: QualifiedName,
    override val sourceRange: SourceRange,
    internal val headerTypeIdentity: String?,
    private val syntax: WrittenTypeSyntax?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) : TypeRef {
    public constructor(name: QualifiedName, sourceRange: SourceRange) : this(name, sourceRange, null, null, Unit)

    /** Derived from the name when the type is written as a plain name. */
    internal val writtenSyntax: WrittenTypeSyntax get() = syntax ?: WrittenTypeSyntax.of(name)

    public companion object {
        internal fun withHeaderTypeIdentity(
            name: QualifiedName,
            sourceRange: SourceRange,
            headerTypeIdentity: String,
            syntax: WrittenTypeSyntax? = null
        ): NamedTypeRef = NamedTypeRef(name, sourceRange, headerTypeIdentity, syntax, Unit)
    }

    override fun structuralKey(): String = "named:" + name.lookupKey()

    // Heading-only syntax is not part of the TypeRef value projection. Keeping it out of
    // equality also preserves the existing AST/project declaration value semantics.
    override fun equals(other: Any?): Boolean =
        other is NamedTypeRef && name == other.name && sourceRange == other.sourceRange

    override fun hashCode(): Int = 31 * name.hashCode() + sourceRange.hashCode()

    override fun toString(): String = "NamedTypeRef(name=$name, sourceRange=$sourceRange)"

    public operator fun component1(): QualifiedName = name

    public operator fun component2(): SourceRange = sourceRange

    public fun copy(
        name: QualifiedName = this.name,
        sourceRange: SourceRange = this.sourceRange
    ): NamedTypeRef = NamedTypeRef(
        name,
        sourceRange,
        if (name == this.name) headerTypeIdentity else null,
        if (name == this.name) syntax else null,
        Unit
    )
}

/**
 * A `%TYPE` / `%ROWTYPE` anchor. [name] is the anchored object (the segments before any `@`); [link] is the database
 * link of a remote anchor (`t.c@link%TYPE`), null for a local one. The source range covers the whole datatype.
 */
public data class AnchoredTypeRef(
    override val name: QualifiedName,
    val anchor: TypeAnchor,
    override val sourceRange: SourceRange,
    val link: QualifiedName? = null
) : TypeRef {
    override fun structuralKey(): String = "anchored:${name.lookupKey()}${link?.let { "@" + it.lookupKey() } ?: ""}:$anchor"
}

/** An Oracle REF datatype whose target object type remains unresolved. */
public data class RefTypeRef(
    override val name: QualifiedName,
    override val sourceRange: SourceRange
) : TypeRef {
    override fun structuralKey(): String = "ref:${name.lookupKey()}"
}

/**
 * Identity of a formal's type for overloading: the type name, with the variant a written TIMESTAMP or INTERVAL names
 * (WITH TIME ZONE, WITH LOCAL TIME ZONE, DAY TO SECOND, YEAR TO MONTH). Oracle tells those variants apart: a subtype's
 * `m(p timestamp with time zone)` overloads, and does not override, an inherited `m(p timestamp)`.
 */
internal fun TypeRef.overloadTypeKey(): String {
    val variant = (this as? NamedTypeRef)?.takeIf { it.name.segments.singleOrNull()?.lookupName.let { n -> n == "TIMESTAMP" || n == "INTERVAL" } }
        ?.let { OverloadRank.of(it.name, it.headerTypeIdentity) }
    return structuralKey() + (variant?.let { ":$it" } ?: "")
}

/**
 * Identity used when correlating subprogram headings. This separate key retains the complete
 * normalized datatype token sequence without changing project type lookup semantics.
 */
internal fun TypeRef.headerIdentityKey(): String = when (this) {
    is NamedTypeRef -> headerTypeIdentity ?: structuralKey()
    else -> structuralKey()
}
