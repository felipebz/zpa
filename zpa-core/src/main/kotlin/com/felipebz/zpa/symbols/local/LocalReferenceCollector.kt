//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.symbols.local

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.*
import com.felipebz.zpa.project.*
import java.util.*

/**
 * Collects the name lookups of one parsed file as detached [LocalReference]s, sorted by range. It is a separate walk
 * over the tree the model was built from: names written in expressions and statements come from the AST, names of
 * written datatypes come from the model's [LocalTypeUse]s. Each AST reference is placed in the innermost region of the
 * model containing its start.
 *
 * Grammar shapes and contexts (each name is the `IDENTIFIER_NAME` of a `VARIABLE_NAME`; a `VARIABLE_NAME` holding a
 * bind variable is not a lookup):
 *
 * | Shape | Context |
 * |---|---|
 * | first child of `MEMBER_EXPRESSION` or `OBJECT_REFERENCE` | QUALIFIER, with the `.`/`%` segments after it; the whole name's own position (below) is the last segment's context |
 * | first child of a `METHOD_CALL` that is a `CALL_STATEMENT`, or a `CALL_STATEMENT` name | CALL_STATEMENT |
 * | first child of a `METHOD_CALL` that is a `SINGLE_EXPRESSION_CONTROL`, or a direct child of one | FOR_CONTROL |
 * | first child of any other `METHOD_CALL` | CALL_EXPRESSION |
 * | child of `RAISE_STATEMENT` or `EXCEPTION_HANDLER`, first child of `EXCEPTION_INIT_PRAGMA` | EXCEPTION |
 * | first name of `OPEN_STATEMENT`, `FETCH_STATEMENT`, `CLOSE_STATEMENT` | CURSOR_OPERAND |
 * | first name of `OPEN_FOR_STATEMENT` | OPEN_FOR_OPERAND |
 * | `IDENTIFIER_NAME` of `GOTO_STATEMENT` | GOTO_TARGET |
 * | `IDENTIFIER_NAME` of `EXIT_STATEMENT`, `CONTINUE_STATEMENT` | LOOP_TARGET |
 * | first child of a `METHOD_CALL` inside SQL or a single-table `VALUES` | SQL_CALL |
 * | in the `VALUES` of a single-table `INSERT`, outside a subquery | INSERT_VALUE |
 * | inside `SELECT_`/`INSERT_`/`UPDATE_`/`DELETE_`/`MERGE_EXPRESSION`, outside an `INTO_CLAUSE` | SQL_VALUE |
 * | anything else | VALUE |
 * | first child of a `QUALIFIED_EXPRESSION` (its type mark) | TYPE |
 * | single-segment `NamedTypeRef`/`RefTypeRef` of a type use | TYPE |
 * | single-segment `AnchoredTypeRef` of a type use | ANCHOR_TYPE / ANCHOR_ROWTYPE |
 * | multi-segment type name of a type use | QUALIFIER, last segment TYPE / ANCHOR_TYPE / ANCHOR_ROWTYPE |
 *
 * A name inside SQL carries the [LocalSqlScope] of its query block or statement, whose relations can qualify it.
 *
 * Not collected: names written after an element access or call (`a(i).f`), which are members; datatypes outside the
 * model's type uses (`CAST`, `TREAT`, `IS OF`, a `JSON_VALUE` returning type, DDL columns); columns of `INSERT (…)` and `SET` targets; names inside
 * datatypes other than the model's type uses (constraints, `CAST`); names behind a database link; the name of
 * `PRAGMA DEPRECATE`; names of a trigger heading (`WHEN`, `CALL`); `END name` trailers, which Oracle matches against the
 * unit or label without looking them up; bind and host variables; dynamic SQL text.
 */
internal object LocalReferenceCollector {

    internal val QUERY_TAILS = setOf(DmlGrammar.ORDER_BY_CLAUSE, DmlGrammar.FOR_UPDATE_CLAUSE)

    private val SQL_STATEMENTS = setOf(
        DmlGrammar.SELECT_EXPRESSION, DmlGrammar.INSERT_EXPRESSION, DmlGrammar.UPDATE_EXPRESSION,
        DmlGrammar.DELETE_EXPRESSION, DmlGrammar.MERGE_EXPRESSION
    )
    private val CURSOR_STATEMENTS = setOf(
        PlSqlGrammar.OPEN_STATEMENT, PlSqlGrammar.FETCH_STATEMENT, PlSqlGrammar.CLOSE_STATEMENT, PlSqlGrammar.OPEN_FOR_STATEMENT
    )

    fun collect(root: AstNode, model: LocalSemanticModel): List<LocalReference> {
        val references = ArrayList<LocalReference>()
        Walk(model, references).visit(root, State(inSql = false, inValues = false, sql = null, inDefault = false, formal = null, inTrigger = false, handler = null))
        typeUses(model, references)
        references.sortWith(LocalReference.ORDER)
        return references
    }

    private class State(
        val inSql: Boolean,
        /** In the `VALUES` of a single-table `INSERT`, outside a subquery. */
        val inValues: Boolean,
        val sql: LocalSqlScope?,
        val inDefault: Boolean,
        /** In a default, the formal holding it. */
        val formal: AstNode?,
        val inTrigger: Boolean,
        val handler: SourceRange?
    ) {
        fun with(
            inSql: Boolean = this.inSql,
            inValues: Boolean = this.inValues,
            sql: LocalSqlScope? = this.sql,
            inDefault: Boolean = this.inDefault,
            formal: AstNode? = this.formal,
            inTrigger: Boolean = this.inTrigger,
            handler: SourceRange? = this.handler
        ) = State(inSql, inValues, sql, inDefault, formal, inTrigger, handler)
    }

    /** Children of a single-table `INSERT` that are not its `VALUES` rows. */
    private val NOT_VALUES = setOf(
        DmlGrammar.INSERT_INTO_CLAUSE, DmlGrammar.SELECT_EXPRESSION, DmlGrammar.INSERT_SET_CLAUSE,
        DmlGrammar.RETURNING_INTO_CLAUSE, DmlGrammar.ERROR_LOGGING_CLAUSE
    )

    private class Walk(private val model: LocalSemanticModel, private val out: MutableList<LocalReference>) {
        private val fileId: FileId = model.fileId

        /** The names of the formals of each parameter list a reference in a default was found in, built on first use. */
        private var formalsByList: IdentityHashMap<AstNode, Set<OracleIdentifier>>? = null

        fun visit(node: AstNode, state: State) {
            val type = node.type
            when {
                type === PlSqlGrammar.VARIABLE_NAME -> {
                    reference(node, state)
                    return
                }
                type === PlSqlGrammar.DATATYPE -> {
                    castType(node, state)
                    return
                }
                type === PlSqlGrammar.CUSTOM_DATATYPE || type === PlSqlGrammar.DEPRECATE_PRAGMA ||
                    type === DmlGrammar.INSERT_COLUMNS -> return
                // Names after the first child (`a(i).f`, `a(i).m(j)`, `(x as t).m(j)`) are members, not lookups; arguments are.
                type === PlSqlGrammar.OBJECT_REFERENCE -> {
                    val children = node.children
                    for (index in 0 until children.size) {
                        if (index == 0) visit(children[index], state) else arguments(children[index], state)
                    }
                    return
                }
                type === PlSqlGrammar.GOTO_STATEMENT -> labelTarget(node, LocalReferenceContext.GOTO_TARGET, state)
                type === PlSqlGrammar.EXIT_STATEMENT || type === PlSqlGrammar.CONTINUE_STATEMENT ->
                    labelTarget(node, LocalReferenceContext.LOOP_TARGET, state)
            }
            val next = childState(node, state)
            val children = node.children
            for (index in 0 until children.size) {
                if (index == 0 && type === DmlGrammar.UPDATE_COLUMN) continue
                val child = children[index]
                // Single-row VALUES have no column scope (the names are PL/SQL), but are still evaluated by SQL.
                val values = type === DmlGrammar.SINGLE_TABLE_INSERT && child.type !in NOT_VALUES
                visit(child, if (values) next.with(inSql = false, inValues = true, sql = null) else next)
            }
        }

        /** The state the children of [node] are visited in. */
        private fun childState(node: AstNode, state: State): State {
            val type = node.type
            return when {
                type === DmlGrammar.SELECT_EXPRESSION ->
                    state.with(inSql = true, inValues = false, sql = if (skipsEnclosing(node)) state.sql?.parent else state.sql)
                type in SQL_STATEMENTS -> state.with(inSql = true, inValues = false, sql = LocalSqlScope.of(node, state.sql))
                type === DmlGrammar.QUERY_BLOCK -> state.with(sql = LocalSqlScope.of(node, state.sql))
                // The `ORDER BY` and `FOR UPDATE OF` of a query that is not compound see the relations of its query block
                // (a compound query cannot be locked: ORA-01786).
                type in QUERY_TAILS && node.parent.type === DmlGrammar.SELECT_EXPRESSION ->
                    node.parent.getChildren(DmlGrammar.QUERY_BLOCK).singleOrNull()?.let { state.with(sql = LocalSqlScope.of(it, state.sql)) } ?: state
                type === DmlGrammar.INTO_CLAUSE -> state.with(inSql = false, sql = null)
                type === PlSqlGrammar.CREATE_TRIGGER -> state.with(inTrigger = true)
                type === PlSqlGrammar.EXCEPTION_HANDLER -> state.with(handler = LocalSyntax.range(fileId, node))
                type === PlSqlGrammar.DEFAULT_VALUE_ASSIGNMENT && (node.parent.type === PlSqlGrammar.PARAMETER_DECLARATION ||
                    node.parent.type === PlSqlGrammar.CURSOR_PARAMETER_DECLARATION) ->
                    state.with(inDefault = true, formal = node.parent)
                else -> state
            }
        }

        /** Whether [name] is a formal of the parameter list holding [formal], the one whose default is being walked. */
        private fun namesFormalOfDefault(formal: AstNode?, name: OracleIdentifier): Boolean {
            if (formal == null) return false
            val cache = formalsByList ?: IdentityHashMap<AstNode, Set<OracleIdentifier>>().also { formalsByList = it }
            return name in cache.getOrPut(formal.parent) { formalNames(formal) }
        }

        /** The names of the formals written in the parameter list of [formal], itself included. */
        private fun formalNames(formal: AstNode): Set<OracleIdentifier> {
            val names = HashSet<OracleIdentifier>()
            val children = formal.parent.children
            for (index in 0 until children.size) {
                val sibling = children[index]
                if (sibling.type !== formal.type) continue
                val name = sibling.getFirstChild(PlSqlGrammar.IDENTIFIER_NAME)
                if (name.hasToken()) names += LocalSyntax.identifier(name)
            }
            return names
        }

        private fun arguments(node: AstNode, state: State) {
            if (node.type === PlSqlGrammar.ARGUMENTS) {
                visit(node, state)
                return
            }
            val children = node.children
            for (i in 0 until children.size) arguments(children[i], state)
        }

        /**
         * A query that does not see the relations of the query or statement holding it: an inline view in `FROM`
         * without `LATERAL` or `APPLY`, and the query of a single-table `INSERT … SELECT`.
         */
        private fun skipsEnclosing(query: AstNode): Boolean {
            val parent = query.parent
            return when (parent.type) {
                DmlGrammar.SINGLE_TABLE_INSERT -> true
                DmlGrammar.DML_TABLE_EXPRESSION_CLAUSE ->
                    !parent.hasDirectChildren(PlSqlKeyword.LATERAL) && parent.parent.type !== DmlGrammar.CROSS_OUTER_APPLY_CLAUSE
                else -> false
            }
        }

        /**
         * The target type of CAST, unlike the other written types of expressions (TREAT, IS OF), may be a local PL/SQL
         * type: it is looked up like a declared type, from the region holding the expression.
         */
        private fun castType(datatype: AstNode, state: State) {
            if (datatype.parent.type !== SingleRowSqlFunctionsGrammar.CAST_EXPRESSION) return
            val region = innermostRegion(model, LocalSyntax.range(fileId, datatype))
            if (state.inTrigger && model.region(region).kind == LocalRegionKind.FILE) return
            typeUseReference(LocalSyntax.typeUse(fileId, datatype, region))?.let { out += it }
        }

        /** The label named by `GOTO`, `EXIT` or `CONTINUE` (an `IDENTIFIER_NAME`, absent for a plain `EXIT`). */
        private fun labelTarget(statement: AstNode, context: LocalReferenceContext, state: State) {
            val identifier = statement.getFirstChildOrNull(PlSqlGrammar.IDENTIFIER_NAME) ?: return
            add(identifier, context, emptyList(), context, state)
        }

        private fun reference(node: AstNode, state: State) {
            val identifier = node.getFirstChildOrNull(PlSqlGrammar.IDENTIFIER_NAME) ?: return
            val parent = node.parent
            if (parent.type === PlSqlGrammar.MEMBER_EXPRESSION || parent.type === PlSqlGrammar.OBJECT_REFERENCE) {
                if (parent.firstChild !== node || parent.hasDirectChildren(PlSqlPunctuator.REMOTE)) return
                val whole = position(parent, state) ?: return
                add(identifier, LocalReferenceContext.QUALIFIER, segments(parent), whole, state)
                return
            }
            val context = position(node, state) ?: return
            add(identifier, context, emptyList(), context, state)
        }

        /** The context of a name written as [node] (a `VARIABLE_NAME` or a qualified name), or null when not collected. */
        private fun position(node: AstNode, state: State): LocalReferenceContext? {
            val parent = node.parent
            val first = parent.firstChild === node
            return when {
                parent.type === PlSqlGrammar.METHOD_CALL && first -> when {
                    state.inSql || state.inValues -> LocalReferenceContext.SQL_CALL
                    parent.parent.type === PlSqlGrammar.SINGLE_EXPRESSION_CONTROL -> LocalReferenceContext.FOR_CONTROL
                    parent.parent.type === PlSqlGrammar.CALL_STATEMENT -> LocalReferenceContext.CALL_STATEMENT
                    else -> LocalReferenceContext.CALL_EXPRESSION
                }
                parent.type === PlSqlGrammar.CALL_STATEMENT -> LocalReferenceContext.CALL_STATEMENT
                parent.type === PlSqlGrammar.EXCEPTION_INIT_PRAGMA ->
                    // Only the first argument names the exception; the error code is an expression.
                    if (parent.getFirstChild(PlSqlGrammar.VARIABLE_NAME, PlSqlGrammar.MEMBER_EXPRESSION) !== node) LocalReferenceContext.VALUE
                    else LocalReferenceContext.EXCEPTION
                parent.type === PlSqlGrammar.RAISE_STATEMENT || parent.type === PlSqlGrammar.EXCEPTION_HANDLER ->
                    LocalReferenceContext.EXCEPTION
                parent.type in CURSOR_STATEMENTS && parent.getFirstChild(PlSqlGrammar.VARIABLE_NAME, PlSqlGrammar.MEMBER_EXPRESSION) === node ->
                    if (parent.type === PlSqlGrammar.OPEN_FOR_STATEMENT) LocalReferenceContext.OPEN_FOR_OPERAND else LocalReferenceContext.CURSOR_OPERAND
                parent.type === PlSqlGrammar.SINGLE_EXPRESSION_CONTROL -> LocalReferenceContext.FOR_CONTROL
                // The type mark of a qualified expression (`t(1 => 'a')`).
                parent.type === PlSqlGrammar.QUALIFIED_EXPRESSION && first -> LocalReferenceContext.TYPE
                state.inValues -> LocalReferenceContext.INSERT_VALUE
                state.inSql -> LocalReferenceContext.SQL_VALUE
                else -> LocalReferenceContext.VALUE
            }
        }

        /** The segments written after the first child of a qualified name: `.name` members and `%name` attributes. */
        private fun segments(qualified: AstNode): List<LocalSegment> {
            val result = ArrayList<LocalSegment>()
            val children = qualified.children
            for (index in 1 until children.size - 1) {
                val separator = children[index].type
                if (separator !== PlSqlPunctuator.DOT && separator !== PlSqlPunctuator.MOD) continue
                val name = children[index + 1]
                if (!name.hasToken()) continue
                result += LocalSegment(LocalSyntax.identifier(name), separator === PlSqlPunctuator.MOD, LocalSyntax.range(fileId, name))
            }
            return result
        }

        private fun add(
            identifier: AstNode,
            context: LocalReferenceContext,
            segments: List<LocalSegment>,
            whole: LocalReferenceContext,
            state: State
        ) {
            val range = LocalSyntax.range(fileId, identifier)
            val region = innermostRegion(model, range)
            // A trigger heading (WHEN, CALL) is SQL-level and names correlation rows, not PL/SQL declarations.
            if (state.inTrigger && model.region(region).kind == LocalRegionKind.FILE) return
            val name = LocalSyntax.identifier(identifier)
            out += LocalReference(
                name, range, context, region, segments, whole, state.inDefault, state.handler,
                if (state.inSql) state.sql else null, range,
                namesOwnFormal = namesFormalOfDefault(state.formal, name)
            )
        }
    }

    /** One reference per written datatype of the model (deduplicated: a body's parameter types appear twice). */
    private fun typeUses(model: LocalSemanticModel, out: MutableList<LocalReference>) {
        val seen = HashSet<SourceRange>()
        fun add(use: LocalTypeUse?) {
            if (use == null || !seen.add(use.range)) return
            typeUseReference(use)?.let { out += it }
        }
        for (declaration in model.declarations) {
            add(declaration.type)
            when (val details = declaration.details) {
                is LocalSubprogram -> {
                    details.parameters.forEach { add(it.type) }
                    add(details.returnType)
                }
                is LocalParameter -> add(details.type)
                is LocalCursor -> add(details.returnType)
                is LocalRecordType -> details.fields.forEach { add(it.type) }
                is LocalCollectionType -> add(details.indexType)
                is LocalRefCursorType -> add(details.returnType)
                else -> Unit
            }
        }
    }

    /**
     * The lookup a written datatype makes, as the collector gathers it: its first segment in [LocalTypeUse.lookupRegion],
     * at the type use's range. Null when the type is not representable or names an object behind a database link.
     */
    fun typeUseReference(use: LocalTypeUse): LocalReference? {
        val typeRef = use.typeRef ?: return null
        val segments = typeRef.name.segments
        val context = when (typeRef) {
            is NamedTypeRef, is RefTypeRef -> LocalReferenceContext.TYPE
            is AnchoredTypeRef -> {
                if (typeRef.link != null) return null // a remote object, not a local name
                if (typeRef.anchor == TypeAnchor.TYPE) LocalReferenceContext.ANCHOR_TYPE else LocalReferenceContext.ANCHOR_ROWTYPE
            }
        }
        val actual = if (segments.size > 1) LocalReferenceContext.QUALIFIER else context
        val rest = segments.drop(1).mapIndexed { index, name -> LocalSegment(name, false, use.segmentRanges[index + 1]) }
        return LocalReference(segments.first(), use.range, actual, use.lookupRegion, rest, context, false, null, null, use.segmentRanges.firstOrNull())
    }

    /** The innermost region of [model] containing the start of [range]. Regions nest and children are in start order. */
    fun innermostRegion(model: LocalSemanticModel, range: SourceRange): LocalRegionId {
        var current = model.root
        while (true) {
            val children = current.children
            var low = 0
            var high = children.size - 1
            var candidate: LocalRegion? = null
            while (low <= high) {
                val middle = (low + high) ushr 1
                val child = model.region(children[middle])
                if (compare(child.range.startLine, child.range.startColumn, range.startLine, range.startColumn) <= 0) {
                    candidate = child
                    low = middle + 1
                } else {
                    high = middle - 1
                }
            }
            if (candidate == null || compare(range.startLine, range.startColumn, candidate.range.endLine, candidate.range.endColumn) >= 0) {
                return current.id
            }
            current = candidate
        }
    }

    private fun compare(line: Int, column: Int, otherLine: Int, otherColumn: Int) =
        if (line != otherLine) line.compareTo(otherLine) else column.compareTo(otherColumn)
}
