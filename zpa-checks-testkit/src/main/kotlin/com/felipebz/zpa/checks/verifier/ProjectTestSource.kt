//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks.verifier

/** A source file participating in a project-aware check verification. */
public class ProjectTestSource(
    public val fileName: String,
    public val contents: String
)
