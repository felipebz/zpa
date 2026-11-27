//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

public interface ZpaRepository {
    public val key: String
    public fun createRule(ruleKey: String): ZpaRule
    public fun rule(ruleKey: String): ZpaRule?
}
