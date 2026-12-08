//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.symbols.local

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.*
import com.felipebz.zpa.api.project.DatatypeFamilies
import com.felipebz.zpa.api.project.OverloadRank
import com.felipebz.zpa.metadata.FormsHostVariableReference
import com.felipebz.zpa.project.OracleIdentifier
import com.felipebz.zpa.project.QualifiedName

/** The datatype of a literal actual, as Oracle types it for overload purposes; [typeName] is null for `NULL`. */
internal enum class LocalLiteral(
    val typeName: String?,
    /** The exact type Oracle's choice among compatible overloads sees; null when it is not known. */
    val rank: OverloadRank? = typeName?.let { DatatypeFamilies.rankOfTypeName(it) }
) {
    NULL(null),

    /** With a decimal point or an exponent. */
    NUMBER("NUMBER"),

    /** Digits only, within the PLS_INTEGER range: Oracle prefers a PLS_INTEGER formal for it. */
    INTEGER("NUMBER", OverloadRank.PLS_INTEGER),

    /** Digits only, beyond the PLS_INTEGER range: its preferred formal is not known. */
    LARGE_INTEGER("NUMBER", null),
    BINARY_DOUBLE("BINARY_DOUBLE"),
    BINARY_FLOAT("BINARY_FLOAT"),

    /** Every character literal, the empty string `''` included. */
    CHAR("CHAR"),
    NCHAR("NCHAR"),
    BOOLEAN("BOOLEAN"),
    DATE("DATE"),
    /** With or without a time zone, which the literal's text tells and this does not read. */
    TIMESTAMP("TIMESTAMP", null),
    INTERVAL_YEAR_TO_MONTH("INTERVAL YEAR TO MONTH"),
    INTERVAL_DAY_TO_SECOND("INTERVAL DAY TO SECOND")
}

/** The form of an actual that is neither a literal nor a name, when this model types it. */
internal sealed interface LocalActualForm {
    /** A condition: `IN`, a comparison or `BETWEEN`, `IS …`, `LIKE`. */
    data object Predicate : LocalActualForm

    /** `a || b || …`, each operand an actual of its own. */
    class Concatenation(val operands: List<LocalActual>) : LocalActualForm

    /** `TREAT(x AS t)`, with the name of the type written. */
    class Treat(val type: QualifiedName) : LocalActualForm

    /** Members written after an element (`v(i).m`) or a `TREAT`, without parentheses after them. */
    class Members(val base: LocalActual, val members: List<OracleIdentifier>) : LocalActualForm

    /**
     * A method called on the value of a constructor, an element or a `TREAT` (`t(…).m(…)`, `v(i).a.m(…)`): the members
     * before the method, the method's name, and its actuals.
     */
    class Method(val base: LocalActual, val members: List<OracleIdentifier>, val method: OracleIdentifier, val actuals: List<LocalActual>) : LocalActualForm

    /**
     * An element of a call's result, `f(…)(i)`: [base] is the call, then one index per argument list after its own.
     * Oracle reads the first list as the call's actuals, even for a function without parameters (PLS-00306 for `f(1)`).
     */
    class Element(val base: LocalActual, val indexes: Int) : LocalActualForm

    /** `-x` or `+x`. */
    class Signed(val operand: LocalActual) : LocalActualForm

    /** `c%ISOPEN`, `c%FOUND`, `c%NOTFOUND` or `c%ROWCOUNT` of any cursor, `SQL` included: [rowCount] for the last. */
    class CursorAttribute(val rowCount: Boolean) : LocalActualForm

    /** A Forms host variable `:qualifier.name`. */
    class HostVariable(val reference: FormsHostVariableReference) : LocalActualForm

    /** `NEW t(…)`: the constructor of the object type [type], the same call as `t(…)`. */
    class Constructor(val type: QualifiedName) : LocalActualForm

    /** `JSON(…)` or `NEW JSON(…)`, which builds a value of the type a `json` written in the same file names. */
    data object JsonConstructor : LocalActualForm

    /** `a + b`, `a - b`, `a * b`, `a / b`, `a MOD b`: the operands, and the operators between them, left to right. */
    class Arithmetic(val operands: List<LocalActual>, val operators: List<String>) : LocalActualForm

    /** `CAST(x AS t)`, with the text of the type written, and its name when it is a name (`t`, `owner.t`). */
    class Cast(val type: String, val name: QualifiedName? = null) : LocalActualForm

    /** `CASE … END`, with the actual of each result (after each `THEN`, and after `ELSE`). */
    class Case(val results: List<LocalActual>) : LocalActualForm

    /** `EXTRACT(field FROM x)`, with the field. */
    class Extract(val field: String) : LocalActualForm

    /** `TRIM([… FROM] x)`, with the trimmed value. */
    class Trim(val source: LocalActual) : LocalActualForm

    /** `TO_NUMBER(x …)`, `TO_DATE(x …)`, `TO_TIMESTAMP(x …)` or `TO_TIMESTAMP_TZ(x …)`: the function and its first actual. */
    class Conversion(val function: String, val source: LocalActual) : LocalActualForm

    /**
     * A SQL aggregate, with its value operand; COUNT(*) has no operand. The [RANKING] functions called with OVER are
     * here too: they give a number and take no operand.
     */
    class Aggregate(val function: String, val operand: LocalActual?, val fallback: LocalActual? = null) : LocalActualForm {
        companion object {
            val RANKING = setOf("ROW_NUMBER", "RANK", "DENSE_RANK", "CUME_DIST", "PERCENT_RANK", "NTILE")
        }
    }

    /** A scalar subquery, whose single projected value determines its type. */
    class ScalarQuery(val query: AstNode) : LocalActualForm
}

/** One written actual of a call: its notation and its form. */
internal class LocalActual(
    /** The formal named by `name => value`; null for a positional actual. */
    val label: OracleIdentifier?,
    /** Set for a literal actual. */
    val literal: LocalLiteral?,
    /**
     * For a plain or qualified name, or the called name of `name(…)`, the line of its first segment (the start of its
     * [LocalReference]); 0 otherwise.
     */
    val nameLine: Int,
    val nameColumn: Int,
    /** The actual is `name(…)`: a call or an element access, with its own [LocalCall] at the same position. */
    val isCall: Boolean = false,
    /** For an actual that is neither a literal nor a name: its form, when modeled. */
    val form: LocalActualForm? = null
) {
    val isName: Boolean get() = nameLine > 0

    override fun toString() = (label?.let { "$it => " } ?: "") +
        (literal?.name ?: if (isName) (if (isCall) "call" else "name") + "@$nameLine:$nameColumn" else "expression")
}

/** The actuals of one call, keyed by the position of the called name's first segment. */
internal class LocalCall(
    val line: Int,
    val column: Int,
    /**
     * The call's own actuals, in written order, also for `f(…)(i)`, whose later lists index its result; null when the
     * form is not modeled (a later list with several actuals, `f(1)(2, 3)`).
     */
    val actuals: List<LocalActual>?
) {
    override fun toString() = "call@$line:$column${actuals ?: "(not modeled)"}"
}

/** Collects the calls of a parsed file as AST-detached [LocalCall] facts, in document order. */
internal object LocalCallCollector {
    /** Conditions, which PL/SQL types as BOOLEAN whatever their operands. */
    private val PREDICATES = setOf(
        PlSqlGrammar.IN_EXPRESSION, PlSqlGrammar.COMPARISON_EXPRESSION, ConditionsGrammar.BOOLEAN_TEST_CONDITION, ConditionsGrammar.LIKE_CONDITION
    )

    fun collect(root: AstNode): List<LocalCall> {
        val out = ArrayList<LocalCall>()
        visit(root, out)
        return out
    }

    private fun visit(node: AstNode, out: MutableList<LocalCall>) {
        when {
            node.type === PlSqlGrammar.METHOD_CALL -> {
                val lists = node.getChildren(PlSqlGrammar.ARGUMENTS)
                val actuals = if (lists.size == 1 || indexes(lists)) lists.first().getChildren(PlSqlGrammar.ARGUMENT).map(::actual) else null
                out += LocalCall(node.firstChild.token.line, node.firstChild.token.column, actuals)
            }
            node.type === PlSqlGrammar.CALL_STATEMENT && !node.hasDirectChildren(PlSqlGrammar.METHOD_CALL) ->
                node.getFirstChildOrNull(PlSqlGrammar.VARIABLE_NAME, PlSqlGrammar.MEMBER_EXPRESSION)
                    ?.let { out += LocalCall(it.token.line, it.token.column, emptyList()) }
        }
        val children = node.children
        for (i in 0 until children.size) visit(children[i], out)
    }

    private fun actual(argument: AstNode): LocalActual {
        val label = if (argument.hasDirectChildren(PlSqlPunctuator.ASSOCIATION)) LocalSyntax.identifier(argument.firstChild) else null
        if (argument.hasDirectChildren(PlSqlKeyword.DISTINCT, PlSqlKeyword.UNIQUE)) return LocalActual(label, null, 0, 0)
        return expression(label, argument.lastChild)
    }

    /** The name a written datatype is, when it is only a name of one or two segments; null for anything else (`VARCHAR2(10)`). */
    private fun typeName(type: AstNode): QualifiedName? {
        val tokens = type.tokens
        if (tokens.size != 1 && tokens.size != 3) return null
        if (tokens.size == 3 && tokens[1].originalValue != ".") return null
        val names = tokens.filterIndexed { index, _ -> index % 2 == 0 }
        if (names.any { it.type is PlSqlPunctuator }) return null
        return QualifiedName(names.map { OracleIdentifier.fromSource(it.originalValue) })
    }

    fun expression(expression: AstNode): LocalActual = expression(null, expression)

    private fun expression(label: OracleIdentifier?, expression: AstNode): LocalActual {
        simpleExpression(label, expression)?.let { return it }
        ranking(expression)?.let { return LocalActual(label, null, 0, 0, form = it) }
        aggregate(expression)?.let { return LocalActual(label, null, 0, 0, form = it) }
        treatType(expression)?.let { return LocalActual(label, null, 0, 0, form = LocalActualForm.Treat(it)) }
        constructed(expression)?.let { return LocalActual(label, null, 0, 0, form = LocalActualForm.Constructor(it)) }
        // `NEW json(…)` is parsed as `NEW` and the JSON function, the same call.
        val constructor = if (expression.type === PlSqlGrammar.NEW_OBJECT_EXPRESSION) expression.lastChild else expression
        if (constructor.type === SingleRowSqlFunctionsGrammar.SINGLE_ROW_SQL_FUNCTION && constructor.hasDirectChildren(SingleRowSqlFunctionsGrammar.JSON_CONSTRUCTOR)) {
            return LocalActual(label, null, 0, 0, form = LocalActualForm.JsonConstructor)
        }
        if (expression.type === PlSqlGrammar.OBJECT_REFERENCE) return LocalActual(label, null, 0, 0, form = members(expression))
        if (expression.type === PlSqlGrammar.METHOD_CALL) return methodCall(label, expression)
        operation(label, expression)?.let { return it }
        cursorAttribute(expression)?.let { return LocalActual(label, null, 0, 0, form = it) }
        FormsHostVariableReference.of(expression)?.let { return LocalActual(label, null, 0, 0, form = LocalActualForm.HostVariable(it)) }
        val name = name(expression) ?: return LocalActual(label, null, 0, 0)
        return LocalActual(label, null, name.token.line, name.token.column)
    }

    /** A ranking function called with OVER (`ROW_NUMBER() OVER (…)`). */
    private fun ranking(node: AstNode): LocalActualForm.Aggregate? {
        if (node.type !== PlSqlGrammar.POSTFIX_EXPRESSION || node.children.size != 2 || !node.hasDirectChildren(DmlGrammar.ANALYTIC_CLAUSE)) return null
        val call = node.firstChild
        if (call.type !== PlSqlGrammar.METHOD_CALL || call.firstChild.tokens.size != 1) return null
        val function = call.firstChild.tokenValue.uppercase()
        return if (function in LocalActualForm.Aggregate.RANKING) LocalActualForm.Aggregate(function, null, methodCall(null, call)) else null
    }

    /** The common aggregates, including ALL and their KEEP/OVER suffixes. */
    private fun aggregate(node: AstNode): LocalActualForm.Aggregate? {
        if (node.type === PlSqlGrammar.POSTFIX_EXPRESSION) {
            if (node.children.drop(1).any { it.type !== DmlGrammar.KEEP_CLAUSE && it.type !== DmlGrammar.ANALYTIC_CLAUSE }) return null
            return aggregate(node.firstChild)
        }
        if (node.type === PlSqlGrammar.AGGREGATE_ALL_EXPRESSION) {
            val function = node.firstChild.tokenValue.uppercase()
            if (function !in setOf("COUNT", "SUM", "AVG", "MIN", "MAX")) return null
            val operand = node.children[3]
            return LocalActualForm.Aggregate(function, if (operand.tokenValue == "*") null else expression(null, operand))
        }
        if (node.type !== PlSqlGrammar.METHOD_CALL || node.firstChild.tokens.size != 1) return null
        val function = node.firstChild.tokenValue.uppercase()
        if (function !in setOf("COUNT", "SUM", "AVG", "MIN", "MAX")) return null
        val arguments = node.getChildren(PlSqlGrammar.ARGUMENTS).singleOrNull()?.getChildren(PlSqlGrammar.ARGUMENT) ?: return null
        val argument = arguments.singleOrNull() ?: return null
        if (argument.hasDirectChildren(PlSqlPunctuator.ASSOCIATION)) return null
        val operand = argument.lastChild
        return LocalActualForm.Aggregate(function, if (operand.tokenValue == "*") null else expression(null, operand), methodCall(null, node))
    }

    private fun simpleExpression(label: OracleIdentifier?, expression: AstNode): LocalActual? {
        if (expression.type === DmlGrammar.SELECT_EXPRESSION) return LocalActual(label, null, 0, 0, form = LocalActualForm.ScalarQuery(expression))
        if (expression.type === PlSqlGrammar.UNARY_EXPRESSION && expression.children.size == 3 &&
            expression.children[1].type === DmlGrammar.SELECT_EXPRESSION
        ) return LocalActual(label, null, 0, 0, form = LocalActualForm.ScalarQuery(expression.children[1]))
        // `(x)` is the value of `x`; with an interval qualifier after it, it is not.
        if (expression.type === PlSqlGrammar.BRACKED_EXPRESSION && expression.children.size == 3) return expression(label, expression.children[1])
        if (expression.type === PlSqlGrammar.LITERAL) return LocalActual(label, literal(expression), 0, 0)
        if (expression.type in PREDICATES) return LocalActual(label, null, 0, 0, form = LocalActualForm.Predicate)
        if (expression.type === PlSqlGrammar.CONCATENATION_EXPRESSION) return LocalActual(label, null, 0, 0, form = concatenation(expression))
        return null
    }

    private fun methodCall(label: OracleIdentifier?, expression: AstNode): LocalActual {
        val lists = expression.getChildren(PlSqlGrammar.ARGUMENTS)
        val called = name(expression.firstChild) ?: return LocalActual(label, null, 0, 0)
        if (lists.size == 1) return LocalActual(label, null, called.token.line, called.token.column, isCall = true)
        if (!indexes(lists)) return LocalActual(label, null, 0, 0)
        val call = LocalActual(null, null, called.token.line, called.token.column, isCall = true)
        return LocalActual(label, null, 0, 0, form = LocalActualForm.Element(call, lists.size - 1))
    }

    /**
     * A `CONCATENATION_EXPRESSION`, read from left to right: each run of `||`, or of `+` and `-`, takes the value of what
     * precedes it as its first operand (`a || b + c` is `(a || b) + c`).
     */
    private fun concatenation(expression: AstNode): LocalActualForm {
        val children = expression.children
        var current = expression(null, children[0])
        var form: LocalActualForm? = null
        var index = 1
        while (index + 1 < children.size) {
            val concatenates = children[index].type === PlSqlGrammar.CONCATENATION_OPERATOR
            val operands = arrayListOf(current)
            val operators = ArrayList<String>()
            while (index + 1 < children.size && (children[index].type === PlSqlGrammar.CONCATENATION_OPERATOR) == concatenates) {
                operators += children[index].tokenValue
                operands += expression(null, children[index + 1])
                index += 2
            }
            val run = if (concatenates) LocalActualForm.Concatenation(operands) else LocalActualForm.Arithmetic(operands, operators)
            form = run
            current = LocalActual(null, null, 0, 0, form = run)
        }
        return checkNotNull(form)
    }

    /** A signed value, an arithmetic expression, `CAST`, `CASE`, `EXTRACT` or `TRIM` as an actual; null for anything else. */
    private fun operation(label: OracleIdentifier?, expression: AstNode): LocalActual? {
        val form = when (expression.type) {
            PlSqlGrammar.UNARY_EXPRESSION -> if (expression.children.size == 2 && expression.firstChild.type.let { it === PlSqlPunctuator.MINUS || it === PlSqlPunctuator.PLUS }) {
                LocalActualForm.Signed(expression(null, expression.lastChild))
            } else {
                null
            }
            PlSqlGrammar.ADDITIVE_EXPRESSION, PlSqlGrammar.MULTIPLICATIVE_EXPRESSION -> {
                val children = expression.children
                LocalActualForm.Arithmetic(
                    children.filterIndexed { i, _ -> i % 2 == 0 }.map { expression(null, it) },
                    children.filterIndexed { i, _ -> i % 2 == 1 }.map { it.tokenValue.uppercase() }
                )
            }
            PlSqlGrammar.CASE_EXPRESSION -> LocalActualForm.Case(
                expression.children.zipWithNext().filter { (marker, _) -> marker.type === PlSqlKeyword.THEN || marker.type === PlSqlKeyword.ELSE }
                    .map { (_, result) -> expression(null, result) }
            )
            SingleRowSqlFunctionsGrammar.SINGLE_ROW_SQL_FUNCTION -> {
                val function = expression.firstChild
                val children = function.children
                when (function.type) {
                    SingleRowSqlFunctionsGrammar.CAST_EXPRESSION -> function.getFirstChildOrNull(PlSqlGrammar.DATATYPE)
                        ?.let { type -> LocalActualForm.Cast(type.tokens.joinToString(" ") { it.originalValue }, typeName(type)) }
                    SingleRowSqlFunctionsGrammar.EXTRACT_DATETIME_EXPRESSION -> LocalActualForm.Extract(children[2].tokenValue.uppercase())
                    SingleRowSqlFunctionsGrammar.TRIM_EXPRESSION -> LocalActualForm.Trim(expression(null, children[children.size - 2]))
                    SingleRowSqlFunctionsGrammar.TO_NUMBER_EXPRESSION, SingleRowSqlFunctionsGrammar.TO_DATE_EXPRESSION,
                    SingleRowSqlFunctionsGrammar.TO_TIMESTAMP_EXPRESSION, SingleRowSqlFunctionsGrammar.TO_TIMESTAMP_TZ_EXPRESSION ->
                        function.getFirstChildOrNull(PlSqlGrammar.ARGUMENT)?.let { LocalActualForm.Conversion(function.tokenValue.uppercase(), actual(it)) }
                    else -> null
                }
            }
            else -> null
        } ?: return null
        return LocalActual(label, null, 0, 0, form = form)
    }

    /**
     * `v(i).m…`, `t(…).m…` or `TREAT(x AS t).m…`: the base, a dot, then names, or names ending in one method call.
     * Null for anything else (an attribute, a second element, a method with several argument lists).
     */
    private fun members(reference: AstNode): LocalActualForm? {
        val children = reference.children
        if (children.size != 3 || children[1].type !== PlSqlPunctuator.DOT) return null
        val base = children[0]
        val baseActual = when {
            base.type === PlSqlGrammar.METHOD_CALL -> expression(null, base).takeIf { it.isCall || it.form is LocalActualForm.Element } ?: return null
            treatType(base) != null -> expression(null, base)
            else -> return null
        }
        val after = children[2]
        if (after.type === PlSqlGrammar.METHOD_CALL) {
            val lists = after.getChildren(PlSqlGrammar.ARGUMENTS)
            if (lists.size != 1) return null
            val names = nameSegments(after.firstChild)?.map(LocalSyntax::identifier) ?: return null
            return LocalActualForm.Method(baseActual, names.dropLast(1), names.last(), lists.single().getChildren(PlSqlGrammar.ARGUMENT).map(::actual))
        }
        val names = nameSegments(after) ?: return null
        return LocalActualForm.Members(baseActual, names.map(LocalSyntax::identifier))
    }

    /** Whether every argument list after the first holds one positional actual: each indexes the result before it. */
    private fun indexes(lists: List<AstNode>): Boolean = lists.size > 1 && lists.drop(1).all { list ->
        list.getChildren(PlSqlGrammar.ARGUMENT).singleOrNull()?.hasDirectChildren(PlSqlPunctuator.ASSOCIATION) == false
    }

    /** `name%ISOPEN`, `name%FOUND`, `name%NOTFOUND` or `name%ROWCOUNT`, else null. */
    private fun cursorAttribute(expression: AstNode): LocalActualForm.CursorAttribute? {
        val children = expression.children
        if (expression.type !== PlSqlGrammar.MEMBER_EXPRESSION || children.first().type !== PlSqlGrammar.VARIABLE_NAME ||
            children.size < 3 || children[children.size - 2].type !== PlSqlPunctuator.MOD || expression.hasDirectChildren(PlSqlPunctuator.REMOTE)
        ) return null
        return when (children.last().tokenValue.uppercase()) {
            "ISOPEN", "FOUND", "NOTFOUND" -> LocalActualForm.CursorAttribute(rowCount = false)
            "ROWCOUNT" -> LocalActualForm.CursorAttribute(rowCount = true)
            else -> null
        }
    }

    /** The identifier nodes of a plain or qualified name, or null for anything else. */
    private fun nameSegments(expression: AstNode): List<AstNode>? = name(expression)?.let { node ->
        if (node.type === PlSqlGrammar.VARIABLE_NAME) listOf(node.firstChild)
        else listOf(node.firstChild.firstChild) + node.children.drop(1).filter { it.type === PlSqlGrammar.IDENTIFIER_NAME }
    }

    /** The type of `NEW t(…)`, when `t` is a plain or qualified name followed by one argument list. */
    private fun constructed(expression: AstNode): QualifiedName? {
        if (expression.type !== PlSqlGrammar.NEW_OBJECT_EXPRESSION) return null
        val call = expression.getFirstChildOrNull(PlSqlGrammar.METHOD_CALL)?.takeIf { it.getChildren(PlSqlGrammar.ARGUMENTS).size == 1 } ?: return null
        return nameSegments(call.firstChild)?.let { segments -> QualifiedName(segments.map(LocalSyntax::identifier)) }
    }

    /** The type named in `TREAT(x AS t)`, when it is a plain or qualified name. */
    private fun treatType(expression: AstNode): QualifiedName? {
        if (expression.type !== SingleRowSqlFunctionsGrammar.SINGLE_ROW_SQL_FUNCTION) return null
        val treat = expression.getFirstChildOrNull(SingleRowSqlFunctionsGrammar.TREAT_AS_EXPRESSION) ?: return null
        val custom = treat.getFirstChildOrNull(PlSqlGrammar.DATATYPE)?.getFirstChildOrNull(PlSqlGrammar.CUSTOM_DATATYPE) ?: return null
        if (custom.children.size != 1) return null
        val name = name(custom.firstChild) ?: return null
        val identifiers = if (name.type === PlSqlGrammar.VARIABLE_NAME) listOf(name.firstChild)
        else listOf(name.firstChild.firstChild) + name.children.drop(1).filter { it.type === PlSqlGrammar.IDENTIFIER_NAME }
        return QualifiedName(identifiers.map(LocalSyntax::identifier))
    }

    /** A plain or qualified name: names only, no attribute and no database link. */
    private fun name(expression: AstNode): AstNode? =
        when (expression.type) {
            PlSqlGrammar.VARIABLE_NAME -> expression.takeIf { it.hasDirectChildren(PlSqlGrammar.IDENTIFIER_NAME) }
            // `a.b`: names only, no attribute and no database link.
            PlSqlGrammar.MEMBER_EXPRESSION -> expression.takeIf { member ->
                member.firstChild.type === PlSqlGrammar.VARIABLE_NAME && member.firstChild.hasDirectChildren(PlSqlGrammar.IDENTIFIER_NAME) &&
                    !member.hasDirectChildren(PlSqlPunctuator.MOD, PlSqlPunctuator.REMOTE)
            }
            else -> null
        }

    /** As [com.felipebz.zpa.api.project.ProjectArgumentType] lists literal evidence; null when not classified. */
    private fun literal(literal: AstNode): LocalLiteral? {
        val node = literal.firstChild
        val text = node.token.originalValue
        return when (node.type) {
            PlSqlGrammar.NULL_LITERAL -> LocalLiteral.NULL
            PlSqlGrammar.BOOLEAN_LITERAL -> LocalLiteral.BOOLEAN
            PlSqlGrammar.NUMERIC_LITERAL -> when (text.last()) {
                'd', 'D' -> LocalLiteral.BINARY_DOUBLE
                'f', 'F' -> LocalLiteral.BINARY_FLOAT
                else -> when {
                    !text.all { it.isDigit() } -> LocalLiteral.NUMBER
                    (text.trimStart('0').ifEmpty { "0" }.toIntOrNull() ?: -1) >= 0 -> LocalLiteral.INTEGER
                    else -> LocalLiteral.LARGE_INTEGER
                }
            }
            PlSqlGrammar.FLOATING_POINT_LITERAL ->
                if (text.startsWith("BINARY_FLOAT", ignoreCase = true)) LocalLiteral.BINARY_FLOAT else LocalLiteral.BINARY_DOUBLE
            PlSqlGrammar.CHARACTER_LITERAL -> if (text.startsWith("n", ignoreCase = true)) LocalLiteral.NCHAR else LocalLiteral.CHAR
            PlSqlGrammar.INTERVAL_LITERAL ->
                if (node.hasDirectChildren(PlSqlGrammar.INTERVAL_YEAR_TO_MONTH_LITERAL)) LocalLiteral.INTERVAL_YEAR_TO_MONTH
                else LocalLiteral.INTERVAL_DAY_TO_SECOND
            PlSqlTokenType.DATE_LITERAL -> LocalLiteral.DATE
            PlSqlTokenType.TIMESTAMP_LITERAL -> LocalLiteral.TIMESTAMP
            else -> null
        }
    }
}
