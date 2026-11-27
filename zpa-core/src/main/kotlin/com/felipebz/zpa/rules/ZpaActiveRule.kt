//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

public interface ZpaActiveRule {
    public val ruleKey: ZpaRuleKey
    public val severity: String
    public val language: String
    public fun param(key: String): String?
    public val params: Map<String, String>
    public val internalKey: String?
    public val templateRuleKey: String?
    public val tags: Array<String>
    public val remediationConstant: String
    public val name: String
}
