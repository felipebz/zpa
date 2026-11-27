//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.matchers

public fun interface NameCriteria {

    public fun matches(name: String?): Boolean

    public companion object {

        @JvmStatic
        public fun any(): NameCriteria =
            NameCriteria { true }

        @JvmStatic
        public fun `is`(exactName: String): NameCriteria =
            NameCriteria { name -> exactName.equals(name, ignoreCase = true) }

        @JvmStatic
        public fun startsWith(prefix: String): NameCriteria =
            NameCriteria { name ->
                name != null &&
                    name.uppercase().startsWith(prefix.uppercase())
            }

        @JvmStatic
        public fun `in`(vararg prefix: String): NameCriteria =
            NameCriteria { name -> prefix.any { name.equals(it, ignoreCase = true) } }

    }

}
