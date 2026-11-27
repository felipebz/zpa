//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.utils.log

public interface Logger {

    public fun trace(msg: String)

    public fun trace(msg: String, vararg args: Any?)

    public fun debug(msg: String)

    public fun debug(msg: String, vararg args: Any?)

    public fun info(msg: String)

    public fun info(msg: String, vararg args: Any?)

    public fun warn(msg: String)

    public fun warn(msg: String, vararg args: Any?)

    public fun error(msg: String)

    public fun error(msg: String, vararg args: Any?)

}
