//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.metadata

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlPunctuator
import com.felipebz.zpa.project.OracleIdentifier
import com.felipebz.zpa.symbols.local.LocalSyntax

/**
 * A Forms host variable written `:qualifier.name` (`:orders.order_id`, `:parameter.p_mode`, `:global.user_id`,
 * `:system.cursor_record`): the [qualifier] and the [name] as identifiers, which [FormsMetadata.hostVariable] looks up
 * by their lookup names, and each [OracleIdentifier.originalSpelling] as written.
 */
public class FormsHostVariableReference private constructor(public val qualifier: OracleIdentifier, public val name: OracleIdentifier) {
    public companion object {
        /** The host variable [node] writes, a `MEMBER_EXPRESSION` such as `:orders.order_id`; null for any other node. */
        public fun of(node: AstNode): FormsHostVariableReference? {
            if (node.type !== PlSqlGrammar.MEMBER_EXPRESSION || node.children.size != 3) return null
            val (variable, dot, name) = node.children
            val host = variable.takeIf { it.type === PlSqlGrammar.VARIABLE_NAME && it.children.size == 1 }?.firstChild
            if (host?.type !== PlSqlGrammar.HOST_AND_INDICATOR_VARIABLE || dot.type !== PlSqlPunctuator.DOT || name.type !== PlSqlGrammar.IDENTIFIER_NAME) return null
            val qualifier = host.children.takeIf { it.size == 2 && it[0].type === PlSqlPunctuator.COLON }?.get(1)
                ?.takeIf { it.type === PlSqlGrammar.IDENTIFIER_NAME } ?: return null
            return FormsHostVariableReference(LocalSyntax.identifier(qualifier), LocalSyntax.identifier(name))
        }
    }
}
