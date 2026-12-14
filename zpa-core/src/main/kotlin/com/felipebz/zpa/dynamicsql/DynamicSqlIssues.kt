//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.dynamicsql

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.Token
import com.felipebz.zpa.api.DmlGrammar
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.api.dynamicsql.DynamicSqlText
import com.felipebz.zpa.checks.IssueLocation

/**
 * Makes the issues a check reported while visiting a dynamic text fit the scanned file: an issue on a placeholder, or
 * on a name or literal that holds one, is dropped, since the value the hole gives is not known; every precise location
 * takes the file position of its last character from the text, as an end computed from a token's value is not a
 * position of the file.
 */
@OptIn(ZpaExperimentalApi::class)
internal object DynamicSqlIssues {

    private val NAMES_AND_LITERALS = setOf(
        PlSqlGrammar.VARIABLE_NAME, PlSqlGrammar.MEMBER_EXPRESSION, PlSqlGrammar.IDENTIFIER_NAME, PlSqlGrammar.OBJECT_REFERENCE,
        PlSqlGrammar.LITERAL, PlSqlGrammar.CHARACTER_LITERAL, PlSqlGrammar.NUMERIC_LITERAL,
        DmlGrammar.TABLE_REFERENCE, DmlGrammar.ALIAS
    )

    fun adjust(check: PlSqlCheck, from: Int, text: DynamicSqlText) {
        check.rewriteIssuesFrom(from) { issue ->
            val primary = issue.primaryLocation()
            if (onHole(primary, text)) return@rewriteIssuesFrom null
            val adjusted = PlSqlCheck.PreciseIssue(located(primary, text))
            issue.cost()?.let(adjusted::withCost)
            issue.secondaryLocations().forEach { adjusted.secondary(located(it, text)) }
            adjusted
        }
    }

    private fun onHole(location: IssueLocation, text: DynamicSqlText): Boolean {
        val first = location.firstToken ?: return false
        val last = location.lastToken ?: return false
        if (first === last) return text.holdsHole(first)
        return spanning(text.root, first, last).any { node ->
            text.isPlaceholder(node) || node.type in NAMES_AND_LITERALS && text.holesIn(node).isNotEmpty()
        }
    }

    /** The nodes of [root] whose tokens run exactly from [first] to [last]. */
    private fun spanning(root: AstNode, first: Token, last: Token): List<AstNode> {
        val found = ArrayList<AstNode>()
        val pending = ArrayDeque<AstNode>().apply { add(root) }
        while (pending.isNotEmpty()) {
            val node = pending.removeLast()
            val token = node.tokenOrNull ?: continue
            if (token === first && node.lastTokenOrNull === last) found += node
            pending.addAll(node.children)
        }
        return found
    }

    private fun located(location: IssueLocation, text: DynamicSqlText): IssueLocation {
        val first = location.firstToken ?: return location
        val last = location.lastToken ?: return location
        val end = text.endOf(last) ?: return location
        return IssueLocation.range(location.message(), first.line, first.column, (end ushr 32).toInt(), end.toInt())
    }
}
