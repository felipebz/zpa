//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

import com.felipebz.zpa.api.annotations.RuleProperty

public class RulePropertyData(public val key: String,
                       public val description: String,
                       public val defaultValue: String,
                       public val type: String) {
    public companion object {
        public fun from(ruleProperty: RuleProperty?): RulePropertyData? =
            if (ruleProperty == null) null
            else
                RulePropertyData(ruleProperty.key,
                    ruleProperty.description,
                    ruleProperty.defaultValue,
                    ruleProperty.type)
    }
}
