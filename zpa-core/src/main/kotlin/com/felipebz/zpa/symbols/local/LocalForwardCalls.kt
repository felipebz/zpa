//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.symbols.local

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.*
import com.felipebz.zpa.api.semantics.ColumnBinding
import com.felipebz.zpa.api.semantics.PlSqlNameReason
import com.felipebz.zpa.metadata.FormsBuiltIns
import com.felipebz.zpa.metadata.FormsHostVariables
import com.felipebz.zpa.metadata.FormsMetadata
import com.felipebz.zpa.project.OracleIdentifier
import com.felipebz.zpa.project.QualifiedName
import com.felipebz.zpa.project.SourceRange
import com.felipebz.zpa.project.immutableList
import com.felipebz.zpa.symbols.local.LocalReferenceContext as Ctx

/** One written actual with its datatype evidence. */
internal class LocalActualEvidence(val actual: LocalActual, val evidence: LocalTypeEvidence) {
    override fun toString() = "$actual: $evidence"
}

internal enum class LocalCallOutcome {
    /** The first segment is proven absent: the project resolved and narrowed the call. */
    PROJECT,

    /**
     * The first segment is declared locally (a callee, or a capture of the qualifier): the project is not consulted.
     * A local callee's resolution is in [LocalCallAnalysis.local].
     */
    LOCAL_CAPTURE,

    /** The first segment's outcome is incomplete: a region or a lookup gap may hide a local declaration. */
    INCOMPLETE,

    /** The first segment's outcome, or the call's form, is not modeled. */
    UNSUPPORTED,

    /** In SQL, a relation of the statement takes the first segment: `alias.column.method(x)`, or `alias.m(x)` with no function `alias.m` in the project. */
    SQL_RELATION,

    /**
     * In SQL, `alias.m(x)` where the project has a function of that name: Oracle calls the object's method when the
     * relation is an object table, and the package's function otherwise. The relation's kind is not known here.
     */
    SQL_RELATION_OR_PROJECT,

    /**
     * In SQL, the name binds functions of the file that are not stored (declared in a subprogram or block, or private to
     * a package body): Oracle rejects the statement (PLS-00231).
     */
    NOT_CALLABLE_IN_SQL
}

/**
 * A call from local code: its written target, the first segment's outcome, the evidence of each actual, the
 * project's typed resolution when the call was forwarded, and the local resolution when the callee is a local
 * overload set.
 */
internal class LocalCallAnalysis(
    val reference: LocalReference,
    val target: QualifiedName,
    val kind: ProjectCallKind,
    val firstSegment: LocalResolution,
    val outcome: LocalCallOutcome,
    /** Empty when the call form is not modeled. */
    actuals: List<LocalActualEvidence>,
    /** Present only for [LocalCallOutcome.PROJECT]. */
    val typed: ProjectTypedCallResolution?,
    /**
     * Present when the whole name resolves to a local overload set of subprograms (not object type methods), or to one
     * provisionally ([LocalCallResolution.Status.INCOMPLETE]).
     */
    val local: LocalCallResolution?,
    /**
     * Present when the call binds the methods of an object type the project holds, through a value, `SELF` or the type
     * name; for a local method set only when the file's set is incomplete and the project's is complete.
     */
    val method: ProjectMethodCallResolution? = null
) {
    val actuals: List<LocalActualEvidence> = immutableList(actuals)

    override fun toString() = "$kind $target: $outcome ($firstSegment) $actuals" + (local?.let { " -> $it" } ?: "")
}

/**
 * Forwards calls whose callee is not local to the Project System: [ProjectSnapshot.resolveCall] on the written target,
 * then [ProjectSnapshot.narrowCall] with one piece of local evidence per written actual. Only a first segment proven
 * absent reaches the project (by the file alone, or with the project's coverage of a package body's specification in
 * another file), and a member of that specification, named through its package; any other outcome keeps the call local,
 * and the outcome says why.
 */
internal class LocalForwardCalls(
    private val model: LocalSemanticModel,
    private val references: List<LocalReference>,
    calls: List<LocalCall>,
    private val snapshot: ProjectSnapshot,
    /** The run's external metadata and compilation schema. */
    private val external: ProjectExternalContext = ProjectExternalContext.none(),
    /** The references' outcomes; by default the resolver's, refined with the project's specification coverage. */
    private val outcomes: LocalReferenceOutcomes = LocalReferenceOutcomes(model, LocalSpecificationCoverage.of(model, snapshot)),
    /** The Oracle Forms metadata of the scan, which types host variables; null without one. */
    private val forms: FormsMetadata? = null,
    /** The file's tree, where the select items of its cursors type their rows' fields, and its names of static SQL their columns. */
    private val root: AstNode? = null
) {
    private val walk = LocalTypeWalk(model, snapshot, external, outcomes, root = root).also { walk ->
        walk.sqlExpressionType = { expression, region -> evidence(LocalCallCollector.expression(expression), region, sql = true) }
    }
    private val overloads = LocalOverloads(model, walk, ProjectCallNarrower.shadowCheck(snapshot), outcomes::specificationDefaults)
    private val callsByPosition = calls.associateBy { it.line to it.column }
    private val namesByPosition = references.filter { it.context != Ctx.TYPE && it.context != Ctx.ANCHOR_TYPE && it.context != Ctx.ANCHOR_ROWTYPE }
        .groupBy { it.range.startLine to it.range.startColumn }

    private val analyses = HashMap<LocalReference, LocalCallAnalysis?>()

    /** The typed resolution of a call by what it depends on: spelled target, kind, notation, compilation schema and argument types. */
    private data class TypedCallKey(
        val target: List<String>,
        val kind: ProjectCallKind,
        val labels: List<String?>,
        val schema: String?,
        val argumentTypes: List<ProjectArgumentTypeKey>
    )

    private val typedCalls = HashMap<TypedCallKey, ProjectTypedCallResolution>()

    /** Every call of the file, in reference order. */
    fun analyze(): List<LocalCallAnalysis> = references.mapNotNull(::callOf)

    /**
     * The types of the actuals of each call whose name no reference starts at, a method called after another call or
     * an element (`f(…).m(…)`), by the position of that name; each actual's evidence is read from the innermost region
     * holding the call.
     */
    fun itemActualTypes(): Map<Pair<Int, Int>, List<ProjectArgumentType>> =
        callsByPosition.filter { (position, call) -> call.actuals != null && position !in namesByPosition }.mapValues { (position, call) ->
            val region = LocalReferenceCollector.innermostRegion(model, SourceRange(model.fileId, position.first, position.second, position.first, position.second))
            call.actuals!!.map { evidence(it, region).argumentType }
        }

    /** The analysis of [reference] when it is a call, computed once: an actual may be the result of another call. */
    private fun callOf(reference: LocalReference): LocalCallAnalysis? {
        if (reference in analyses) return analyses[reference]
        analyses[reference] = null // a call never contains itself; this only stops a malformed tree
        return kindOf(reference)?.let { analyze(reference, it) }.also { analyses[reference] = it }
    }

    private fun kindOf(reference: LocalReference): ProjectCallKind? {
        if (reference.segments.any { it.isAttribute }) return null
        return when (reference.lastSegmentContext) {
            Ctx.CALL_STATEMENT -> ProjectCallKind.PROCEDURE
            Ctx.CALL_EXPRESSION -> ProjectCallKind.FUNCTION
            // A SQL built-in takes an unqualified name written with arguments, whatever the file declares.
            Ctx.SQL_CALL -> if (reference.segments.isEmpty() && SqlBuiltinFunctions.mayTake(reference.name)) null else ProjectCallKind.FUNCTION
            // A name without parentheses: a call of a local function, of a project function when the project shows a
            // function and no value of that name, or of a method of a value of a project object type.
            Ctx.VALUE -> if (localCallee(reference) != null || reference.segments.isNotEmpty() &&
                (LocalReferenceOutcomes.isAbsent(outcomes.first(reference)) && isProjectFunction(target(reference), reference.region) || namesMethod(reference))
            ) ProjectCallKind.FUNCTION else null
            // Every SQL value position, the `VALUES` of a single-table `INSERT` included.
            Ctx.SQL_VALUE, Ctx.INSERT_VALUE -> if (sqlFunctionWithoutParentheses(reference)) ProjectCallKind.FUNCTION else null
            else -> null
        }
    }

    /**
     * A name of SQL written without parentheses that Oracle reads as a call of a project function: no source of the
     * statement takes it (or only a column of a source whose columns are not known may take it, and the call is then
     * undecided), a SQL built-in does not take it, and the project shows a function and no value of that name.
     */
    private fun sqlFunctionWithoutParentheses(reference: LocalReference): Boolean {
        if (reference.segments.isEmpty() && (reference.name.lookupName in SqlBuiltinFunctions.PARAMETERLESS || SqlBuiltinFunctions.mayTake(reference.name))) return false
        val first = covered(outcomes.first(reference))
        val absent = first == LocalResolution.ProvenAbsent ||
            first is LocalResolution.Incomplete && onlyColumnGap(first) && first.provisional == LocalResolution.ProvenAbsent
        return absent && isProjectFunction(target(reference), reference.region)
    }

    /**
     * The local overload set the whole name resolves to, with whether it was found through complete regions only.
     * Methods qualify only inside a type body, named alone (`m(…)`) or through `SELF` (`self.m(…)`); constructors never
     * do. Methods reached through a value or a type name are not resolved here.
     */
    private fun localCallee(reference: LocalReference): Pair<LocalResolution.OverloadSet, Boolean>? {
        val steps = outcomes.steps(reference)
        if (steps.size != reference.segments.size + 1) return null
        val set = when (val last = provisional(steps.last())) {
            is LocalResolution.OverloadSet -> last
            is LocalResolution.SqlBuiltinOrLocal -> LocalResolution.OverloadSet(last.declarations).takeIf { set ->
                set.declarations.all { model.declaration(it).kind == LocalDeclarationKind.FUNCTION }
            }
            else -> null
        } ?: return null
        val methods = set.declarations.map { (model.declaration(it).details as LocalSubprogram).methodKind }
        val complete = steps.none { it is LocalResolution.Incomplete }
        if (methods.none { it != null }) return set to complete
        if (methods.any { it == null || it == LocalMethodKind.CONSTRUCTOR } || !inTypeBody(steps)) return null
        val body = LocalResolver.chain(model, reference.region).firstOrNull { it.kind == LocalRegionKind.TYPE_BODY } ?: return null
        return LocalResolution.OverloadSet(LocalTypeScope.withoutOverridden(model, body, set.declarations)) to complete
    }

    /** For a method set (named alone or through `SELF`), the kind of method the call is written in. */
    private fun caller(reference: LocalReference, set: LocalResolution.OverloadSet): LocalMethodCaller? {
        if ((model.declaration(set.declarations.first()).details as LocalSubprogram).methodKind == null) return null
        val method = LocalTypeScope.method(model, LocalResolver.chain(model, reference.region)) ?: return null
        return if (method.isStatic) LocalMethodCaller.STATIC else LocalMethodCaller.MEMBER
    }

    private fun provisional(outcome: LocalResolution) = when (outcome) {
        is LocalResolution.Incomplete -> outcome.provisional
        is LocalResolution.SpecificationCovered -> outcome.outcome
        else -> outcome
    }

    /** A method named alone, or through the implicit `SELF` or a written `SELF` parameter, inside a type body. */
    private fun inTypeBody(steps: List<LocalResolution>): Boolean = when (steps.size) {
        1 -> true // a method set named alone is found only from the type scope of a type body
        2 -> when (val first = provisional(steps.first())) {
            is LocalResolution.ImplicitSelf -> true
            is LocalResolution.Bound -> model.declaration(first.declaration).let { it.kind == LocalDeclarationKind.PARAMETER && it.name == LocalResolver.SELF }
            else -> false
        }
        else -> false
    }

    private fun ProjectCallKind.internal() = when (this) {
        ProjectCallKind.PROCEDURE -> com.felipebz.zpa.project.ProjectCallKind.PROCEDURE
        ProjectCallKind.FUNCTION -> com.felipebz.zpa.project.ProjectCallKind.FUNCTION
    }

    private fun target(reference: LocalReference) = QualifiedName(listOf(reference.name) + reference.segments.map { it.name })

    /** A member of the enclosing package's specification in another file, named as the project knows it. */
    private fun memberTarget(reference: LocalReference): QualifiedName? = walk.specificationMember(target(reference).segments, reference.region)

    /** Whether the project shows a function or procedure named [name]. */
    private fun isProjectCallable(name: QualifiedName, region: LocalRegionId): Boolean {
        val candidates = view(region).findCallCandidates(ProjectCallTarget.written(ProjectQualifiedName.wrap(name)))
        return candidates.status == ProjectCallCandidates.Status.FOUND && candidates.candidates.isNotEmpty()
    }

    private fun view(region: LocalRegionId) = snapshot.preferring(walk.compilationSchema(region), external.metadata)

    /**
     * Whether the project knows [name] as a function and not as a package value: a certain candidate search with a
     * function candidate, and no package value of that name.
     */
    private fun isProjectFunction(name: QualifiedName, region: LocalRegionId): Boolean {
        val written = ProjectQualifiedName.wrap(name)
        val view = view(region)
        val candidates = view.findCallCandidates(ProjectCallTarget.written(written))
        if (candidates.status != ProjectCallCandidates.Status.FOUND || candidates.uncertainties.isNotEmpty() ||
            candidates.candidates.none { it is ProjectFunctionView }
        ) return false
        val value = view.resolvePackageValue(written, walk.packageOwner(region))
        return value.status == ProjectValueResolution.Status.NOT_FOUND_IN_PROJECT && value.candidates.none { it is ProjectPackageValueView }
    }

    private fun analyze(reference: LocalReference, kind: ProjectCallKind): LocalCallAnalysis {
        val first = outcomes.first(reference)
        val call = callsByPosition[reference.range.startLine to reference.range.startColumn]
        val (outcome, viaSpecification) =
            if (reference.lastSegmentContext in SQL_CONTEXTS) sqlDecision(reference, first, call)
            else plsqlDecision(reference, first, call)
        val target = (if (viaSpecification) memberTarget(reference) else null) ?: target(reference)
        val actuals = call?.actuals?.map { LocalActualEvidence(it, evidence(it, reference.region, reference.lastSegmentContext == Ctx.SQL_CALL)) }.orEmpty()
        val notation = ProjectCallArguments.of(actuals.map { actual ->
            actual.actual.label?.let { ProjectCallArgument.named(ProjectIdentifier.fromSource(it.originalSpelling)) } ?: ProjectCallArgument.positional()
        })
        val typed by lazy {
            val schema = walk.compilationSchema(reference.region)
            val key = TypedCallKey(
                target.segments.map { it.originalSpelling }, kind, actuals.map { it.actual.label?.originalSpelling },
                schema?.originalSpelling, actuals.map { it.evidence.argumentType.valueKey() }
            )
            typedCalls.getOrPut(key) {
                val structural = snapshot.preferring(schema, external.metadata)
                    .resolveCall(ProjectCallTarget.written(ProjectQualifiedName.wrap(target)), kind, notation)
                snapshot.narrowCall(structural, actuals.map { it.evidence.argumentType }, external.metadata, schema)
            }
        }
        if (outcome != LocalCallOutcome.PROJECT) {
            val local = if (call != null && call.actuals == null) null else localCallee(reference)?.let { (set, complete) ->
                val resolution = overloads.resolve(set.declarations, kind.internal(), notation.internal, actuals.map { it.evidence }, caller(reference, set))
                if (complete) resolution else LocalCallResolution.incomplete(resolution.candidates)
            }
            // Undecided only because a column may take the name: the project's call, for when the statement's columns
            // prove that none does.
            val undecided = if (local == null && outcome == LocalCallOutcome.INCOMPLETE && reference.lastSegmentContext == Ctx.SQL_VALUE) typed else null
            return LocalCallAnalysis(reference, target, kind, first, outcome, actuals, undecided, local, method(reference, first, kind, actuals, notation, local))
        }
        // A name the project resolves to no subprogram: a method through the type name or a package value.
        val method = if (typed.structural.status in NO_SUBPROGRAM) method(reference, first, kind, actuals, notation, null) else null
        return LocalCallAnalysis(reference, target, kind, first, outcome, actuals, typed, null, method)
    }

    /**
     * The binding of a method call written in PL/SQL to the methods of an object type the project holds, when the name
     * gives its receiver ([receiver]); null for any other call, and for a receiver of a type the project does not hold.
     * The [local] method set of a type body holds the methods the file declares: the project's binding replaces it only
     * when the project's set is complete and the file's is incomplete or lacks methods of it, those of a supertype in
     * another file.
     */
    private fun method(
        reference: LocalReference,
        first: LocalResolution,
        kind: ProjectCallKind,
        actuals: List<LocalActualEvidence>,
        notation: ProjectCallArguments,
        local: LocalCallResolution?
    ): ProjectMethodCallResolution? {
        if (reference.lastSegmentContext in SQL_CONTEXTS) return null
        val (receiver, evidence) = receiver(reference, first) ?: return null
        val name = reference.segments.lastOrNull()?.name ?: reference.name
        val binding = walk.methodCall(evidence, name, receiver, kind.internal(), notation.internal, actuals.map { it.evidence.argumentType }, reference.region)
        if (local == null || binding == null) return binding
        val missing = local.status == LocalCallResolution.Status.INCOMPLETE ||
            binding.receiver == ProjectMethodCallResolution.Receiver.SELF && local.candidates.size < binding.candidates.size
        return binding.takeIf { it.isComplete && missing }
    }

    /**
     * How the name of a call gives its receiver, with the evidence of the receiver's declared type: `self.m` in a
     * member method of a type body is through `SELF`, which binds the methods of the type and of its supertypes; `m`
     * written alone is `ALONE`, which binds the body's own type's methods only; `t.m` and `s.t.m` naming a type the
     * project holds are through the type name; and `v.….m` is through the value a local, a parameter, a package value
     * or `SELF` gives, members along the way followed. Null for any other name, or when a static method is the caller
     * of `m`.
     */
    private fun receiver(reference: LocalReference, first: LocalResolution): Pair<ProjectMethodCallResolution.Receiver, LocalTypeEvidence>? {
        val region = reference.region
        val members = reference.segments.dropLast(1).map { it.name }
        val decided = covered(first)
        val self = decided is LocalResolution.ImplicitSelf ||
            decided is LocalResolution.Bound && model.declaration(decided.declaration).let { it.kind == LocalDeclarationKind.PARAMETER && it.name == LocalResolver.SELF }
        return when {
            reference.segments.isEmpty() || self && members.isEmpty() -> {
                if (LocalTypeScope.method(model, LocalResolver.chain(model, region))?.isStatic != false) return null
                if (reference.segments.isEmpty() && !isMethodSet(provisional(first)) && !LocalReferenceOutcomes.isSpecificationMember(first)) return null
                val receiver = if (reference.segments.isEmpty()) ProjectMethodCallResolution.Receiver.ALONE else ProjectMethodCallResolution.Receiver.SELF
                walk.enclosingType(region)?.let { receiver to it }
            }
            self -> walk.enclosingType(region)?.let { ProjectMethodCallResolution.Receiver.VALUE to walk.members(it, members, region) }
            decided is LocalResolution.Bound || decided is LocalResolution.Field ->
                ProjectMethodCallResolution.Receiver.VALUE to walk.members(walk.outcome(decided), members, region)
            LocalReferenceOutcomes.isAbsent(first) -> {
                val owner = QualifiedName(listOf(reference.name) + members)
                walk.schemaTypeValue(owner, region)?.takeIf { members.size <= 1 }?.let { ProjectMethodCallResolution.Receiver.TYPE_NAME to it }
                    ?: (ProjectMethodCallResolution.Receiver.VALUE to walk.projectChain(owner, region))
            }
            else -> null
        }
    }

    /** A qualified name without parentheses whose last segment is a method of the receiver the rest of the name gives. */
    private fun namesMethod(reference: LocalReference): Boolean {
        val (_, evidence) = receiver(reference, outcomes.first(reference)) ?: return false
        return walk.isProjectMethod(evidence, reference.segments.last().name)
    }

    private fun isMethodSet(outcome: LocalResolution) =
        outcome is LocalResolution.OverloadSet && outcome.declarations.all { (model.declaration(it).details as LocalSubprogram).methodKind != null }

    /** The outcome of a call written in PL/SQL, and whether it names a member of the specification in another file. */
    private fun plsqlDecision(reference: LocalReference, first: LocalResolution, call: LocalCall?): Pair<LocalCallOutcome, Boolean> {
        val member = LocalReferenceOutcomes.isSpecificationMember(first)
        val outcome = when {
            // A member of an object type's specification has no package target: a method set this analysis does not bind.
            member && memberTarget(reference) == null -> LocalCallOutcome.UNSUPPORTED
            LocalReferenceOutcomes.isAbsent(first) || member -> if (call == null || call.actuals != null) LocalCallOutcome.PROJECT else LocalCallOutcome.UNSUPPORTED
            first is LocalResolution.Incomplete -> LocalCallOutcome.INCOMPLETE
            first is LocalResolution.Unsupported -> LocalCallOutcome.UNSUPPORTED
            else -> LocalCallOutcome.LOCAL_CAPTURE
        }
        return outcome to member
    }

    /** As [plsqlDecision], for a call written in SQL; see [sqlOutcome]. */
    private fun sqlDecision(reference: LocalReference, first: LocalResolution, call: LocalCall?): Pair<LocalCallOutcome, Boolean> {
        if (specificationUndecided(first)) return LocalCallOutcome.INCOMPLETE to false
        val viaSpecification = LocalReferenceOutcomes.isSpecificationMember(first) || sqlSpecificationMember(first) || publicInOtherSpecification(first)
        val outcome = sqlOutcome(reference, first, viaSpecification).let {
            // Without parentheses a column may take the name: a source whose columns are not known leaves it undecided.
            if (reference.lastSegmentContext == Ctx.SQL_VALUE && covered(first) is LocalResolution.Incomplete) LocalCallOutcome.INCOMPLETE else it
        }
        val missingActuals = reference.lastSegmentContext == Ctx.SQL_CALL && call?.actuals == null
        return (if (outcome == LocalCallOutcome.PROJECT && missingActuals) LocalCallOutcome.UNSUPPORTED else outcome) to viaSpecification
    }

    /**
     * The outcome of a call written in SQL. A column never takes the first segment of a call: a column's method is
     * written after the relation's alias. A relation of the statement takes it before a member and a method
     * (`alias.column.method(x)`). `alias.m(x)` is the method of an object table's rows, else a function of the package
     * of that name: without such a function in the project the relation takes it, with one the kind of the relation
     * decides.
     */
    private fun sqlOutcome(reference: LocalReference, first: LocalResolution, member: Boolean): LocalCallOutcome {
        if (member) return if (memberTarget(reference) == null) LocalCallOutcome.UNSUPPORTED else LocalCallOutcome.PROJECT
        return when (val decided = covered(first)) {
            LocalResolution.ProvenAbsent -> LocalCallOutcome.PROJECT
            LocalResolution.SqlRelation ->
                if (reference.segments.size == 1 && isProjectCallable(target(reference), reference.region)) LocalCallOutcome.SQL_RELATION_OR_PROJECT
                else LocalCallOutcome.SQL_RELATION
            is LocalResolution.LocalFunctionInSql -> LocalCallOutcome.NOT_CALLABLE_IN_SQL
            is LocalResolution.Incomplete ->
                if (onlyColumnGap(decided) && decided.provisional == LocalResolution.ProvenAbsent) LocalCallOutcome.PROJECT else LocalCallOutcome.INCOMPLETE
            is LocalResolution.Unsupported -> LocalCallOutcome.UNSUPPORTED
            else -> LocalCallOutcome.LOCAL_CAPTURE
        }
    }

    /**
     * Functions of a package body whose specification is in another file: callable in SQL when the specification
     * declares them, as a call of that specification's function.
     */
    private fun bodyFunctions(first: LocalResolution): List<LocalDeclarationId>? =
        (covered(first) as? LocalResolution.LocalFunctionInSql)?.declarations?.takeIf { declarations ->
            declarations.all { id ->
                val region = model.region(model.declaration(id).region)
                region.kind == LocalRegionKind.PACKAGE_BODY && LocalTypeScope.unitOf(model, region.id)?.counterpart == null
            }
        }

    private fun publicInOtherSpecification(first: LocalResolution) = bodyFunctions(first)?.all { outcomes.declaredBySpecification(it) == true } == true

    private fun specificationUndecided(first: LocalResolution) = bodyFunctions(first)?.any { outcomes.declaredBySpecification(it) == null } == true

    /** An unqualified SQL call whose only reading besides a column is a member of the specification in another file. */
    private fun sqlSpecificationMember(first: LocalResolution): Boolean =
        (covered(first) as? LocalResolution.Incomplete)?.let { onlyColumnGap(it) && it.provisional == LocalResolution.SpecificationMember } == true

    private fun onlyColumnGap(outcome: LocalResolution.Incomplete) =
        outcome.regionReasons.isEmpty() && outcome.lookupReasons == setOf(LocalLookupGap.SQL_COLUMN_UNKNOWN)

    private fun covered(outcome: LocalResolution) = (outcome as? LocalResolution.SpecificationCovered)?.outcome ?: outcome

    /**
     * A name `v.m1.m2…` written without parentheses whose first segment is a local value and whose members the
     * resolver leaves to typing: the members are walked from the value's type ([LocalTypeWalk.memberPath]). COUNT of a
     * collection the resolver reached is a PLS_INTEGER, as there. Null for any other shape.
     */
    private fun memberPath(reference: LocalReference, steps: List<LocalResolution>, actual: LocalActual): LocalTypeEvidence? {
        if (reference.segments.isEmpty() || reference.segments.any { it.isAttribute } || steps.size < 2) return null
        if (actual.isCall) {
            if ((steps[1] as? LocalResolution.Unsupported)?.construct != LocalUnsupportedConstruct.MEMBER_NEEDS_TYPING) return null
            // `v.m(…)`: an element of the member when it is a collection indexed once, else the result of the method.
            val call = callsByPosition[actual.nameLine to actual.nameColumn]?.actuals ?: return null
            val first = steps.first().let { (it as? LocalResolution.SpecificationCovered)?.outcome ?: it } as? LocalResolution.Bound ?: return null
            val owner = walk.memberPath(walk.outcome(first), reference.segments.dropLast(1).map { it.name }, reference.region)
            val path = walk.member(owner, reference.segments.last().name, reference.region)
            if (walk.isCollection(path) && call.size == 1) return walk.element(path, reference.region)
            return walk.methodResult(owner, reference.segments.last().name, arguments(call.map { it.label }), call.map { evidence(it, reference.region).argumentType }, reference.region)
        }
        // COUNT of a local collection, which the resolver already found to be a collection method.
        if (steps.size == reference.segments.size + 1 && steps.last() is LocalResolution.CollectionMethod && reference.segments.last().name.lookupName == "COUNT") {
            return LocalTypeEvidence(ProjectArgumentType.builtIn("PLS_INTEGER"), LocalTypeEvidence.Terminal.BUILT_IN, emptyList(), null)
        }
        if ((steps[1] as? LocalResolution.Unsupported)?.construct != LocalUnsupportedConstruct.MEMBER_NEEDS_TYPING) return null
        val first = steps.first().let { (it as? LocalResolution.SpecificationCovered)?.outcome ?: it } as? LocalResolution.Bound ?: return null
        return walk.memberPath(walk.outcome(first), reference.segments.map { it.name }, reference.region)
    }

    /**
     * Evidence of one actual: a literal as Oracle types it; a name, an element or a call's result through the resolver,
     * the type walk and, for a project callee, the call's own resolution. In SQL a PLS_INTEGER value, or a function or
     * operator result STANDARD gives as one, is a NUMBER: SQL has no PLS_INTEGER, and Oracle binds it to a NUMBER formal.
     */
    private fun evidence(actual: LocalActual, region: LocalRegionId, sql: Boolean = false): LocalTypeEvidence {
        val written = walk.withRecordFields(writtenEvidence(actual, region, sql))
        if (!sql || written.argumentType.familyOrNull != ProjectDatatypeFamily.NUMERIC || written.argumentType.rank != OverloadRank.PLS_INTEGER) return written
        return builtIn("NUMBER")
    }

    private fun writtenEvidence(actual: LocalActual, region: LocalRegionId, sql: Boolean): LocalTypeEvidence {
        actual.form?.let { return form(it, region, sql) }
        if (!actual.isName) return LocalTypeEvidence.literal(actual.literal?.let { if (sql) inSql(it) else it }).takeIf { actual.literal != null }
            ?: LocalTypeEvidence.unknown("expression not modeled")
        val reference = namesByPosition[actual.nameLine to actual.nameColumn]?.singleOrNull()
            ?: return LocalTypeEvidence.unknown("name not collected")
        if (reference.segments.any { it.isAttribute }) return LocalTypeEvidence.unknown("attribute")
        val column = sqlColumn(reference, actual)
        if (column is ColumnBinding.Column || column is ColumnBinding.QueryColumn) return walk.sqlColumnType(column, reference.region)
        if (column is ColumnBinding.PlSqlName && column.reason == PlSqlNameReason.BUILT_IN_FUNCTION &&
            reference.segments.isEmpty() && !reference.name.quoted
        ) BUILT_IN_VALUES[reference.name.lookupName]?.let { return builtIn(it) }
        if (sql && actual.isCall && reference.context == Ctx.SQL_CALL && reference.segments.isEmpty() &&
            SqlBuiltinFunctions.mayTake(reference.name)
        ) standardFunction(reference, actual, sql)?.let { return it }
        return resolvedEvidence(reference, actual, sql, column is ColumnBinding.PlSqlName)
    }

    private fun resolvedEvidence(
        reference: LocalReference,
        actual: LocalActual,
        sql: Boolean,
        noColumn: Boolean
    ): LocalTypeEvidence {
        val steps = outcomes.steps(reference)
        val first = steps.first()
        if (LocalReferenceOutcomes.isSpecificationMember(first)) {
            callOf(reference)?.let { return walk.projectResult(it.typed, reference.region) }
            return memberTarget(reference)?.let { walk.projectValue(it, reference.region) } ?: LocalTypeEvidence.unknown("no package")
        }
        if (LocalReferenceOutcomes.isAbsent(first)) return absentName(reference, actual, sql)
        memberPath(reference, steps, actual)?.let { return it }
        if (steps.size != reference.segments.size + 1) return LocalTypeEvidence.unknown("stopped at ${steps.last()}")
        // `pkg.member` through the package's own name, the member in the specification in another file.
        if (LocalReferenceOutcomes.isSpecificationMember(steps.last())) {
            callOf(reference)?.let { return walk.projectResult(it.typed, reference.region) }
            return walk.projectValue(target(reference), reference.region)
        }
        callOf(reference)?.local?.let { local ->
            return local.selected?.let(walk::result) ?: LocalTypeEvidence.unknown("the local call is ${local.status}")
        }
        val last = decidedLocal(reference, steps.last(), noColumn)
        if (!actual.isCall) return walk.outcome(last)
        val arguments = callsByPosition[actual.nameLine to actual.nameColumn]?.actuals?.size ?: 0
        val element = walk.call(last, arguments)
        // `v(i)` of a value of a project collection type: its element.
        if (element.terminal == LocalTypeEvidence.Terminal.UNKNOWN && last is LocalResolution.Bound && arguments == 1) {
            return walk.element(walk.outcome(last), reference.region)
        }
        return element
    }

    /** A name of static SQL: what it reads (the column the statement's sources give it, else the PL/SQL name); null elsewhere. */
    private fun sqlColumn(reference: LocalReference, actual: LocalActual): ColumnBinding? =
        if (reference.sql == null || actual.isCall) null else sqlNames[reference.range.startLine to reference.range.startColumn]?.let(walk::sqlColumn)

    /**
     * The last outcome of a name, a decision made with the project's specification coverage being still the body's
     * (its declaration is local). When no source of the statement has the column ([noColumn], or over DUAL alone,
     * where no column but DUMMY exists) the local declaration takes a name of SQL, as nameBinding decides.
     */
    private fun decidedLocal(reference: LocalReference, outcome: LocalResolution, noColumn: Boolean): LocalResolution {
        val decided = (outcome as? LocalResolution.SpecificationCovered)?.outcome ?: outcome
        val local = decided is LocalResolution.SqlColumnOrLocal && reference.segments.isEmpty() &&
            (noColumn || reference.sql?.excludesColumn(reference.name) == true)
        return if (local) LocalResolution.Bound(decided.declaration) else decided
    }

    /** Evidence of a name or call whose first segment no local declaration takes. */
    private fun absentName(reference: LocalReference, actual: LocalActual, sql: Boolean): LocalTypeEvidence {
        builtInValue(reference, actual)?.let { return it }
        standardFunction(reference, actual, sql)?.let { return it }
        callOf(reference)?.let { call ->
            val result = walk.projectResult(call.typed, reference.region)
            if (result.terminal == LocalTypeEvidence.Terminal.UNKNOWN) {
                call.method?.let { walk.methodCallResult(it, reference.region) }?.let { return it }
                projectCollectionElement(reference, actual)?.let { return it }
                formsBuiltIn(reference, actual)?.let { return it }
                // An object type's constructor, user-defined or the default one: nothing local takes the name.
                if (actual.isCall) {
                    walk.constructorResult(target(reference), reference.region)?.let { return it }
                    walk.externalTypeCall(target(reference), reference.region)?.let { return it }
                }
                externalSubprogram(reference, actual, sql)?.let { return it }
            }
            return result
        }
        projectCollectionElement(reference, actual)?.let { return it }
        formsBuiltIn(reference, actual)?.let { return it }
        // A constructor or a static method of an object type of the metadata.
        if (actual.isCall) walk.externalTypeCall(target(reference), reference.region)?.let { return it }
        externalSubprogram(reference, actual, sql)?.let { return it }
        if (!actual.isCall) bareConstructor(reference, sql)?.let { return it }
        // A one-segment name could be a parameterless function or a built-in: only a qualified one names a value.
        return if (reference.segments.isEmpty() || actual.isCall) LocalTypeEvidence.unknown("not a local name")
        else walk.projectValue(target(reference), reference.region)
    }

    /**
     * A name written without parentheses in PL/SQL that nothing local takes and that names an object type declaring a
     * constructor without parameters: Oracle calls that constructor. A qualified name a package value takes is the value's.
     */
    private fun bareConstructor(reference: LocalReference, sql: Boolean): LocalTypeEvidence? {
        if (sql || reference.context != Ctx.VALUE) return null
        val name = target(reference)
        if (reference.segments.isNotEmpty() && walk.packageValueTakes(name.segments, reference.region) == true) return null
        return walk.bareConstructorResult(name, reference.region)
    }

    private fun projectCollectionElement(reference: LocalReference, actual: LocalActual): LocalTypeEvidence? {
        if (!actual.isCall) return null
        val actuals = callsByPosition[actual.nameLine to actual.nameColumn]?.actuals ?: return null
        if (actuals.size != 1 || actuals.single().label != null) return null
        val value = walk.projectChain(target(reference), reference.region)
        return if (walk.isCollection(value)) walk.element(value, reference.region) else null
    }

    /**
     * The result of a call of a subprogram only the external metadata has, written with or without parentheses (then
     * with no actual); null when the metadata decides no result.
     */
    private fun externalSubprogram(reference: LocalReference, actual: LocalActual, sql: Boolean): LocalTypeEvidence? {
        val actuals = if (actual.isCall) callsByPosition[actual.nameLine to actual.nameColumn]?.actuals ?: return null else emptyList()
        return walk.externalSubprogramCall(
            target(reference), actuals.map { evidence(it, reference.region, sql).argumentType }, arguments(actuals.map { it.label }), reference.region
        )
    }

    /**
     * Evidence of an actual written as a condition, a concatenation, a `TREAT`, members after an element, a method
     * called on a constructor, an element or a `TREAT`, an element of a call's result, a signed number or a cursor
     * attribute.
     */
    private fun form(form: LocalActualForm, region: LocalRegionId, sql: Boolean): LocalTypeEvidence = when (form) {
        LocalActualForm.Predicate -> builtIn("BOOLEAN")
        is LocalActualForm.Concatenation -> concatenation(form.operands.map { evidence(it, region, sql) })
        is LocalActualForm.Treat -> treat(form.type, region)
        is LocalActualForm.Members -> walk.memberPath(evidence(form.base, region), form.members, region)
        is LocalActualForm.Method -> {
            val owner = walk.memberPath(evidence(form.base, region), form.members, region)
            walk.methodResult(owner, form.method, arguments(form.actuals.map { it.label }), form.actuals.map { evidence(it, region).argumentType }, region)
        }
        // Typed only through the call's result: the RETURN type of the function it binds, as for any call actual.
        is LocalActualForm.Element -> (1..form.indexes).fold(evidence(form.base, region)) { current, _ -> walk.element(current, region) }
        is LocalActualForm.Signed -> signed(evidence(form.operand, region, sql))
        // Oracle rejects an attribute of anything but a cursor (PLS-00324), and no declaration takes an attribute's name.
        is LocalActualForm.CursorAttribute -> builtIn(if (form.rowCount) "NUMBER" else "BOOLEAN")
        is LocalActualForm.HostVariable -> forms?.let { FormsHostVariables.type(it, form.reference) }?.let(::builtIn)
            ?: LocalTypeEvidence.unknown("a host variable the Forms metadata does not type")
        is LocalActualForm.Constructor -> walk.constructorResult(form.type, region) ?: walk.externalTypeCall(form.type, region)
            ?: LocalTypeEvidence.unknown("not an object type the project describes")
        LocalActualForm.JsonConstructor -> walk.jsonConstructorResult(region) ?: builtIn("JSON")
        is LocalActualForm.Arithmetic -> typed(StandardFunctions.arithmetic(form.operands.map { evidence(it, region, sql).argumentType }, form.operators), "an operation")
        is LocalActualForm.Case -> typed(StandardFunctions.common(form.results.map { evidence(it, region, sql).argumentType }, sql), "a CASE")
        is LocalActualForm.Cast -> when {
            DatatypeFamilies.ofTypeName(form.type) != null -> builtIn(form.type)
            // A CAST to an object type, of the project or of the metadata, builds a value of that type.
            else -> form.name?.let { walk.castType(it, region) } ?: LocalTypeEvidence.unknown("a CAST to a type that is not predefined")
        }
        // The time zone's name and abbreviation are character values; every other field is a number.
        is LocalActualForm.Extract -> builtIn(if (form.field == "TIMEZONE_REGION" || form.field == "TIMEZONE_ABBR") "VARCHAR2" else "NUMBER")
        is LocalActualForm.Trim -> typed(StandardFunctions.result("TRIM", listOf(evidence(form.source, region, sql).argumentType)), "a TRIM")
        is LocalActualForm.Conversion -> typed(StandardFunctions.result(form.function, listOf(evidence(form.source, region, sql).argumentType)), form.function)
        is LocalActualForm.Aggregate -> aggregate(form, region, sql)
        is LocalActualForm.ScalarQuery -> walk.scalarQueryType(form.query, region)
    }

    private fun aggregate(form: LocalActualForm.Aggregate, region: LocalRegionId, sql: Boolean): LocalTypeEvidence {
        if (!sql) return form.fallback?.let { evidence(it, region) } ?: LocalTypeEvidence.unknown("a SQL aggregate")
        if (form.function == "COUNT" || form.function in LocalActualForm.Aggregate.RANKING) return builtIn("NUMBER")
        val operand = form.operand?.let { evidence(it, region, sql = true) }
            ?: return LocalTypeEvidence.unknown("an aggregate without an operand")
        if (form.function == "MIN" || form.function == "MAX") return operand
        val type = operand.argumentType
        return when {
            type.kind == ProjectArgumentType.Kind.NULL_LITERAL || type.familyOrNull == ProjectDatatypeFamily.CHARACTER -> builtIn("NUMBER")
            type.familyOrNull == ProjectDatatypeFamily.NUMERIC -> when (type.rank) {
                OverloadRank.NUMBER, OverloadRank.PLS_INTEGER -> builtIn("NUMBER")
                OverloadRank.BINARY_FLOAT -> builtIn("BINARY_FLOAT")
                OverloadRank.BINARY_DOUBLE -> builtIn("BINARY_DOUBLE")
                else -> LocalTypeEvidence.unknown("a numeric aggregate of unknown rank")
            }
            else -> LocalTypeEvidence.unknown("an aggregate of no numeric type")
        }
    }

    /**
     * `-x` or `+x` has the type of a numeric `x`, its exact type included: Oracle prefers PLS_INTEGER for `-1` and for
     * `-n` of a PLS_INTEGER, NUMBER for `-1.5`. Any other operand is not typed.
     */
    private fun signed(operand: LocalTypeEvidence): LocalTypeEvidence =
        if (operand.argumentType.familyOrNull != ProjectDatatypeFamily.NUMERIC) LocalTypeEvidence.unknown("a signed operand that is not a number")
        else LocalTypeEvidence(operand.argumentType, operand.terminal, emptyList(), null, operand.description)

    /** The notation of a call's actuals, positional or named by [labels]. */
    private fun arguments(labels: List<OracleIdentifier?>) = ProjectCallArguments.of(labels.map { label ->
        label?.let { ProjectCallArgument.named(ProjectIdentifier.fromSource(it.originalSpelling)) } ?: ProjectCallArgument.positional()
    }).internal

    /**
     * The type of `a || b`: VARCHAR2 when every operand is a character value, a number, a date or a time,
     * or NULL; CLOB when some operand is a CLOB and the others are character values or NULL. Anything else (an operand
     * of no type, a BLOB, a RAW, an interval) is not typed.
     */
    private fun concatenation(operands: List<LocalTypeEvidence>): LocalTypeEvidence {
        val families = operands.map { if (it.argumentType.kind == ProjectArgumentType.Kind.NULL_LITERAL) null else it.argumentType.familyOrNull ?: return LocalTypeEvidence.unknown("an operand of no type") }
        val known = families.filterNotNull()
        return when {
            known.all { it in VARCHAR2_OPERANDS } -> builtIn("VARCHAR2")
            ProjectDatatypeFamily.CLOB in known && known.all { it == ProjectDatatypeFamily.CLOB || it == ProjectDatatypeFamily.CHARACTER } -> builtIn("CLOB")
            else -> LocalTypeEvidence.unknown("a concatenation of ${known.distinct()}")
        }
    }

    /**
     * `TREAT(x AS t)` is a value of `t`, whatever `x` is (NULL when `x` is not one). Typed only for a qualified name the
     * project describes as a type created with CREATE TYPE: a local or package declaration never takes such a name.
     */
    private fun treat(type: QualifiedName, region: LocalRegionId): LocalTypeEvidence {
        if (type.segments.size < 2) return LocalTypeEvidence.unknown("a TREAT type that a local declaration may take")
        return walk.schemaTypeValue(type, region) ?: LocalTypeEvidence.unknown("a TREAT type the project does not describe")
    }

    /**
     * A built-in function written without parentheses in PL/SQL, when no local or package declaration takes the name. A
     * schema-level function of the same name never does: STANDARD's is called (and SYSDATE and USER cannot even be
     * created unquoted).
     */
    private fun builtInValue(reference: LocalReference, actual: LocalActual): LocalTypeEvidence? {
        // In SQL a column may take the name.
        if (reference.segments.isNotEmpty() || actual.isCall || reference.name.quoted || reference.context != Ctx.VALUE) return null
        return BUILT_IN_VALUES[reference.name.lookupName]?.let(::builtIn)
    }

    /**
     * A call of a function of STANDARD when no local declaration takes the name: STANDARD's, before any schema-level
     * function of that name. Its result type follows from the types of its positional actuals ([StandardFunctions]).
     */
    private fun standardFunction(reference: LocalReference, actual: LocalActual, sql: Boolean): LocalTypeEvidence? {
        if (!actual.isCall || reference.segments.isNotEmpty() || reference.name.quoted || !StandardFunctions.covers(reference.name.lookupName)) return null
        if (reference.name.lookupName == "DECODE" && reference.sql == null) return null
        val actuals = callsByPosition[actual.nameLine to actual.nameColumn]?.actuals?.takeIf { it.all { a -> a.label == null } }
            ?: return LocalTypeEvidence.unknown("a call of named actuals")
        val evidence = actuals.map { evidence(it, reference.region, sql) }
        // CARDINALITY takes a nested table only; a VARRAY or an associative array is rejected (PLS-00306).
        if (reference.name.lookupName == "CARDINALITY" && evidence.singleOrNull()?.let {
            it.argumentType.familyOrNull != null && !walk.isNestedTable(it)
        } == true) {
            return LocalTypeEvidence.unknown("CARDINALITY of a value that is not a nested table")
        }
        val result = StandardFunctions.result(reference.name.lookupName, evidence.map { it.argumentType }, sql)
        return typed(result, "${reference.name.lookupName} of these actuals")
    }

    /**
     * A call of an Oracle Forms built-in in PL/SQL, when the scan has Forms metadata and no declaration of the file or of
     * the project takes the name, as for the functions of STANDARD: its documented result type ([FormsBuiltIns]).
     */
    private fun formsBuiltIn(reference: LocalReference, actual: LocalActual): LocalTypeEvidence? {
        if (forms == null || reference.segments.isNotEmpty() || reference.sql != null) return null
        val type = FormsBuiltIns.result(reference.name, actual.isCall) ?: return null
        return if (walk.noProjectSubprogram(target(reference), reference.region)) builtIn(type) else null
    }

    private fun typed(typeName: String?, what: String) = typeName?.let(::builtIn) ?: LocalTypeEvidence.unknown("$what of no modeled type")

    /** In SQL an integer literal is a NUMBER, whatever its size: Oracle prefers a NUMBER formal for it there. */
    private fun inSql(literal: LocalLiteral) = if (literal == LocalLiteral.INTEGER || literal == LocalLiteral.LARGE_INTEGER) LocalLiteral.NUMBER else literal

    /** The names of the file's static SQL, by the position where each starts (the outermost node there). */
    private val sqlNames: Map<Pair<Int, Int>, AstNode> by lazy(LazyThreadSafetyMode.NONE) {
        val names = HashMap<Pair<Int, Int>, AstNode>()
        root?.getDescendants(PlSqlGrammar.MEMBER_EXPRESSION, PlSqlGrammar.VARIABLE_NAME)?.forEach { node ->
            if (node.type === PlSqlGrammar.VARIABLE_NAME && node.parent.type === PlSqlGrammar.MEMBER_EXPRESSION) return@forEach
            names.putIfAbsent(node.token.line to node.token.column, node)
        }
        names
    }

    private fun builtIn(typeName: String) = LocalTypeEvidence(ProjectArgumentType.builtIn(typeName), LocalTypeEvidence.Terminal.BUILT_IN, emptyList(), null)

    private companion object {
        /** The positions of a call written in SQL, with arguments or without parentheses. */
        val SQL_CONTEXTS = setOf(Ctx.SQL_CALL, Ctx.SQL_VALUE, Ctx.INSERT_VALUE)
        val NO_SUBPROGRAM = setOf(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT, ProjectCallResolution.Status.UNKNOWN_PACKAGE)

        /** The type of each built-in. */
        val BUILT_IN_VALUES = mapOf(
            "SYSDATE" to "DATE", "CURRENT_DATE" to "DATE", "SYSTIMESTAMP" to "TIMESTAMP WITH TIME ZONE",
            "SQLCODE" to "PLS_INTEGER", "SQLERRM" to "VARCHAR2", "USER" to "VARCHAR2", "LOGIN_USER" to "VARCHAR2"
        )
        val VARCHAR2_OPERANDS = setOf(ProjectDatatypeFamily.CHARACTER, ProjectDatatypeFamily.NUMERIC, ProjectDatatypeFamily.DATETIME)
    }
}
