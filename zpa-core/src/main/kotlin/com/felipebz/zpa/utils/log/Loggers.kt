//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.utils.log

public abstract class Loggers {

    protected abstract fun getLogger(name: String): Logger

    public companion object {
        public var factory: Loggers = ZpaLoggers()

        public fun getLogger(name: Class<*>): Logger {
            return factory.getLogger(name.name)
        }
    }

}
