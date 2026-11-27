//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

public fun interface ZpaActiveRules {
    public fun findByRepository(repository: String): Collection<ZpaActiveRule>
}
