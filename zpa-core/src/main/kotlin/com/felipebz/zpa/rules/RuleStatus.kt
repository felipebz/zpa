//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.rules

public enum class RuleStatus {
    BETA, DEPRECATED, READY, REMOVED;

    public companion object {
        public fun defaultStatus(): RuleStatus {
            return READY
        }
    }
}
