//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.metadata

import com.felipebz.zpa.api.project.ProjectCallResolution
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.OracleIdentifier

/**
 * The Oracle Forms built-ins whose result has one documented type whatever their arguments, with that PL/SQL type. A
 * declaration of the file or of the project that takes the name comes first, and SQL never calls a Forms built-in.
 */
internal object FormsBuiltIns {
    private val RESULTS = mapOf(
        // The value of the named variable, as text.
        "NAME_IN" to "VARCHAR2",
        "GET_ITEM_PROPERTY" to "VARCHAR2",
        "GET_BLOCK_PROPERTY" to "VARCHAR2",
        "GET_FORM_PROPERTY" to "VARCHAR2",
        "GET_APPLICATION_PROPERTY" to "VARCHAR2",
        // The constant of the button the operator selected.
        "SHOW_ALERT" to "NUMBER",
        "FORM_SUCCESS" to "BOOLEAN",
        "FORM_FAILURE" to "BOOLEAN",
        "FORM_FATAL" to "BOOLEAN",
        "ID_NULL" to "BOOLEAN",
        "CHECKBOX_CHECKED" to "BOOLEAN"
    )

    /** The built-ins that take no argument, written without parentheses. */
    private val PARAMETERLESS = setOf("FORM_SUCCESS", "FORM_FAILURE", "FORM_FATAL")

    /** The structural answers that leave a name to the built-in: no declaration of the project takes it. */
    private val NOT_IN_PROJECT = setOf(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT, ProjectCallResolution.Status.NOT_PREPARED)

    /** The PL/SQL type of the result of the built-in [name], written with parentheses when [called]; null for any other name. */
    fun result(name: OracleIdentifier, called: Boolean): String? =
        RESULTS[name.lookupName]?.takeIf { !name.quoted && (called || name.lookupName in PARAMETERLESS) }

    /** Whether the project's structural answer [status] for the call leaves its name to a built-in. */
    fun notInProject(status: ProjectCallResolution.Status?): Boolean = status in NOT_IN_PROJECT
}
