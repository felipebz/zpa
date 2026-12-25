//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlKeyword
import com.felipebz.zpa.api.PlSqlPunctuator
import com.felipebz.zpa.api.PlSqlTokenType
import com.felipebz.zpa.api.SingleRowSqlFunctionsGrammar
import com.felipebz.zpa.api.annotations.*
import com.felipebz.zpa.api.dynamicsql.DynamicSqlHole
import com.felipebz.zpa.api.dynamicsql.DynamicSqlText
import com.felipebz.zpa.api.semantics.*
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.collections.ArrayDeque

@Rule(priority = Priority.CRITICAL, tags = [Tags.SECURITY], category = RuleCategory.LOGIC_ERROR)
@ConstantRemediation("15min")
@RuleInfo(scope = RuleInfo.Scope.ALL)
@ActivatedByDefault
@OptIn(ZpaExperimentalApi::class)
public class ParameterInDynamicSqlCheck : AbstractBaseCheck() {

    private val reported = Collections.newSetFromMap(IdentityHashMap<AstNode, Boolean>())

    /** The variable and parameter declarations of the file by the position of their name, built on first use. */
    private var declarations: Map<Long, AstNode>? = null

    override fun init() {
        subscribeTo(PlSqlGrammar.EXECUTE_IMMEDIATE_STATEMENT, PlSqlGrammar.OPEN_FOR_STATEMENT, PlSqlGrammar.METHOD_CALL)
    }

    override fun visitFile(node: AstNode) {
        reported.clear()
        declarations = null
    }

    override fun visitNode(node: AstNode) {
        val value = context.dynamicSqlSource(node) ?: return
        val whole = parameters(value)
        if (whole.isNotEmpty()) {
            whole.forEach { report(it, valueOnly = false) }
            return
        }
        val built = context.dynamicSql(value)
        if (built == null) {
            // A text that does not parse still runs every operand of the concatenation: without a tree, a value cannot
            // be told from a name.
            operands(value).flatMap(::parameters).forEach { report(it, valueOnly = false) }
            return
        }
        for (hole in built.holes) {
            parameters(hole.expression).forEach { report(it, writesOnlyValue(built, hole)) }
        }
    }

    /** The operands of the concatenation [value], through parentheses; a concatenation that also adds or subtracts is one. */
    private fun operands(value: AstNode): List<AstNode> = when {
        value.type === PlSqlGrammar.CONCATENATION_EXPRESSION && value.children.all { it.type !== PlSqlPunctuator.PLUS && it.type !== PlSqlPunctuator.MINUS } ->
            value.children.filter { it.type !== PlSqlGrammar.CONCATENATION_OPERATOR }.flatMap(::operands)
        value.type === PlSqlGrammar.BRACKED_EXPRESSION && value.numberOfChildren == 3 -> operands(value.children[1])
        else -> listOf(value)
    }

    private fun report(name: AstNode, valueOnly: Boolean) {
        if (!reported.add(name)) return
        addIssue(name, getLocalizedMessage(if (valueOnly) "valueMessage" else "message"), name.tokenOriginalValue)
    }

    /**
     * Whether every token of the text that holds [hole]'s placeholder is a quoted literal (a string, or a `DATE`, `TIME`
     * or `TIMESTAMP` literal, still between quotes): the hole writes only a value.
     */
    private fun writesOnlyValue(text: DynamicSqlText, hole: DynamicSqlHole): Boolean {
        if (text.holesDropped) return false
        val holders = text.root.descendants().filter { !it.hasChildren() && hole in text.holesIn(it) }.toList()
        return holders.isNotEmpty() && holders.all { it.token.type in QUOTED_LITERALS }
    }

    private val QUOTED_LITERALS = setOf(
        PlSqlTokenType.STRING_LITERAL, PlSqlTokenType.DATE_LITERAL, PlSqlTokenType.TIME_LITERAL, PlSqlTokenType.TIMESTAMP_LITERAL
    )

    private fun AstNode.descendants(): Sequence<AstNode> = sequence {
        val pending = ArrayDeque<AstNode>().apply { add(this@descendants) }
        while (pending.isNotEmpty()) {
            val node = pending.removeLast()
            yield(node)
            node.children.asReversed().forEach(pending::addLast)
        }
    }

    /**
     * The character `IN` or `IN OUT` parameters whose text [expression] writes: the parameter itself, or a parameter
     * passed to a standard function that returns text of its arguments. Any other function may check what it receives.
     */
    private fun parameters(expression: AstNode): List<AstNode> {
        val node = unwrapped(expression)
        return when (node.type) {
            PlSqlGrammar.VARIABLE_NAME -> listOfNotNull(parameter(node))
            SingleRowSqlFunctionsGrammar.TRIM_EXPRESSION -> written(node.children[node.numberOfChildren - 2])
            PlSqlGrammar.METHOD_CALL -> writtenArguments(node).flatMap(::written)
            else -> emptyList()
        }
    }

    private fun written(argument: AstNode): List<AstNode> = operands(unwrapped(argument)).flatMap(::parameters)

    /** The arguments of [call] whose text its result may hold. */
    private fun writtenArguments(call: AstNode): List<AstNode> {
        val callee = call.firstChild.tokens.joinToString("") { it.value }.uppercase().removePrefix("SYS.").removePrefix("STANDARD.")
        if (callee !in TEXT_FUNCTIONS || context.callBinding(call.firstChild) is CallBinding.Local) return emptyList()
        val arguments = call.getFirstChildOrNull(PlSqlGrammar.ARGUMENTS)?.getChildren(PlSqlGrammar.ARGUMENT).orEmpty()
        return arguments.filterIndexed { index, _ -> index != 1 || callee !in SECOND_ONLY_MATCHED }.map { it.lastChild }
    }

    private fun parameter(name: AstNode): AstNode? {
        val declaration = (context.nameBinding(name) as? NameBinding.Local)?.declaration ?: return null
        if (declaration.kind != NameDeclarationKind.PARAMETER || declaration.fileId != null) return null
        val node = declarationNode(name, declaration)?.takeIf { it.type === PlSqlGrammar.PARAMETER_DECLARATION } ?: return null
        if (node.hasDirectChildren(PlSqlKeyword.OUT) && !node.hasDirectChildren(PlSqlKeyword.IN)) return null
        val category = context.valueCategory(name) as? ValueCategory.Scalar ?: return null
        return name.takeIf { category.family == ScalarFamily.CHARACTER || category.family == ScalarFamily.CLOB }
    }

    private fun declarationNode(from: AstNode, declaration: NameDeclaration): AstNode? {
        val byPosition = declarations ?: HashMap<Long, AstNode>().also { map ->
            val root = generateSequence(from) { it.parentOrNull }.last()
            for (node in root.getDescendants(PlSqlGrammar.VARIABLE_DECLARATION, PlSqlGrammar.PARAMETER_DECLARATION)) {
                val token = node.getFirstChildOrNull(PlSqlGrammar.IDENTIFIER_NAME)?.token ?: continue
                map.putIfAbsent(position(token.line, token.column), node)
            }
            declarations = map
        }
        return byPosition[position(declaration.line, declaration.column)]
    }

    private fun position(line: Int, column: Int) = line.toLong() shl 32 or column.toLong()

    private fun unwrapped(node: AstNode): AstNode {
        var current = node
        while (current.numberOfChildren == 1 && current.type !== PlSqlGrammar.VARIABLE_NAME) current = current.firstChild
        return current
    }

    private companion object {
        val TEXT_FUNCTIONS = setOf(
            "DBMS_ASSERT.NOOP", "UPPER", "LOWER", "INITCAP", "TRIM", "LTRIM", "RTRIM", "REPLACE", "TRANSLATE", "SUBSTR",
            "SUBSTRB", "LPAD", "RPAD", "CONCAT", "NVL", "COALESCE", "GREATEST", "LEAST", "TO_CHAR", "TO_NCHAR", "TO_CLOB",
            "REGEXP_REPLACE", "REGEXP_SUBSTR"
        )

        /** The functions that only look for their second argument in the first. */
        val SECOND_ONLY_MATCHED = setOf("LTRIM", "RTRIM", "REPLACE", "TRANSLATE", "REGEXP_REPLACE", "REGEXP_SUBSTR")
    }
}
