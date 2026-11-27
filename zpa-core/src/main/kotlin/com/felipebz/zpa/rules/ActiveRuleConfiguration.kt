//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

public class ActiveRuleConfiguration(
    public val repositoryKey: String,
    public val key: String,
    public var severity: String? = null,
    public var parameters: MutableMap<String, String> = mutableMapOf()
) {
    public fun keyIs(repositoryKey: String, key: String): Boolean {
        return this.repositoryKey == repositoryKey && this.key == key
    }
}
