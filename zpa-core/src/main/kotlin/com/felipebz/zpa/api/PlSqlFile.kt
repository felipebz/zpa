//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api

import java.nio.file.Path

public interface PlSqlFile {

    public fun contents(): String

    public fun fileName(): String

    public fun path(): Path

    public fun type(): Type

    public enum class Type {
        MAIN, TEST
    }

}
