//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.annotations.*

@Rule(priority = Priority.MINOR, category = RuleCategory.READABILITY)
@ConstantRemediation("1min")
@RuleInfo(scope = RuleInfo.Scope.ALL)
@ActivatedByDefault
@VisitsDynamicSql
@OptIn(ZpaExperimentalApi::class)
public class ConcatenationWithNullCheck : AbstractBaseCheck() {

    override fun init() {
        subscribeTo(PlSqlGrammar.CONCATENATION_EXPRESSION)
    }

    override fun visitNode(node: AstNode) {
        val children = node.children
        for ((index, child) in children.withIndex()) {
            // An operand after `+` or `-` is added or subtracted, not concatenated: `a || b + null`.
            val concatenated = index == 0 || children[index - 1].type === PlSqlGrammar.CONCATENATION_OPERATOR
            if (concatenated && CheckUtils.isNullLiteralOrEmptyString(child)) {
                addIssue(child, getLocalizedMessage())
            }
        }
    }

}
