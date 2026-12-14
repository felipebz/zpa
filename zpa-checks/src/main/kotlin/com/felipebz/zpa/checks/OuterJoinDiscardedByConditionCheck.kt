//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.DmlGrammar
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlKeyword
import com.felipebz.zpa.api.annotations.*
import com.felipebz.zpa.api.semantics.ColumnBinding
import com.felipebz.zpa.api.semantics.ColumnSource

@Rule(priority = Priority.MAJOR, tags = [Tags.BUG], category = RuleCategory.LOGIC_ERROR)
@ConstantRemediation("5min")
@RuleInfo(scope = RuleInfo.Scope.ALL)
@ActivatedByDefault
@OptIn(ZpaExperimentalApi::class)
@VisitsDynamicSql
public class OuterJoinDiscardedByConditionCheck : AbstractBaseCheck() {

    override fun init() {
        subscribeTo(DmlGrammar.QUERY_BLOCK)
    }

    override fun visitNode(node: AstNode) {
        val from = node.getFirstChildOrNull(DmlGrammar.FROM_CLAUSE) ?: return
        node.getFirstChildOrNull(DmlGrammar.WHERE_CLAUSE)?.lastChild?.let { where ->
            NullRejectingConditions.conjuncts(where).forEach { condition -> check(condition, node) { context.isOuterJoined(it) } }
        }
        for (join in from.getDescendants(DmlGrammar.INNER_CROSS_JOIN_CLAUSE, DmlGrammar.OUTER_JOIN_CLAUSE)) {
            if (join.getFirstAncestorOrNull(DmlGrammar.QUERY_BLOCK) !== node) continue
            val nullable: (ColumnSource) -> Boolean = when {
                join.type === DmlGrammar.INNER_CROSS_JOIN_CLAUSE -> { source -> nullableBefore(source, join) || nullableInGroup(source, join) }
                // A LEFT JOIN takes a row of its right side only when the row meets the condition.
                outerJoinType(join) === PlSqlKeyword.LEFT -> { source -> nullableInGroup(source, join) }
                else -> continue
            }
            val on = join.getFirstChildOrNull(DmlGrammar.ON_OR_USING_EXPRESSION)
                ?.takeIf { it.firstChild.type === PlSqlKeyword.ON } ?: continue
            NullRejectingConditions.conjuncts(on.lastChild).forEach { condition -> check(condition, node, nullable) }
        }
    }

    private fun check(condition: AstNode, block: AstNode, nullable: (ColumnSource) -> Boolean) {
        if (condition.hasDescendant(PlSqlGrammar.OUTER_JOIN_PLUS_SIGN)) return
        for (operand in NullRejectingConditions.operands(condition)) {
            if (operand.type !== PlSqlGrammar.VARIABLE_NAME && operand.type !== PlSqlGrammar.MEMBER_EXPRESSION) continue
            val source = when (val binding = context.columnBinding(operand)) {
                is ColumnBinding.Column -> binding.source
                is ColumnBinding.QueryColumn -> binding.source
                else -> continue
            }
            if (source.node.getFirstAncestorOrNull(DmlGrammar.QUERY_BLOCK) !== block || !nullable(source)) continue
            addIssue(condition, getLocalizedMessage(), written(source))
            return
        }
    }

    private fun written(source: ColumnSource): String {
        val node = source.node
        val clause = if (node.type === DmlGrammar.DML_TABLE_EXPRESSION_CLAUSE) node else node.parent
        clause.getFirstChildOrNull(DmlGrammar.ALIAS)?.let { return it.lastToken.originalValue }
        return source.alias ?: node.tokens.joinToString("") { it.originalValue }
    }

    /**
     * Whether [source] is on the nullable side of an outer join written before [join] in its join list: its part is a
     * `LEFT` or `FULL` join, or `OUTER APPLY`, or a `RIGHT` or `FULL` join follows its part before [join], or its part
     * holds a parenthesized group in which an outer join fills it with nulls.
     */
    private fun nullableBefore(source: ColumnSource, join: AstNode): Boolean {
        val list = join.parent.children
        return nullableIn(source, list, list.indexOf(join))
    }

    /** Whether an outer join among the first [end] items of the join list [list] can give nulls for [source]. */
    private fun nullableIn(source: ColumnSource, list: List<AstNode>, end: Int): Boolean {
        val start = list.indexOfFirst { it === source.node || source.node.hasAncestor(it) }
        if (start < 0 || start >= end) return false
        val part = list[start]
        if (part.type === DmlGrammar.OUTER_JOIN_CLAUSE && outerJoinType(part) in RIGHT_SIDE_NULLS) return true
        if (part.type === DmlGrammar.INNER_CROSS_JOIN_CLAUSE && part.hasDirectChildren(PlSqlKeyword.OUTER)) return true
        if (nullableInGroup(source, part)) return true
        return list.subList(start + 1, end)
            .any { it.type === DmlGrammar.OUTER_JOIN_CLAUSE && outerJoinType(it) in LEFT_SIDE_NULLS }
    }

    /** Whether [part] is or joins a parenthesized group in which an outer join can give nulls for [source]. */
    private fun nullableInGroup(source: ColumnSource, part: AstNode): Boolean {
        val group = groupOf(part) ?: return false
        return nullableIn(source, group.children, group.children.size)
    }

    private fun groupOf(part: AstNode): AstNode? = when (part.type) {
        DmlGrammar.JOIN_CLAUSE -> part
        DmlGrammar.DML_TABLE_EXPRESSION_CLAUSE ->
            part.getFirstChildOrNull(DmlGrammar.JOIN_CLAUSE)
                ?: part.getFirstChildOrNull(DmlGrammar.DML_TABLE_EXPRESSION_CLAUSE)?.let(::groupOf)
        DmlGrammar.INNER_CROSS_JOIN_CLAUSE, DmlGrammar.OUTER_JOIN_CLAUSE, DmlGrammar.CROSS_OUTER_APPLY_CLAUSE ->
            part.getFirstChildOrNull(DmlGrammar.DML_TABLE_EXPRESSION_CLAUSE)?.let(::groupOf)
        else -> null
    }

    private fun outerJoinType(join: AstNode) = join.getFirstChildOrNull(DmlGrammar.OUTER_JOIN_TYPE)?.firstChild?.type

    private fun AstNode.hasAncestor(ancestor: AstNode): Boolean =
        generateSequence(parentOrNull) { it.parentOrNull }.any { it === ancestor }

    private companion object {
        val RIGHT_SIDE_NULLS = setOf(PlSqlKeyword.LEFT, PlSqlKeyword.FULL)
        val LEFT_SIDE_NULLS = setOf(PlSqlKeyword.RIGHT, PlSqlKeyword.FULL)
    }
}
