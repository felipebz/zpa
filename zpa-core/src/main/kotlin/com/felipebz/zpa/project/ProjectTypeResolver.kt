//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

/**
 * Resolves only named references against the frozen project declaration index. This result
 * intentionally remains in the project model and is not adapted to PlSqlDatatype yet.
 */
public class ProjectTypeResolver(
    private val projectAnalysisContext: ProjectAnalysisContext
) {
    public fun resolve(
        reference: NamedTypeRef,
        lookupContext: ProjectTypeLookupContext = ProjectTypeLookupContext()
    ): ProjectTypeResolution = when (val state = projectAnalysisContext.state) {
        ProjectAnalysisContext.State.NotPrepared -> ProjectTypeResolution.NotPrepared(reference)
        is ProjectAnalysisContext.State.Prepared -> {
            val candidates = ProjectTypeNameLookup.typeOccurrences(state.result.index, reference.name, lookupContext.packageOwner)
                .map { it.declaration as ProjectTypeDeclaration }
            if (state.result.failures.isNotEmpty()) {
                ProjectTypeResolution.IncompleteIndex(reference, candidates, state.result.failures)
            } else {
                when (candidates.size) {
                    0 -> ProjectTypeResolution.NotFoundInProject(reference)
                    1 -> ProjectTypeResolution.Resolved(reference, candidates.single())
                    else -> ProjectTypeResolution.Ambiguous(reference, candidates)
                }
            }
        }
    }

}

/** Name/context rules shared by the reference-based resolver and the public name-based query. */
internal object ProjectTypeNameLookup {
    /** One-segment names use only the explicit package context; qualified names use their own prefix. */
    fun owner(name: QualifiedName, packageOwner: QualifiedName?): QualifiedName? =
        if (name.segments.size == 1) {
            packageOwner
        } else {
            name.segments.dropLast(1).takeIf { it.isNotEmpty() }?.let(::QualifiedName)
        }

    /**
     * The type occurrences [name] denotes: the package's own types first; a one-segment name inside a package reaches
     * schema types only when the project holds one specification of the package and its member names are complete
     * without that name. Declarations of a package body are not consulted.
     */
    fun typeOccurrences(index: ProjectSymbolIndex, name: QualifiedName, packageOwner: QualifiedName?): List<IndexedDeclaration> {
        if (isPseudoType(name)) return emptyList()
        val owner = owner(name, packageOwner)
        return index.findTypeOccurrences(owner, name.last).ifEmpty {
            if (name.segments.size == 1 && owner != null && packageDoesNotDeclare(index, owner, name.last)) {
                index.findTypeOccurrences(null, name.last)
            } else {
                emptyList()
            }
        }
    }

    /**
     * `TABLE` and `COLUMNS` unquoted are the pseudo-types of a polymorphic table function. Both are reserved in PL/SQL
     * (PLS-00103 as a type name, PLS-00765 elsewhere), so they never name a schema type; a quoted `"TABLE"` can.
     */
    private fun isPseudoType(name: QualifiedName): Boolean =
        name.segments.size == 1 && !name.last.quoted && name.last.lookupName in PSEUDO_TYPES

    private val PSEUDO_TYPES = setOf("TABLE", "COLUMNS")

    // NOT_DECLARED means the specification has no member of that name at all, so the reference position is irrelevant.
    private fun packageDoesNotDeclare(index: ProjectSymbolIndex, owner: QualifiedName, name: OracleIdentifier): Boolean {
        val specification = index.findOccurrences(owner).singleOrNull {
            (it.declaration as? PackageDeclaration)?.role == DeclarationRole.SPECIFICATION
        } ?: return false
        return PackageMemberNames.at(index, specification, name, null).status == MemberNameStatus.NOT_DECLARED
    }
}

/** Context that can be derived from the current AST without guessing database namespaces. */
public data class ProjectTypeLookupContext(
    val packageOwner: QualifiedName? = null
)

public sealed interface ProjectTypeResolution {
    public val reference: NamedTypeRef

    public data class Resolved(
        override val reference: NamedTypeRef,
        val declaration: ProjectTypeDeclaration
    ) : ProjectTypeResolution

    public class Ambiguous(
        override val reference: NamedTypeRef,
        candidates: Collection<ProjectTypeDeclaration>
    ) : ProjectTypeResolution {
        public val candidates: List<ProjectTypeDeclaration> = immutableList(candidates)

        init {
            require(candidates.size > 1) { "Ambiguous resolution requires multiple candidates" }
        }

        override fun equals(other: Any?): Boolean = other is Ambiguous &&
            reference == other.reference && candidates == other.candidates

        override fun hashCode(): Int = 31 * reference.hashCode() + candidates.hashCode()

        override fun toString(): String = "Ambiguous($reference, $candidates)"
    }

    public data class NotFoundInProject(
        override val reference: NamedTypeRef
    ) : ProjectTypeResolution

    public class IncompleteIndex(
        override val reference: NamedTypeRef,
        knownCandidates: Collection<ProjectTypeDeclaration>,
        failures: Collection<ProjectIndexPreparationFailure>
    ) : ProjectTypeResolution {
        public val knownCandidates: List<ProjectTypeDeclaration> = immutableList(knownCandidates)
        public val failures: List<ProjectIndexPreparationFailure> = immutableList(failures)

        init {
            require(failures.isNotEmpty()) { "An incomplete result requires preparation failures" }
        }

        override fun equals(other: Any?): Boolean = other is IncompleteIndex &&
            reference == other.reference && knownCandidates == other.knownCandidates && failures == other.failures

        override fun hashCode(): Int = 31 * (31 * reference.hashCode() + knownCandidates.hashCode()) + failures.hashCode()

        override fun toString(): String = "IncompleteIndex($reference, $knownCandidates, $failures)"
    }

    public data class NotPrepared(
        override val reference: NamedTypeRef
    ) : ProjectTypeResolution
}
