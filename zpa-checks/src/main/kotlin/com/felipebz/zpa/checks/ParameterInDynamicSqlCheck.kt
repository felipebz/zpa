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
        val whole = parameter(value)
        if (whole != null) {
            report(whole, valueOnly = false)
            return
        }
        val built = context.dynamicSql(value)
        if (built == null) {
            // A text that does not parse still runs every operand of the concatenation: without a tree, a value cannot
            // be told from a name.
            operands(value).forEach { operand -> parameter(operand)?.let { report(it, valueOnly = false) } }
            return
        }
        for (hole in built.holes) {
            val name = parameter(hole.expression) ?: continue
            report(name, writesOnlyValue(built, hole))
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
     * The name of a character `IN` or `IN OUT` parameter that [expression] is directly, or passed to `DBMS_ASSERT.NOOP`;
     * null for anything else.
     */
    private fun parameter(expression: AstNode): AstNode? {
        val name = plainName(expression) ?: noopArgument(expression) ?: return null
        val declaration = (context.nameBinding(name) as? NameBinding.Local)?.declaration ?: return null
        if (declaration.kind != NameDeclarationKind.PARAMETER || declaration.fileId != null) return null
        val node = declarationNode(name, declaration)?.takeIf { it.type === PlSqlGrammar.PARAMETER_DECLARATION } ?: return null
        if (node.hasDirectChildren(PlSqlKeyword.OUT) && !node.hasDirectChildren(PlSqlKeyword.IN)) return null
        val category = context.valueCategory(name) as? ValueCategory.Scalar ?: return null
        return name.takeIf { category.family == ScalarFamily.CHARACTER || category.family == ScalarFamily.CLOB }
    }

    /** The argument of `DBMS_ASSERT.NOOP(x)`, which returns `x` unchanged. */
    private fun noopArgument(expression: AstNode): AstNode? {
        if (expression.type !== PlSqlGrammar.METHOD_CALL) return null
        val callee = expression.firstChild.tokens.joinToString("") { it.value }.uppercase()
        if (callee != "DBMS_ASSERT.NOOP" && callee != "SYS.DBMS_ASSERT.NOOP") return null
        val argument = expression.getFirstChildOrNull(PlSqlGrammar.ARGUMENTS)?.getChildren(PlSqlGrammar.ARGUMENT)?.singleOrNull() ?: return null
        return plainName(argument)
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

    /** The plain name [node] is, through wrappers of one child. */
    private fun plainName(node: AstNode): AstNode? {
        var current = node
        while (current.numberOfChildren == 1 && current.type !== PlSqlGrammar.VARIABLE_NAME) current = current.firstChild
        return current.takeIf { it.type === PlSqlGrammar.VARIABLE_NAME }
    }
}
