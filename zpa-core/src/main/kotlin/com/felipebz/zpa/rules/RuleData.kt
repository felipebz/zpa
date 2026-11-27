//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

import com.felipebz.zpa.api.annotations.Priority
import com.felipebz.zpa.api.annotations.Rule
import com.felipebz.zpa.api.annotations.RuleCategory

public class RuleData(public val key: String,
               public val name: String,
               public val description: String,
               public val priority: Priority,
               public val tags: Array<String>,
               public val status: String,
               /** [RuleCategory.UNSPECIFIED] for an annotation that has no category. */
               public val category: RuleCategory = RuleCategory.UNSPECIFIED) {
    public companion object {
        public fun from(rule: Rule?): RuleData? =
            if (rule == null) null
            else RuleData(rule.key,
                rule.name,
                rule.description,
                rule.priority,
                rule.tags,
                rule.status,
                rule.category)
    }
}
