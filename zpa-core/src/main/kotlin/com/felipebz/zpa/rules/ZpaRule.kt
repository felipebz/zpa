//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

import com.felipebz.zpa.api.annotations.RuleCategory
import com.felipebz.zpa.api.annotations.RuleInfo

public interface ZpaRule {
    public val key: String
    public val params: List<ZpaRuleParam>
    public var name: String
    public var remediationConstant: String
    public var scope: RuleInfo.Scope
    public var template: Boolean
    public var tags: Array<String>
    public var status: RuleStatus
    public var severity: String
    public var htmlDescription: String
    public var isActivatedByDefault: Boolean
    /** The kind of problem the rule finds; [RuleCategory.UNSPECIFIED] when not declared. */
    public var category: RuleCategory
    public fun createParam(fieldKey: String): ZpaRuleParam
}
