//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.annotations.*
import com.felipebz.zpa.typeIs

@Rule(priority = Priority.MINOR, category = RuleCategory.READABILITY)
@ConstantRemediation("2min")
@RuleInfo(scope = RuleInfo.Scope.ALL)
@ActivatedByDefault
@VisitsDynamicSql
@OptIn(ZpaExperimentalApi::class)
public class ComparisonWithBooleanCheck : AbstractBaseCheck() {

    override fun init() {
        subscribeTo(PlSqlGrammar.COMPARISON_EXPRESSION)
    }

    override fun visitNode(node: AstNode) {
        val children = node.getChildren(PlSqlGrammar.LITERAL)
        for (child in children) {
            if (child.firstChild.typeIs(PlSqlGrammar.BOOLEAN_LITERAL)) {
                addLineIssue(getLocalizedMessage(), node.tokenLine, child.tokenValue)
                return
            }
        }
    }

}
