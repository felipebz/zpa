//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.symbols.local

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.DatatypeFamilies
import com.felipebz.zpa.api.project.ObjectTypeRef
import com.felipebz.zpa.api.project.OverloadRank
import com.felipebz.zpa.api.project.ProjectBindingCompatibility.Outcome
import com.felipebz.zpa.api.project.ProjectBindingCompatibility.UnknownReason
import com.felipebz.zpa.api.project.ProjectCallNarrower
import com.felipebz.zpa.api.project.ProjectDatatypeFamily
import com.felipebz.zpa.project.*
import com.felipebz.zpa.project.ProjectCallCandidate.Applicability

/** The kind of method a method call is written in: with an instance (a member) or without (a static). */
internal enum class LocalMethodCaller { MEMBER, STATIC }

/** One actual bound to one formal of a local candidate, with the datatype comparison of the two. */
internal class LocalBindingCompatibility(
    /** One-based, in written order. */
    val argumentOrdinal: Int,
    /** One-based, in formal order. */
    val parameterOrdinal: Int,
    val outcome: Outcome,
    val actualFamily: ProjectDatatypeFamily?,
    val formalFamily: ProjectDatatypeFamily?,
    /** Why the outcome is unknown; null otherwise. */
    val reason: UnknownReason?,
    /** The formal's exact type, for Oracle's preference among compatible candidates; null when not known. */
    val formalRank: OverloadRank? = null,
    /** The formal's object type, the project's or the metadata's; its supertypes order the candidates. */
    val formalObjectType: ObjectTypeRef? = null,
    /** The formal's predefined type name as written (`VARCHAR2`, `CHAR`), when it is one no declaration takes. */
    val formalExactType: String? = null
) {
    override fun toString() = "$argumentOrdinal>$parameterOrdinal $outcome" + (reason?.let { " $it" } ?: "")
}

/** The structural and datatype evaluation of one entity of a local overload set. */
internal class LocalCallCandidate(
    /** The entity's representative, as in [LocalResolution.OverloadSet]. */
    val declaration: LocalDeclarationId,
    val applicability: Applicability,
    /** APPLICABLE only: one per actual, in written order. */
    val bindings: List<LocalBindingCompatibility>,
    /** APPLICABLE: the default-present formals bound to no actual; MISSING_REQUIRED: the formals missing. Ordinals. */
    val omitted: List<Int>,
    val missing: List<Int>,
    val rejectedArgumentOrdinal: Int?
) {
    /** Applicable, with no binding proven incompatible. */
    val retained: Boolean
        get() = applicability == Applicability.APPLICABLE && bindings.none { it.outcome == Outcome.INCOMPATIBLE }

    override fun toString() = "$declaration $applicability" + if (bindings.isEmpty()) "" else " $bindings"
}

/**
 * A call to a local overload set: every entity bound and narrowed as the project binds and narrows its candidates.
 * Narrowing removes candidates with a binding proven incompatible, and picks among candidates all proven compatible the
 * one Oracle prefers when the exact types decide it ([ProjectCallNarrower.select]), outside methods; source order never chooses.
 */
internal class LocalCallResolution(
    val status: Status,
    /** One per entity of the set, in the set's order; empty for [Status.INCOMPLETE] and [Status.INVALID_NOTATION]. */
    val candidates: List<LocalCallCandidate>,
    /** Present only for [Status.RESOLVED]. */
    val selected: LocalDeclarationId?
) {
    enum class Status {
        /**
         * Exactly one candidate is retained (it may still have unknown bindings), or several are, each proven to receive
         * the call, and Oracle's preference picks [selected].
         */
        RESOLVED,

        /**
         * Exactly one candidate is retained and it is a static method, called on the instance (named alone or through
         * `SELF` from a member method): Oracle selects it and rejects the call. A rejection, not an absence.
         */
        STATIC_ON_INSTANCE,

        /**
         * Exactly one candidate is retained and it is a member method, called from a static method, which has no
         * instance: Oracle reports wrong number or types of arguments. A rejection, not an absence.
         */
        MEMBER_FROM_STATIC,

        /** Several candidates are retained. */
        AMBIGUOUS,

        /** No candidate is structurally applicable. */
        NO_APPLICABLE_CANDIDATE,

        /** Some candidate is applicable, and every applicable one has a binding proven incompatible. */
        NO_COMPATIBLE_CANDIDATE,

        /** A positional actual follows a named one, or a label is repeated: no candidate is evaluated. */
        INVALID_NOTATION,

        /** The set was found through an incomplete region or a lookup gap: a hidden declaration may join it. */
        INCOMPLETE
    }

    override fun toString() = "$status" + (selected?.let { " $it" } ?: "") + " $candidates"

    companion object {
        val incomplete = LocalCallResolution(Status.INCOMPLETE, emptyList(), null)
    }
}

/**
 * Binds and narrows calls to local overload sets. The structural part is the project's own parameter-list binding,
 * over the parameters every form shows (a call specification's heading included; a wrapped unit is never a member of
 * a set, since it is reached only through the project);
 * a formal's evidence is its written type walked at its declaration site, an actual's the same evidence a forwarded
 * call gets, and the two are compared exactly as the project's narrowing compares them. A package subprogram defined in
 * its body has the defaults of its specification heading too: Oracle applies them to calls inside the body.
 */
internal class LocalOverloads(
    private val model: LocalSemanticModel,
    private val walk: LocalTypeWalk,
    private val shadowed: (QualifiedName, OracleIdentifier) -> Boolean,
    /** For a body definition whose specification heading is in another file, the heading's defaults by parameter. */
    private val specificationDefaults: (LocalDeclarationId) -> List<Boolean>? = { null }
) {
    fun resolve(
        entities: List<LocalDeclarationId>,
        kind: ProjectCallKind,
        arguments: ProjectCallArguments,
        actuals: List<LocalTypeEvidence>,
        /** The kind of method the call is named alone or through `SELF` from; null outside methods. */
        caller: LocalMethodCaller? = null
    ): LocalCallResolution {
        if (arguments.notation != ProjectCallArguments.Notation.VALID) {
            return LocalCallResolution(LocalCallResolution.Status.INVALID_NOTATION, emptyList(), null)
        }
        val actualEvidence = actuals.map { ProjectCallNarrower.actual(it.argumentType, shadowed) }
        val candidates = entities.map { candidate(model.declaration(it), kind, arguments, actualEvidence) }
        val retained = candidates.filter { it.retained }
        // Oracle's preference among candidates all proven to receive the call; methods keep their own outcomes.
        val preferred = if (caller == null) preferred(retained, actualEvidence) else null
        if (preferred != null) return LocalCallResolution(LocalCallResolution.Status.RESOLVED, candidates, preferred)
        val status = when {
            retained.size == 1 && caller == LocalMethodCaller.MEMBER && LocalTypeScope.isStatic(model.declaration(retained.single().declaration)) ->
                LocalCallResolution.Status.STATIC_ON_INSTANCE
            retained.size == 1 && caller == LocalMethodCaller.STATIC && LocalTypeScope.isInstanceMethod(model.declaration(retained.single().declaration)) ->
                LocalCallResolution.Status.MEMBER_FROM_STATIC
            retained.size == 1 -> LocalCallResolution.Status.RESOLVED
            retained.size > 1 -> LocalCallResolution.Status.AMBIGUOUS
            candidates.none { it.applicability == Applicability.APPLICABLE } -> LocalCallResolution.Status.NO_APPLICABLE_CANDIDATE
            else -> LocalCallResolution.Status.NO_COMPATIBLE_CANDIDATE
        }
        return LocalCallResolution(status, candidates, retained.singleOrNull()?.declaration?.takeIf { status == LocalCallResolution.Status.RESOLVED })
    }

    /** As the project's narrowing prefers ([ProjectCallNarrower.decide]), over the retained local candidates. */
    private fun preferred(retained: List<LocalCallCandidate>, actuals: List<ProjectCallNarrower.Evidence>): LocalDeclarationId? {
        val formals = { candidate: LocalCallCandidate ->
            candidate.bindings.map { ProjectCallNarrower.Evidence(it.formalFamily, it.reason, it.formalRank, objectType = it.formalObjectType, exactType = it.formalExactType) }
        }
        return ProjectCallNarrower.decide(retained, actuals, walk.objectTypes, formals) { candidate, index ->
            candidate.bindings[index].let { it.outcome to it.reason }
        }?.declaration
    }

    private fun candidate(
        declaration: LocalDeclaration,
        kind: ProjectCallKind,
        arguments: ProjectCallArguments,
        actuals: List<ProjectCallNarrower.Evidence>
    ): LocalCallCandidate {
        val subprogram = declaration.details as LocalSubprogram
        val declaredKind = if (declaration.kind == LocalDeclarationKind.FUNCTION) ProjectCallKind.FUNCTION else ProjectCallKind.PROCEDURE
        // A written SELF never binds to an actual (a label `self =>` is rejected): it is the method's instance.
        val parameters = if (subprogram.methodKind == null) subprogram.parameters else subprogram.parameters.filter { it.name != LocalResolver.SELF }
        val headingDefaults = headingDefaults(declaration, subprogram)
        val hasDefault: (LocalParameter) -> Boolean =
            if (headingDefaults == null) LocalParameter::hasDefault else { parameter -> parameter.hasDefault || headingDefaults.getOrElse(parameter.ordinal - 1) { false } }
        val bound = ParameterListBinding.bind(declaredKind, kind, parameters, LocalParameter::name, hasDefault, arguments)
        val bindings = if (bound.applicability != Applicability.APPLICABLE) emptyList() else actuals.mapIndexed { index, actual ->
            val parameter = parameters[bound.formalIndices[index]]
            val formal = formal(parameter.type, walk.written(parameter.type))
            ProjectCallNarrower.compare(actual, formal, walk.objectTypes) { outcome, reason ->
                LocalBindingCompatibility(index + 1, parameter.ordinal, outcome, actual.family, formal.family, reason, formal.rank, formal.objectType, formal.exactType)
            }
        }
        return LocalCallCandidate(
            declaration.id, bound.applicability, bindings, bound.omitted.map { it.ordinal }, bound.missing.map { it.ordinal },
            bound.rejectedArgumentOrdinal
        )
    }

    /** The defaults of the package specification heading [declaration] implements, by parameter ordinal; null for none. */
    private fun headingDefaults(declaration: LocalDeclaration, subprogram: LocalSubprogram): List<Boolean>? {
        if (subprogram.methodKind != null || subprogram.form != LocalSubprogramForm.BODY) return null
        subprogram.specificationCounterpart?.let { heading -> return (model.declaration(heading).details as LocalSubprogram).parameters.map { it.hasDefault } }
        return specificationDefaults(declaration.id)
    }

    /**
     * A formal's evidence: the family of its walked type, or inconclusive (the project's reasons for a formal). A formal
     * written as one unquoted predefined type name, which no declaration takes, also gives that name as its exact type.
     */
    private fun formal(use: LocalTypeUse?, type: LocalTypeEvidence): ProjectCallNarrower.Evidence {
        val evidence = ProjectCallNarrower.actual(type.argumentType, shadowed)
        if (evidence.family == null) {
            return ProjectCallNarrower.Evidence(
                null, if (type.argumentType.unclassified) UnknownReason.UNCLASSIFIED_TYPE else UnknownReason.FORMAL_INCONCLUSIVE
            )
        }
        val written = (use?.typeRef as? NamedTypeRef)?.name?.segments?.singleOrNull()
            ?.takeIf { !it.quoted && type.terminal == LocalTypeEvidence.Terminal.BUILT_IN && type.followed.isEmpty() }
        val exact = written?.lookupName?.takeIf { DatatypeFamilies.ofTypeName(it) != null } ?: return evidence
        return ProjectCallNarrower.Evidence(
            evidence.family, evidence.reason, evidence.rank, evidence.compositeKind, evidence.declaredType, evidence.objectType,
            evidence.predefinedJsonAlternative, exact
        )
    }
}
