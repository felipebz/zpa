//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project.extraction

import com.felipebz.flr.api.Token
import com.felipebz.zpa.api.PlSqlKeyword
import com.felipebz.zpa.api.PlSqlPunctuator
import com.felipebz.zpa.api.PlSqlTokenType
import com.felipebz.zpa.project.*
import java.util.*

/**
 * Reads the executable part of a procedure body from its tokens ([ProcedureBody]), as the parse tree gives the same
 * statements: blocks and their handlers, IF, CASE, the loops and the EXITs that leave them, RETURN, RAISE and the
 * calls, each with its written name and actuals. Text it does not follow (a GOTO, a conditional-compilation selection
 * the settings do not decide, or text that does not read as statements) leaves the body without a flow.
 */
internal class ProcedureFlowReader(private val stream: TokenStream, private val boundaries: BodyBoundaryScanner) {
    /** The bodies read so far, by the declaration each one implements. */
    val bodies: MutableMap<ProjectDeclaration, ProcedureBody> = IdentityHashMap()

    /** Reads the body of [declaration], implemented from [start], the token after `IS`/`AS`, to [end], its final `;`. */
    fun record(declaration: ProjectDeclaration, start: Int, end: Int, parameters: List<ProjectParameter>, owner: QualifiedName?) {
        bodies[declaration] = read(start, end, parameters, owner)
    }

    private fun read(start: Int, end: Int, parameters: List<ProjectParameter>, owner: QualifiedName?): ProcedureBody {
        val unreadable = ProcedureBody(null, owner, stream.fileId)
        if ((start..end).any { undecidable(stream.tokens[it]) }) return unreadable
        return try {
            Reader(end, owner).procedure(start, LocalScope(null, parameters.map { it.name }))
        } catch (_: Unreadable) {
            unreadable
        }
    }

    private fun undecidable(token: Token): Boolean =
        token.trivia.any { it.token.type === PlSqlTokenType.CONDITIONAL_BRANCH_BOUNDARY } ||
            token.type is PlSqlKeyword && stream.value(token) == "GOTO"

    private class Unreadable : RuntimeException(null, null, false, false)

    private class Loop(val labels: Set<String>) {
        var exited = false
    }

    private inner class Reader(private val end: Int, private val owner: QualifiedName?) {
        private var pos = 0
        private val loops = ArrayList<Loop>()
        private var labels = HashSet<String>()

        fun procedure(start: Int, scope: LocalScope): ProcedureBody {
            pos = start
            if (keyword("LANGUAGE") || keyword("EXTERNAL")) throw Unreadable()
            return ProcedureBody(implementation(scope), owner, stream.fileId)
        }

        /** A declarative part, then `BEGIN`, through the `;` after its `END`. */
        private fun implementation(scope: LocalScope): FlowStep {
            declarations(scope)
            return block(scope)
        }

        private fun declarations(scope: LocalScope) {
            while (!keyword("BEGIN")) {
                when {
                    keyword("PROCEDURE") || keyword("FUNCTION") -> subprogram(scope)
                    keyword("PRAGMA") -> skipStatement()
                    else -> {
                        val first = if (keyword("CURSOR") || keyword("TYPE") || keyword("SUBTYPE")) pos + 1 else pos
                        if (first <= end && stream.isName(stream.tokens[first])) scope.names += stream.identifier(stream.tokens[first])
                        skipStatement()
                    }
                }
            }
        }

        private fun subprogram(scope: LocalScope) {
            val procedure = keyword("PROCEDURE")
            pos++
            val name = name() ?: throw Unreadable()
            pos++
            val formals = if (punctuator(PlSqlPunctuator.LPARENTHESIS)) formals() else emptyList()
            val header = boundaries.firstBodyHeaderDelimiter(pos, end + 1) ?: throw Unreadable()
            val subprograms = scope.subprograms.getOrPut(name) { ArrayList() }
            if (header.kind == BodyHeaderDelimiterKind.FORWARD_DECLARATION) {
                pos = header.index + 1
                return
            }
            if (!procedure || stream.isKeyword(header.index + 1, "LANGUAGE") || stream.isKeyword(header.index + 1, "EXTERNAL")) {
                pos = (boundaries.implementationEnd(header.index + 1, end + 1) ?: throw Unreadable()) + 1
                subprograms += LocalSubprogram(procedure, formals, null)
                return
            }
            pos = header.index + 1
            val outerLoops = ArrayList(loops)
            loops.clear()
            val body = ProcedureBody(implementation(LocalScope(scope, formals.map { it.name })), owner, stream.fileId)
            loops += outerLoops
            subprograms += LocalSubprogram(true, formals, body)
        }

        /** The formals from the `(` at [pos] through its `)`: each one's name, and whether it has a default. */
        private fun formals(): List<FormalShape> {
            val close = stream.strictClose(pos, end + 1) ?: throw Unreadable()
            val result = ArrayList<FormalShape>()
            var start = pos + 1
            var depth = 0
            for (index in pos + 1..close) {
                when {
                    stream.isPunctuator(index, PlSqlPunctuator.LPARENTHESIS) -> depth++
                    stream.isPunctuator(index, PlSqlPunctuator.RPARENTHESIS) && depth > 0 -> depth--
                    depth == 0 && (index == close || stream.isPunctuator(index, PlSqlPunctuator.COMMA)) -> {
                        val name = stream.identifierAt(start)?.first ?: throw Unreadable()
                        val defaulted = (start until index).any { stream.isPunctuator(it, PlSqlPunctuator.ASSIGNMENT) || stream.isKeyword(it, "DEFAULT") }
                        result += FormalShape(name, defaulted)
                        start = index + 1
                    }
                }
            }
            pos = close + 1
            return result
        }

        /** `BEGIN`, its statements, its handlers, through the `;` after its `END`: the paths of the block. */
        private fun block(scope: LocalScope): FlowStep {
            expectKeyword("BEGIN")
            val paths = arrayListOf<FlowStep>(statements(scope))
            if (keyword("EXCEPTION")) {
                pos++
                while (keyword("WHEN")) {
                    skipUntilKeyword("THEN")
                    pos++
                    paths += statements(scope)
                }
            }
            expectKeyword("END")
            if (!punctuator(PlSqlPunctuator.SEMICOLON)) pos++
            expectPunctuator(PlSqlPunctuator.SEMICOLON)
            return FlowStep.Paths(paths)
        }

        private fun statements(scope: LocalScope): FlowStep.Statements {
            val steps = ArrayList<FlowStep>()
            while (!LIST_ENDS.any(::keyword)) steps += statement(scope)
            if (steps.isEmpty()) throw Unreadable()
            return FlowStep.Statements(steps)
        }

        private fun statement(scope: LocalScope): FlowStep {
            labels = HashSet()
            while (punctuator(PlSqlPunctuator.LLABEL)) {
                labels += stream.valueAt(pos + 1)
                pos += 3
            }
            if (pos > end) throw Unreadable()
            val word = if (stream.tokens[pos].type is PlSqlKeyword) stream.valueAt(pos) else ""
            return when (word) {
                "RETURN" -> FlowStep.Return.also { skipStatement() }
                "RAISE" -> FlowStep.STOPS.also { skipStatement() }
                "EXIT", "CONTINUE" -> leave(word == "EXIT")
                "IF" -> ifStatement(scope)
                "CASE" -> caseStatement(scope)
                "LOOP" -> loop(scope, false)
                "WHILE" -> {
                    pos++
                    val condition = pos
                    skipUntilKeyword("LOOP")
                    val alwaysTrue = pos == condition + 1 && stream.isKeyword(condition, "TRUE")
                    loop(scope, !alwaysTrue)
                }
                "FOR" -> {
                    pos++
                    skipUntilKeyword("LOOP")
                    loop(scope, true)
                }
                "BEGIN" -> block(scope)
                "DECLARE" -> {
                    pos++
                    val inner = LocalScope(scope, emptyList())
                    declarations(inner)
                    block(inner)
                }
                in SIMPLE_STATEMENTS -> FlowStep.CONTINUES.also { skipStatement() }
                else -> call(scope)
            }
        }

        /** EXIT or CONTINUE: with WHEN, execution may go on; an EXIT leaves the loop its label, or the nearest one, names. */
        private fun leave(exit: Boolean): FlowStep {
            pos++
            val label = if (!keyword("WHEN") && !punctuator(PlSqlPunctuator.SEMICOLON)) stream.valueAt(pos) else null
            val target = loops.lastOrNull { label == null || label in it.labels } ?: throw Unreadable()
            if (exit) target.exited = true
            val conditional = keyword("WHEN") || label != null && stream.isKeyword(pos + 1, "WHEN")
            skipStatement()
            return FlowStep.Fixed(Flow.of(conditional))
        }

        /** Without ELSE, the path taking no branch goes on. */
        private fun ifStatement(scope: LocalScope): FlowStep {
            val branches = ArrayList<FlowStep>()
            var otherwise = false
            pos++
            skipUntilKeyword("THEN")
            pos++
            branches += statements(scope)
            while (keyword("ELSIF")) {
                pos++
                skipUntilKeyword("THEN")
                pos++
                branches += statements(scope)
            }
            if (keyword("ELSE")) {
                otherwise = true
                pos++
                branches += statements(scope)
            }
            expectKeyword("END")
            expectKeyword("IF")
            expectPunctuator(PlSqlPunctuator.SEMICOLON)
            if (!otherwise) branches += FlowStep.CONTINUES
            return FlowStep.Paths(branches)
        }

        /** Without ELSE, Oracle raises CASE_NOT_FOUND when no branch is taken: only the branches go on. */
        private fun caseStatement(scope: LocalScope): FlowStep {
            val branches = ArrayList<FlowStep>()
            pos++
            if (!keyword("WHEN")) skipUntilKeyword("WHEN")
            while (keyword("WHEN")) {
                pos++
                skipUntilKeyword("THEN")
                pos++
                branches += statements(scope)
            }
            if (keyword("ELSE")) {
                pos++
                branches += statements(scope)
            }
            expectKeyword("END")
            expectKeyword("CASE")
            if (!punctuator(PlSqlPunctuator.SEMICOLON)) pos++
            expectPunctuator(PlSqlPunctuator.SEMICOLON)
            return FlowStep.Paths(branches)
        }

        private fun loop(scope: LocalScope, canSkip: Boolean): FlowStep {
            val loop = Loop(labels)
            expectKeyword("LOOP")
            loops += loop
            val body = statements(scope)
            loops.removeAt(loops.lastIndex)
            expectKeyword("END")
            expectKeyword("LOOP")
            if (!punctuator(PlSqlPunctuator.SEMICOLON)) pos++
            expectPunctuator(PlSqlPunctuator.SEMICOLON)
            return FlowStep.Loop(body, canSkip || loop.exited)
        }

        /**
         * A statement that starts with a name: a call when the name, and its actuals if any, end the statement; an
         * assignment goes on, and a call through an element or a method is not followed.
         */
        private fun call(scope: LocalScope): FlowStep {
            val segments = ArrayList<OracleIdentifier>()
            while (true) {
                segments += name() ?: break
                pos++
                if (!punctuator(PlSqlPunctuator.DOT)) break
                pos++
            }
            if (segments.isEmpty()) return FlowStep.CONTINUES.also { skipStatement() }
            val arguments = if (punctuator(PlSqlPunctuator.LPARENTHESIS)) arguments() else WrittenArguments.NONE
            if (!punctuator(PlSqlPunctuator.SEMICOLON)) {
                val start = pos
                skipStatement()
                val assignment = (start until pos).any { stream.isPunctuator(it, PlSqlPunctuator.ASSIGNMENT) }
                return if (assignment) FlowStep.CONTINUES else FlowStep.UNKNOWN
            }
            pos++
            return when {
                segments.last().lookupName == "RAISE_APPLICATION_ERROR" && raisesApplicationError(segments) -> FlowStep.STOPS
                segments.size == 1 && scope.subprograms(segments[0]) != null -> FlowStep.NestedCall(scope, segments[0], arguments)
                scope.declares(segments[0]) -> FlowStep.UNKNOWN
                else -> FlowStep.WrittenCall(segments, arguments)
            }
        }

        private fun raisesApplicationError(segments: List<OracleIdentifier>): Boolean =
            segments.dropLast(1).map { it.lookupName } in listOf(emptyList(), listOf("DBMS_STANDARD"), listOf("SYS", "DBMS_STANDARD"))

        /** The actuals from the `(` at [pos] through its `)`. */
        private fun arguments(): WrittenArguments {
            val close = stream.strictClose(pos, end + 1) ?: throw Unreadable()
            var positional = 0
            val named = ArrayList<OracleIdentifier>()
            var start = pos + 1
            var depth = 0
            for (index in pos + 1..close) {
                when {
                    stream.isPunctuator(index, PlSqlPunctuator.LPARENTHESIS) -> depth++
                    stream.isPunctuator(index, PlSqlPunctuator.RPARENTHESIS) && depth > 0 -> depth--
                    depth == 0 && (index == close || stream.isPunctuator(index, PlSqlPunctuator.COMMA)) -> {
                        if (stream.isPunctuator(start + 1, PlSqlPunctuator.ASSOCIATION)) {
                            named += stream.identifierAt(start)?.first ?: throw Unreadable()
                        } else if (index > start) {
                            if (named.isNotEmpty()) throw Unreadable()
                            positional++
                        }
                        start = index + 1
                    }
                }
            }
            pos = close + 1
            return WrittenArguments(positional, named)
        }

        private fun name(): OracleIdentifier? = stream.identifierAt(pos)?.first?.takeIf { pos <= end }

        /** Through the next `;` outside parentheses. */
        private fun skipStatement() {
            var depth = 0
            while (pos <= end) {
                when {
                    stream.isPunctuator(pos, PlSqlPunctuator.LPARENTHESIS) -> depth++
                    stream.isPunctuator(pos, PlSqlPunctuator.RPARENTHESIS) -> depth--
                    depth == 0 && stream.isPunctuator(pos, PlSqlPunctuator.SEMICOLON) -> {
                        pos++
                        return
                    }
                }
                pos++
            }
            throw Unreadable()
        }

        /** To the [word] that ends an expression: outside parentheses, and outside a CASE expression, whose `END` closes it. */
        private fun skipUntilKeyword(word: String) {
            var depth = 0
            var cases = 0
            while (pos <= end) {
                when {
                    stream.isPunctuator(pos, PlSqlPunctuator.LPARENTHESIS) -> depth++
                    stream.isPunctuator(pos, PlSqlPunctuator.RPARENTHESIS) -> depth--
                    stream.isPunctuator(pos, PlSqlPunctuator.SEMICOLON) -> throw Unreadable()
                    depth == 0 && stream.isKeyword(pos, "CASE") -> cases++
                    depth == 0 && cases > 0 && stream.isKeyword(pos, "END") -> cases--
                    depth == 0 && cases == 0 && stream.isKeyword(pos, word) -> return
                }
                pos++
            }
            throw Unreadable()
        }

        private fun keyword(word: String) = pos <= end && stream.isKeyword(pos, word)

        private fun punctuator(punctuator: PlSqlPunctuator) = pos <= end && stream.isPunctuator(pos, punctuator)

        private fun expectKeyword(word: String) {
            if (!keyword(word)) throw Unreadable()
            pos++
        }

        private fun expectPunctuator(punctuator: PlSqlPunctuator) {
            if (!punctuator(punctuator)) throw Unreadable()
            pos++
        }
    }

    private companion object {
        val LIST_ENDS = listOf("END", "ELSIF", "ELSE", "WHEN", "EXCEPTION")

        /** Statements that start with a keyword and neither call, branch nor end the flow. */
        val SIMPLE_STATEMENTS = setOf(
            "NULL", "COMMIT", "ROLLBACK", "SAVEPOINT", "FORALL", "SELECT", "WITH", "INSERT", "UPDATE", "DELETE", "MERGE",
            "EXECUTE", "OPEN", "FETCH", "CLOSE", "PIPE", "SET", "LOCK", "PRAGMA"
        )
    }
}
