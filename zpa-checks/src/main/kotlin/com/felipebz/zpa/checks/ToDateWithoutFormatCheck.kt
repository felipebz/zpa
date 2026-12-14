//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.SingleRowSqlFunctionsGrammar
import com.felipebz.zpa.api.annotations.*

@Rule(priority = Priority.MAJOR, tags = [Tags.BUG], category = RuleCategory.LOGIC_ERROR)
@ConstantRemediation("5min")
@RuleInfo(scope = RuleInfo.Scope.ALL)
@ActivatedByDefault
@VisitsDynamicSql
@OptIn(ZpaExperimentalApi::class)
public class ToDateWithoutFormatCheck : AbstractBaseCheck() {

    override fun init() {
        subscribeTo(SingleRowSqlFunctionsGrammar.TO_DATE_EXPRESSION)
    }

    override fun visitNode(node: AstNode) {
        val arguments = node.getChildren(PlSqlGrammar.ARGUMENT)
        // A hole of a dynamic text written as the argument may also write the format: `to_date(' || args || ')`.
        if (arguments.size == 1 && !CheckUtils.isNullLiteralOrEmptyString(arguments.first().lastChild) && !DynamicSqlHoles.holdsStructural(context, node)) {
            addIssue(node, getLocalizedMessage())
        }
    }

}
