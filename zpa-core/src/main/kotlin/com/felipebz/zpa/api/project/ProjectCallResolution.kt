//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.immutableList
import java.util.*
import com.felipebz.zpa.project.ProjectCallResolution as InternalCallResolution
import com.felipebz.zpa.project.ProjectCallUncertainty as InternalCallUncertainty

/**
 * Structural call resolution: discovery (as [ProjectCallCandidates]) plus kind and actual-to-formal association for
 * every candidate. Datatypes, actual expressions, lexical scope and the catalog are never consulted; equal-arity
 * overloads that differ only by datatype stay [Status.AMBIGUOUS]. [selected] is present only for [Status.RESOLVED],
 * and it is the very object found in [candidates]. All collections are runtime-unmodifiable.
 */
@ZpaExperimentalApi
public class ProjectCallResolution private constructor(
    public val status: Status,
    public val target: ProjectCallTarget,
    public val kind: ProjectCallKind,
    public val arguments: ProjectCallArguments,
    candidates: List<ProjectCallCandidate>,
    uncertainties: Collection<ProjectCallUncertainty>,
    packageSpecifications: List<ProjectDeclarationView>,
    private val selectedCandidate: ProjectCallCandidate?,
    failures: List<ProjectPreparationFailure>,
    synonyms: List<ProjectExternalSynonym> = emptyList(),
    synonymTarget: ProjectQualifiedName? = null
) {
    /**
     * In precedence order: INVALID_NOTATION, NOT_PREPARED, INCOMPLETE_INDEX, AMBIGUOUS_TARGET, PARTIAL_DECLARATIONS,
     * SYNONYM_TARGET_NOT_IN_PROJECT, UNKNOWN_PACKAGE, NOT_FOUND_IN_PROJECT, WRONG_KIND, then NO_APPLICABLE_CANDIDATE /
     * RESOLVED / AMBIGUOUS.
     */
    public enum class Status {
        RESOLVED, AMBIGUOUS, NO_APPLICABLE_CANDIDATE, WRONG_KIND, NOT_FOUND_IN_PROJECT,
        UNKNOWN_PACKAGE, AMBIGUOUS_TARGET, PARTIAL_DECLARATIONS, INCOMPLETE_INDEX,
        INVALID_NOTATION, NOT_PREPARED,

        /** As [ProjectCallCandidates.Status.SYNONYM_TARGET_NOT_IN_PROJECT]. */
        SYNONYM_TARGET_NOT_IN_PROJECT
    }

    /** As [ProjectCallCandidates.synonyms]. */
    public val synonyms: List<ProjectExternalSynonym> = immutableList(synonyms)

    /** As [ProjectCallCandidates.synonymTarget]. */
    public val synonymTarget: Optional<ProjectQualifiedName> = Optional.ofNullable(synonymTarget)

    /** Every discovered public candidate with its evaluation, in discovery order; never ranked. */
    public val candidates: List<ProjectCallCandidate> = immutableList(candidates)

    /** As in [ProjectCallCandidates.uncertainties]. */
    public val uncertainties: Set<ProjectCallUncertainty> =
        Collections.unmodifiableSet(EnumSet.noneOf(ProjectCallUncertainty::class.java).apply { addAll(uncertainties) })

    public val packageSpecifications: List<ProjectDeclarationView> = immutableList(packageSpecifications)

    /** Nonempty exactly for [Status.INCOMPLETE_INDEX]. */
    public val failures: List<ProjectPreparationFailure> = immutableList(failures)

    /** Present only for [Status.RESOLVED]. */
    public val selected: Optional<ProjectCallCandidate> get() = Optional.ofNullable(selectedCandidate)

    init {
        require(this.failures.isEmpty() != (status == Status.INCOMPLETE_INDEX)) {
            "Failures are present exactly for INCOMPLETE_INDEX"
        }
        require((selectedCandidate != null) == (status == Status.RESOLVED)) { "A candidate is selected exactly for RESOLVED" }
        require(selectedCandidate == null ||
            (this.candidates.any { it === selectedCandidate } && selectedCandidate.applicability == ProjectCallCandidate.Applicability.APPLICABLE)) {
            "The selected candidate is an APPLICABLE member of the candidates"
        }
        require((status == Status.INVALID_NOTATION) == (arguments.notation != ProjectCallArguments.Notation.VALID)) {
            "INVALID_NOTATION exactly for an invalid request notation"
        }
        require((status != Status.NOT_PREPARED && status != Status.INVALID_NOTATION) ||
            (this.candidates.isEmpty() && this.uncertainties.isEmpty() && this.packageSpecifications.isEmpty())) {
            "NOT_PREPARED and INVALID_NOTATION results are empty"
        }
        require(status != Status.SYNONYM_TARGET_NOT_IN_PROJECT || (this.synonyms.isNotEmpty() && this.candidates.isEmpty())) {
            "SYNONYM_TARGET_NOT_IN_PROJECT names its synonyms and has no candidate"
        }
    }

    internal companion object {
        /**
         * Projects the binder's result. Candidate declarations become one batch of snapshot views; each internal
         * candidate maps onto the view at the same position, and the selection onto the projected candidate at the
         * position of the internal selection. [failures] is the snapshot's projection of the binder's failures.
         */
        @JvmSynthetic
        fun of(
            result: InternalCallResolution,
            target: ProjectCallTarget,
            kind: ProjectCallKind,
            arguments: ProjectCallArguments,
            scope: ProjectSnapshotScope,
            failures: List<ProjectPreparationFailure>,
            reading: SynonymReading? = null
        ): ProjectCallResolution {
            val views = ProjectSnapshotDeclarations.views(scope, result.candidates.map { it.declaration })
            val candidates = result.candidates.mapIndexed { index, candidate ->
                ProjectCallCandidate.of(candidate, views[index] as ProjectSubprogramView, arguments)
            }
            val selectedIndex = result.candidates.indexOfFirst { it === result.selected }
            val status = when (result.status) {
                InternalCallResolution.Status.RESOLVED -> Status.RESOLVED
                InternalCallResolution.Status.AMBIGUOUS -> Status.AMBIGUOUS
                InternalCallResolution.Status.NO_APPLICABLE_CANDIDATE -> Status.NO_APPLICABLE_CANDIDATE
                InternalCallResolution.Status.WRONG_KIND -> Status.WRONG_KIND
                InternalCallResolution.Status.NOT_FOUND_IN_PROJECT -> Status.NOT_FOUND_IN_PROJECT
                InternalCallResolution.Status.UNKNOWN_PACKAGE -> Status.UNKNOWN_PACKAGE
                InternalCallResolution.Status.AMBIGUOUS_TARGET -> Status.AMBIGUOUS_TARGET
                InternalCallResolution.Status.PARTIAL_DECLARATIONS -> Status.PARTIAL_DECLARATIONS
                InternalCallResolution.Status.INCOMPLETE_INDEX -> Status.INCOMPLETE_INDEX
                InternalCallResolution.Status.INVALID_NOTATION -> Status.INVALID_NOTATION
                InternalCallResolution.Status.NOT_PREPARED -> Status.NOT_PREPARED
            }
            val outside = reading != null && (status == Status.NOT_FOUND_IN_PROJECT || status == Status.UNKNOWN_PACKAGE)
            return ProjectCallResolution(
                if (outside) Status.SYNONYM_TARGET_NOT_IN_PROJECT else status,
                target,
                kind,
                arguments,
                candidates,
                result.uncertainties.map {
                    when (it) {
                        InternalCallUncertainty.NAMESPACE_COMPETITION -> ProjectCallUncertainty.NAMESPACE_COMPETITION
                        InternalCallUncertainty.DUPLICATE_SPECIFICATION -> ProjectCallUncertainty.DUPLICATE_SPECIFICATION
                        InternalCallUncertainty.PARTIAL_DECLARATIONS -> ProjectCallUncertainty.PARTIAL_DECLARATIONS
                    }
                },
                if (outside) emptyList() else ProjectSnapshotDeclarations.views(scope, result.packageSpecifications),
                candidates.getOrNull(selectedIndex),
                // INVALID_NOTATION is decided before the project is consulted and carries no failures.
                if (result.failures.isEmpty()) emptyList() else failures,
                reading?.synonyms.orEmpty(),
                reading?.target
            )
        }

        /** A target whose synonyms end outside the project before any lookup: at a database link or a cycle. */
        @JvmSynthetic
        fun outsideProject(target: ProjectCallTarget, kind: ProjectCallKind, arguments: ProjectCallArguments, reading: SynonymReading) =
            ProjectCallResolution(
                Status.SYNONYM_TARGET_NOT_IN_PROJECT, target, kind, arguments, emptyList(), emptyList(), emptyList(), null, emptyList(),
                reading.synonyms, reading.target
            )
    }
}
