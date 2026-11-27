//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.annotations

@Retention
@Target(AnnotationTarget.CLASS, AnnotationTarget.FILE)
public annotation class ConstantRemediation(
        /**
         * Value of the remediation
         * @return e.g. "10min" or "2h"
         */
        val value: String)
