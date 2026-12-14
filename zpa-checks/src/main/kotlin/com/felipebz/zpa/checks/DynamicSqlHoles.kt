//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlVisitorContext
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/** What the holes of a dynamic SQL text may change in a node of that text; a node of the file has no hole. */
@OptIn(ZpaExperimentalApi::class)
internal object DynamicSqlHoles {

    /** Whether [node] holds a placeholder of a hole whose value zpa does not know, whatever that value writes. */
    fun holdsAny(context: PlSqlVisitorContext, node: AstNode): Boolean =
        context.dynamicSqlTextOf(node)?.holesIn(node)?.isNotEmpty() == true

    /**
     * Whether [node] holds a placeholder of a hole that may write more than a value: a name, an alias, a list, a
     * clause. The tree is then not proven to be the statement that runs, inside [node].
     */
    fun holdsStructural(context: PlSqlVisitorContext, node: AstNode): Boolean {
        val text = context.dynamicSqlTextOf(node) ?: return false
        return text.holesIn(node).any { !text.writesOnlyValue(it) }
    }
}
