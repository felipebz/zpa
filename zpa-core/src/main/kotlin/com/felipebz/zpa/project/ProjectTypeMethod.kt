//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

public enum class ProjectMethodKind {
    MEMBER,
    STATIC,
    CONSTRUCTOR,
    MAP,
    ORDER
}

/**
 * A method declared in an object type specification. [parameters] exclude an explicit `SELF` parameter, which is kept
 * apart in [selfParameter]; their ordinals count from 1 without it. [returnType] is null for a procedure and for a
 * constructor, which returns `SELF AS RESULT` ([returnsSelf]).
 */
public class ProjectTypeMethod(
    public val name: OracleIdentifier,
    public val methodKind: ProjectMethodKind,
    public val overriding: Boolean,
    public val final: Boolean,
    public val instantiable: Boolean,
    parameters: List<ProjectParameter>,
    public val selfParameter: ProjectParameter?,
    public val returnType: TypeRef?,
    public val returnsSelf: Boolean,
    public val sourceRange: SourceRange
) {
    public val parameters: List<ProjectParameter> = immutableList(parameters)

    public val isFunction: Boolean get() = returnType != null || returnsSelf

    init {
        require(!returnsSelf || (methodKind == ProjectMethodKind.CONSTRUCTOR && returnType == null))
    }

    /** Oracle overloads by parameter names and types; mode, defaults and the return type do not count. */
    public fun overloadKey(): List<Pair<OracleIdentifier, String>> = parameters.map { it.name to it.typeRef.overloadTypeKey() }

    /**
     * Whether this method, of a subtype, replaces [inherited]: the same parameter names and types, and both functions or
     * both procedures (a type may declare a function and a procedure of the same parameters).
     */
    public fun overrides(inherited: ProjectTypeMethod): Boolean = isFunction == inherited.isFunction && overloadKey() == inherited.overloadKey()

    override fun equals(other: Any?): Boolean = other is ProjectTypeMethod &&
        name == other.name && methodKind == other.methodKind && overriding == other.overriding && final == other.final &&
        instantiable == other.instantiable && parameters == other.parameters && selfParameter == other.selfParameter &&
        returnType == other.returnType && returnsSelf == other.returnsSelf && sourceRange == other.sourceRange

    override fun hashCode(): Int =
        listOf(name, methodKind, overriding, final, instantiable, parameters, selfParameter, returnType, returnsSelf, sourceRange).hashCode()

    override fun toString(): String =
        "ProjectTypeMethod($methodKind $name(${parameters.joinToString()})${returnType?.let { " RETURN $it" } ?: if (returnsSelf) " RETURN SELF AS RESULT" else ""})"
}
