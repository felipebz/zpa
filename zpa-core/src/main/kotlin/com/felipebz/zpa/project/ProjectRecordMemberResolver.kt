//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

/** Resolves only the identity of a RECORD field, or of an OBJECT attribute or method set, on an already identified project type. */
public class ProjectRecordMemberResolver(private val projectAnalysisContext: ProjectAnalysisContext? = null) {

    public fun resolve(
        declaration: ProjectTypeDeclaration,
        memberName: OracleIdentifier
    ): ProjectRecordMemberResolution = when (declaration) {
        is PackageTypeDeclaration -> {
            if (declaration.shape == ProjectTypeShape.COLLECTION) {
                collectionMember(declaration, memberName)
            } else if (declaration.shape != ProjectTypeShape.RECORD) {
                ProjectRecordMemberResolution.UnsupportedType(declaration)
            } else {
                found(declaration, declaration.recordFields, memberName) ?: ProjectRecordMemberResolution.NotFound(declaration)
            }
        }
        is StandaloneTypeDeclaration -> when (declaration.shape) {
            ProjectTypeShape.OBJECT -> member(declaration, memberName)
            ProjectTypeShape.COLLECTION -> collectionMember(declaration, memberName)
            else -> ProjectRecordMemberResolution.UnsupportedType(declaration)
        }
        else -> ProjectRecordMemberResolution.UnsupportedType(declaration)
    }

    /**
     * A collection has only its built-in methods as members (PLS-00302 otherwise, even for an attribute of the element
     * type). EXTEND and TRIM on an associative array are calls Oracle rejects (PLS-00306), not unknown members.
     */
    private fun collectionMember(declaration: ProjectTypeDeclaration, memberName: OracleIdentifier): ProjectRecordMemberResolution =
        if (memberName.lookupName in COLLECTION_METHODS) ProjectRecordMemberResolution.CollectionMethod(declaration, memberName)
        else ProjectRecordMemberResolution.NotFound(declaration)

    /**
     * An attribute or the methods of that name along the chain from [type]. Methods form one overload set: the type's
     * own first, then inherited ones that a nearer method of the same parameters does not override. Constructors are
     * not members of a value.
     */
    private fun member(type: StandaloneTypeDeclaration, memberName: OracleIdentifier): ProjectRecordMemberResolution {
        val visited = HashSet<StandaloneTypeDeclaration>()
        val methods = ArrayList<ProjectMethodCandidate>()
        var current = type
        var complete = true
        while (true) {
            if (!visited.add(current)) return methodsOr(type, methods, false) { ProjectRecordMemberResolution.Incomplete(type) }
            if (methods.isEmpty()) {
                found(current, current.attributes, memberName)?.let { found ->
                    // Statements are not ordered across files: the drop may precede or follow this declaration.
                    return if (isDropped(current, memberName)) ProjectRecordMemberResolution.Incomplete(type) else found
                }
            }
            addMethodsNotOverridden(current, memberName, methods)
            if (!current.attributesComplete || !current.methodsComplete || isAltered(current)) complete = false
            if (current.supertype == null) break
            current = supertypeOf(current) ?: return methodsOr(type, methods, false) { ProjectRecordMemberResolution.Incomplete(type) }
        }
        return methodsOr(type, methods, complete) {
            if (complete) ProjectRecordMemberResolution.NotFound(type) else ProjectRecordMemberResolution.Incomplete(type)
        }
    }

    private fun addMethodsNotOverridden(type: StandaloneTypeDeclaration, memberName: OracleIdentifier, methods: MutableList<ProjectMethodCandidate>) {
        val nearer = methods.toList()
        for (method in type.methods) {
            if (method.name != memberName || method.methodKind == ProjectMethodKind.CONSTRUCTOR) continue
            // A nearer type's method of the same kind and parameters overrides it.
            if (nearer.none { it.method.overrides(method) }) methods += ProjectMethodCandidate(type, method)
        }
    }

    private inline fun methodsOr(
        type: StandaloneTypeDeclaration,
        methods: List<ProjectMethodCandidate>,
        complete: Boolean,
        otherwise: () -> ProjectRecordMemberResolution
    ): ProjectRecordMemberResolution = if (methods.isEmpty()) otherwise() else ProjectRecordMemberResolution.Method(type, methods, complete)

    private fun found(declaration: ProjectTypeDeclaration, fields: List<ProjectRecordField>, memberName: OracleIdentifier): ProjectRecordMemberResolution? {
        val candidates = fields.filter { it.name == memberName }.deterministicallySorted()
        return when (candidates.size) {
            0 -> null
            1 -> ProjectRecordMemberResolution.Resolved(declaration, candidates.single())
            else -> ProjectRecordMemberResolution.Ambiguous(declaration, candidates)
        }
    }

    /** Every attribute of [type], inherited first and in order; null when a list of the chain is not fully known. */
    internal fun attributeChain(type: StandaloneTypeDeclaration): List<ProjectRecordField>? {
        val chain = ArrayList<StandaloneTypeDeclaration>()
        var current: StandaloneTypeDeclaration? = type
        while (current != null) {
            if (current in chain || !current.attributesComplete || isAttributesAltered(current)) return null
            chain += current
            current = current.takeIf { it.supertype != null }?.let { supertypeOf(it) ?: return null }
        }
        return chain.asReversed().flatMap { it.attributes }
    }

    /** Whether a type of the chain from [type] has conditional-compilation text Oracle may compile differently. */
    internal fun conditionalInChain(type: StandaloneTypeDeclaration): Boolean {
        val visited = HashSet<StandaloneTypeDeclaration>()
        var current: StandaloneTypeDeclaration? = type
        while (current != null && visited.add(current)) {
            if (current.conditional) return true
            current = current.takeIf { it.supertype != null }?.let { supertypeOf(it) ?: return true }
        }
        return false
    }

    internal fun methodsAltered(type: StandaloneTypeDeclaration): Boolean =
        (projectAnalysisContext?.state as? ProjectAnalysisContext.State.Prepared)?.result?.index?.alteredTypes?.methodsOf(type.name) ?: false

    private fun isAttributesAltered(type: StandaloneTypeDeclaration): Boolean =
        (projectAnalysisContext?.state as? ProjectAnalysisContext.State.Prepared)?.result?.index?.alteredTypes?.attributesOf(type.name) ?: false

    /** The one object type [type] is `UNDER`, looked up from [type]'s schema; null when not exactly one or the index is incomplete. */
    private fun supertypeOf(type: StandaloneTypeDeclaration): StandaloneTypeDeclaration? {
        val prepared = projectAnalysisContext?.state as? ProjectAnalysisContext.State.Prepared ?: return null
        if (prepared.result.failures.isNotEmpty()) return null
        return prepared.result.index.supertypeOccurrences(type).singleOrNull()?.declaration as? StandaloneTypeDeclaration
    }

    private fun isDropped(type: StandaloneTypeDeclaration, name: OracleIdentifier): Boolean {
        val altered = (projectAnalysisContext?.state as? ProjectAnalysisContext.State.Prepared)?.result?.index?.alteredTypes ?: return false
        return altered.dropped(type.name, name)
    }

    private fun isAltered(type: StandaloneTypeDeclaration): Boolean {
        val altered = (projectAnalysisContext?.state as? ProjectAnalysisContext.State.Prepared)?.result?.index?.alteredTypes ?: return false
        return altered.attributesOf(type.name) || altered.methodsOf(type.name)
    }
}

public sealed interface ProjectRecordMemberResolution {
    public val declaration: ProjectTypeDeclaration

    public data class Resolved(
        override val declaration: ProjectTypeDeclaration,
        val field: ProjectRecordField
    ) : ProjectRecordMemberResolution

    public data class NotFound(
        override val declaration: ProjectTypeDeclaration
    ) : ProjectRecordMemberResolution

    public class Ambiguous(
        override val declaration: ProjectTypeDeclaration,
        candidates: Collection<ProjectRecordField>
    ) : ProjectRecordMemberResolution {
        public val candidates: List<ProjectRecordField> = immutableList(candidates.deterministicallySorted())

        override fun equals(other: Any?): Boolean = other is Ambiguous &&
            declaration == other.declaration && candidates == other.candidates

        override fun hashCode(): Int = 31 * declaration.hashCode() + candidates.hashCode()

        override fun toString(): String = "Ambiguous($declaration, $candidates)"
    }

    /**
     * Methods of that name: the overload set, the type's own first, then inherited ones not overridden. Static methods
     * are kept with their kind. [complete] is false when a list of the chain is incomplete, altered or outside the project.
     */
    public class Method(
        override val declaration: ProjectTypeDeclaration,
        overloads: Collection<ProjectMethodCandidate>,
        public val complete: Boolean
    ) : ProjectRecordMemberResolution {
        public val overloads: List<ProjectMethodCandidate> = immutableList(overloads)

        override fun equals(other: Any?): Boolean = other is Method &&
            declaration == other.declaration && overloads == other.overloads && complete == other.complete

        override fun hashCode(): Int = 31 * (31 * declaration.hashCode() + overloads.hashCode()) + complete.hashCode()

        override fun toString(): String = "Method($declaration, $overloads, complete=$complete)"
    }

    /** A built-in method of a collection type (COUNT, DELETE, EXISTS, EXTEND, FIRST, LAST, LIMIT, NEXT, PRIOR, TRIM). */
    public data class CollectionMethod(
        override val declaration: ProjectTypeDeclaration,
        val name: OracleIdentifier
    ) : ProjectRecordMemberResolution

    /** Not found or not provable: the type's attribute chain is not fully known to the project. */
    public data class Incomplete(
        override val declaration: ProjectTypeDeclaration
    ) : ProjectRecordMemberResolution

    public data class UnsupportedType(
        override val declaration: ProjectTypeDeclaration
    ) : ProjectRecordMemberResolution
}

private val COLLECTION_METHODS = setOf("COUNT", "DELETE", "EXISTS", "EXTEND", "FIRST", "LAST", "LIMIT", "NEXT", "PRIOR", "TRIM")

/** A method of an overload set and the object type that declares it. */
public data class ProjectMethodCandidate(val declaringType: StandaloneTypeDeclaration, val method: ProjectTypeMethod)

private fun Collection<ProjectRecordField>.deterministicallySorted(): List<ProjectRecordField> = sortedWith(
    compareBy(
        { it.ordinal },
        { it.sourceRange.fileId.value },
        { it.sourceRange.startLine },
        { it.sourceRange.startColumn },
        { it.name.originalSpelling },
        { it.typeRef.structuralKey() }
    )
)
