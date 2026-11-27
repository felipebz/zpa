//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api

public interface ZpaRulesDefinition {
    public fun repositoryName(): String
    public fun repositoryKey(): String
    public fun checkClasses(): Array<Class<*>>
}
