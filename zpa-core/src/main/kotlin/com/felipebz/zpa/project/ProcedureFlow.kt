//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

import java.util.concurrent.ConcurrentHashMap

/** Whether execution goes on after a statement: it does, it does not, or a call it depends on is not seen. */
internal enum class Flow {
    CONTINUES, STOPS, UNKNOWN;

    companion object {
        fun of(continues: Boolean) = if (continues) CONTINUES else STOPS

        /** The flow after one of several paths: on if any path goes on, else unknown if any path is unknown. */
        fun join(flows: Iterable<Flow>): Flow {
            var unknown = false
            for (flow in flows) {
                if (flow == CONTINUES) return CONTINUES
                if (flow == UNKNOWN) unknown = true
            }
            return if (unknown) UNKNOWN else STOPS
        }
    }
}

/**
 * The executable part of a procedure body as its tokens give it, with the calls it makes still to be bound. It is kept
 * in the project index, so that a call from another file follows the body without that file's tree.
 */
internal sealed interface FlowStep {
    class Fixed(val flow: Flow) : FlowStep
    object Return : FlowStep
    class Loop(val statements: Statements, val canExit: Boolean) : FlowStep

    /** A statement list: it goes on when every statement does, and is unknown when the last one is. */
    class Statements(val steps: List<FlowStep>) : FlowStep

    /** One of several paths runs: a branch of IF or CASE, a block or one of its handlers. */
    class Paths(val paths: List<FlowStep>) : FlowStep

    /** A call of a subprogram declared in the body itself, by name, looked up from [scope] outwards. */
    class NestedCall(val scope: LocalScope, val name: OracleIdentifier, val arguments: WrittenArguments) : FlowStep

    /** A call of a subprogram the body does not declare: a member of its own package, of another one, or standalone. */
    class WrittenCall(val name: List<OracleIdentifier>, val arguments: WrittenArguments) : FlowStep

    companion object {
        val CONTINUES = Fixed(Flow.CONTINUES)
        val STOPS = Fixed(Flow.STOPS)
        val UNKNOWN = Fixed(Flow.UNKNOWN)
    }
}

/** The actuals of a call: how many are positional, and the names of those written in named notation. */
internal class WrittenArguments(val positional: Int, val named: List<OracleIdentifier>) {
    /** Whether a subprogram with these formals takes them: every actual has a formal, and every formal without a default an actual. */
    fun fit(formals: List<FormalShape>): Boolean {
        if (positional > formals.size || named.toSet().size != named.size) return false
        val names = formals.map { it.name }
        if (named.any { names.indexOf(it) < positional }) return false
        return formals.withIndex().all { ordinal -> ordinal.index < positional || ordinal.value.defaulted || ordinal.value.name in named }
    }

    companion object {
        val NONE = WrittenArguments(0, emptyList())
    }
}

internal class FormalShape(val name: OracleIdentifier, val defaulted: Boolean)

/** The names a declarative part declares, and the subprograms among them, with the scope around it. */
internal class LocalScope(val parent: LocalScope?, parameters: Collection<OracleIdentifier>) {
    val names = HashSet<OracleIdentifier>(parameters)
    val subprograms = HashMap<OracleIdentifier, MutableList<LocalSubprogram>>()

    fun declares(name: OracleIdentifier): Boolean = generateSequence(this) { it.parent }.any { name in it.names || name in it.subprograms }

    /** The subprograms of [name] in the innermost scope that declares it as a subprogram; null when none does. */
    fun subprograms(name: OracleIdentifier): List<LocalSubprogram>? =
        generateSequence(this) { it.parent }.firstNotNullOfOrNull { it.subprograms[name] }
}

/** A subprogram declared in a body: [body] is null for a function, and for a procedure only declared ahead. */
internal class LocalSubprogram(val procedure: Boolean, val formals: List<FormalShape>, val body: ProcedureBody?)

/**
 * A procedure body: its flow is [section]'s, and none when the body cannot be followed (a GOTO, or conditional
 * compilation the settings do not decide). [owner] is the package whose body holds it, for the names it calls unqualified.
 */
internal class ProcedureBody(val section: FlowStep?, val owner: QualifiedName?, val fileId: FileId)

/** Project procedure completion, shared by all files scanning the same index. */
internal class ProcedureFlows(private val index: ProjectSymbolIndex, private val bodies: Map<ProjectDeclaration, ProcedureBody>) {
    private val settled = ConcurrentHashMap<ProcedureBody, Flow>()

    /** The flow of a call bound to [declaration]: a standalone procedure, or a package procedure through its body. */
    fun ofDeclaration(declaration: ProjectDeclaration): Flow = Walk().solve(declaration)

    private inner class Walk {
        private val answers = HashMap<ProcedureBody, Flow>()
        private val callers = HashMap<ProcedureBody, MutableSet<ProcedureBody>>()
        private val pending = LinkedHashSet<ProcedureBody>()
        private var current: ProcedureBody? = null
        private var returned = false

        fun solve(root: ProjectDeclaration): Flow {
            val initial = declaration(root)
            if (pending.isEmpty()) return initial
            // Start recursive calls at normal completion. Only callers of a changed answer need another pass.
            while (pending.isNotEmpty()) {
                val next = pending.first()
                pending.remove(next)
                current = next
                returned = false
                val end = step(checkNotNull(next.section), next)
                val answer = if (returned) Flow.CONTINUES else end
                if (answers.put(next, answer) != answer) pending.addAll(callers[next].orEmpty())
            }
            current = null
            settled.putAll(answers)
            return declaration(root)
        }

        fun declaration(declaration: ProjectDeclaration): Flow = when {
            declaration is StandaloneProcedureDeclaration -> body(bodies[declaration])
            declaration is PackageProcedureDeclaration && declaration.role == DeclarationRole.BODY -> body(bodies[declaration])
            declaration is PackageProcedureDeclaration -> {
                val implementations = index.findSubprogramOccurrences(declaration.owner, declaration.name).map { it.declaration }
                    .filter { it is PackageProcedureDeclaration && it.role == DeclarationRole.BODY && index.findSpecificationOccurrences(it).any { spec -> spec.declaration === declaration } }
                agree(implementations.map { body(bodies[it]) })
            }
            else -> Flow.UNKNOWN
        }

        private fun body(body: ProcedureBody?): Flow {
            if (body?.section == null) return Flow.UNKNOWN
            settled[body]?.let { return it }
            current?.let { callers.getOrPut(body) { HashSet() }.add(it) }
            return answers.getOrPut(body) {
                pending.add(body)
                Flow.CONTINUES
            }
        }

        private fun step(step: FlowStep, from: ProcedureBody): Flow = when (step) {
            is FlowStep.Fixed -> step.flow
            FlowStep.Return -> {
                returned = true
                Flow.STOPS
            }
            is FlowStep.Loop -> {
                statements(step.statements, from)
                Flow.of(step.canExit)
            }
            is FlowStep.Statements -> statements(step, from)
            is FlowStep.Paths -> Flow.join(step.paths.map { step(it, from) })
            is FlowStep.NestedCall -> {
                val subprograms = step.scope.subprograms(step.name).orEmpty().filter { it.body != null && step.arguments.fit(it.formals) }
                if (subprograms.any { !it.procedure }) Flow.UNKNOWN else agree(subprograms.map { body(it.body) })
            }
            is FlowStep.WrittenCall -> writtenCall(step, from)
        }

        private fun statements(list: FlowStep.Statements, from: ProcedureBody): Flow {
            for ((index, item) in list.steps.withIndex()) {
                when (step(item, from)) {
                    Flow.STOPS -> return Flow.STOPS
                    Flow.UNKNOWN -> if (index == list.steps.lastIndex) return Flow.UNKNOWN
                    Flow.CONTINUES -> Unit
                }
            }
            return Flow.CONTINUES
        }

        private fun writtenCall(call: FlowStep.WrittenCall, from: ProcedureBody): Flow {
            val name = call.name
            val owner = from.owner
            if (owner != null && (name.size == 1 || name.size == 2 && name[0] == owner.last)) {
                val own = index.findSubprogramOccurrences(owner, name.last()).map { it.declaration }
                    .filter { it.role == DeclarationRole.BODY && it.fileId == from.fileId }
                if (own.isNotEmpty()) return candidates(own, call.arguments)
            }
            if (name.size == 1) return candidates(standalone(QualifiedName(name)), call.arguments)
            val packageName = QualifiedName(name.dropLast(1))
            if (index.hasPackageEvidence(packageName)) {
                val specifications = index.findSubprogramOccurrences(packageName, name.last()).map { it.declaration }
                    .filter { it.role == DeclarationRole.SPECIFICATION }
                return candidates(specifications, call.arguments)
            }
            val standalone = standalone(QualifiedName(name))
            if (standalone.isNotEmpty()) return candidates(standalone, call.arguments)
            return OracleSuppliedPackages.flow(QualifiedName(name), index) ?: Flow.UNKNOWN
        }

        private fun standalone(name: QualifiedName) = index.findOccurrences(name).map { it.declaration }
            .filter { it is StandaloneProcedureDeclaration || it is StandaloneFunctionDeclaration }

        /** The flow of a call to one of [declarations], those of its name: unknown unless the procedures it may bind agree. */
        private fun candidates(declarations: List<ProjectDeclaration>, arguments: WrittenArguments): Flow {
            val fitting = declarations.filter { (it is PackageProcedureDeclaration || it is StandaloneProcedureDeclaration) && arguments.fit(formals(it)) }
            return agree(fitting.map(::declaration))
        }

        private fun formals(declaration: ProjectDeclaration): List<FormalShape> = when (declaration) {
            is PackageSubprogramDeclaration -> declaration.parameters
            is StandaloneProcedureDeclaration -> declaration.parameters
            else -> emptyList()
        }.map { FormalShape(it.name, it.defaultPresent) }

        private fun agree(flows: List<Flow>): Flow = flows.distinct().singleOrNull() ?: Flow.UNKNOWN
    }
}

/** The packages Oracle supplies (`DBMS_*`, `UTL_*`, with or without `SYS.`). */
internal object OracleSuppliedPackages {
    private val SYS = OracleIdentifier.fromSource("SYS")

    /**
     * The flow of a call [name] of a procedure of a package Oracle supplies when the project holds no package of that
     * name: it returns, except `DBMS_STANDARD.RAISE_APPLICATION_ERROR`, which raises. Null for any other name.
     */
    fun flow(name: QualifiedName, index: ProjectSymbolIndex): Flow? {
        val segments = name.segments
        if (segments.size !in 2..3 || segments.size == 3 && segments[0] != SYS) return null
        val packageName = segments[segments.size - 2].lookupName
        if (!packageName.startsWith("DBMS_") && !packageName.startsWith("UTL_")) return null
        if (index.hasPackageEvidence(QualifiedName(segments[segments.size - 2])) || index.findOccurrences(name).isNotEmpty()) return null
        return if (packageName == "DBMS_STANDARD" && segments.last().lookupName == "RAISE_APPLICATION_ERROR") Flow.STOPS else Flow.CONTINUES
    }
}
