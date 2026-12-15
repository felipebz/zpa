//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.dynamicsql

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.DmlGrammar
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlKeyword

/** The dynamic statements of a file: `EXECUTE IMMEDIATE`, `OPEN … FOR` without a static query and `DBMS_SQL.PARSE`. */
internal object DynamicSqlStatements {

    /** The expression written in [statement] for the text it runs; null for any other node. */
    fun textExpression(statement: AstNode): AstNode? = when (statement.type) {
        PlSqlGrammar.EXECUTE_IMMEDIATE_STATEMENT -> after(statement, PlSqlKeyword.IMMEDIATE)
        PlSqlGrammar.OPEN_FOR_STATEMENT -> if (statement.hasDirectChildren(DmlGrammar.SELECT_EXPRESSION)) null else after(statement, PlSqlKeyword.FOR)
        PlSqlGrammar.METHOD_CALL -> parseStatement(statement)
        else -> null
    }

    /** The statement text of a `DBMS_SQL.PARSE` call: its `statement` argument, else its second one. */
    private fun parseStatement(call: AstNode): AstNode? {
        val callee = call.firstChild.takeIf { it.type === PlSqlGrammar.MEMBER_EXPRESSION } ?: return null
        val name = callee.tokens.joinToString("") { it.value }.uppercase()
        if (name != "DBMS_SQL.PARSE" && name != "SYS.DBMS_SQL.PARSE") return null
        val arguments = call.getFirstChildOrNull(PlSqlGrammar.ARGUMENTS)?.getChildren(PlSqlGrammar.ARGUMENT).orEmpty()
        val named = arguments.firstOrNull { argument ->
            val tokens = argument.tokens
            tokens.size > 2 && tokens[0].value.equals("STATEMENT", ignoreCase = true) && tokens[1].value == "=>"
        }
        return (named ?: arguments.getOrNull(1))?.lastChild
    }

    private fun after(node: AstNode, keyword: PlSqlKeyword): AstNode? {
        val children = node.children
        val index = children.indexOfFirst { it.type === keyword }
        return if (index >= 0) children.getOrNull(index + 1) else null
    }
}
