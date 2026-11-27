//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.immutableList

/**
 * Inventory of known declarations, not a resolution. Declarations are never ranked or
 * deduplicated. [Status.INCOMPLETE_INDEX] means preparation had failures, so absence or
 * uniqueness is not conclusive; known declarations are still returned. An empty inventory is
 * not proof that source is invalid Oracle code. All collections are runtime-unmodifiable.
 */
@ZpaExperimentalApi
public class ProjectInventory<T : ProjectDeclarationView> private constructor(
    public val status: Status,
    declarations: List<T>,
    failures: List<ProjectPreparationFailure>
) {
    public enum class Status {
        COMPLETE,
        INCOMPLETE_INDEX,
        NOT_PREPARED
    }

    public val declarations: List<T>
    public val failures: List<ProjectPreparationFailure>

    init {
        when (status) {
            Status.COMPLETE -> require(failures.isEmpty()) { "COMPLETE inventories carry no failures" }
            Status.INCOMPLETE_INDEX -> require(failures.isNotEmpty()) { "INCOMPLETE_INDEX requires failure evidence" }
            Status.NOT_PREPARED ->
                require(declarations.isEmpty() && failures.isEmpty()) { "NOT_PREPARED inventories are empty" }
        }
        this.declarations = immutableList(declarations)
        this.failures = immutableList(failures)
    }

    internal companion object {
        @JvmSynthetic
        fun <T : ProjectDeclarationView> of(
            declarations: List<T>,
            failures: List<ProjectPreparationFailure>
        ): ProjectInventory<T> = ProjectInventory(
            if (failures.isEmpty()) Status.COMPLETE else Status.INCOMPLETE_INDEX,
            declarations,
            failures
        )

        @JvmSynthetic
        fun <T : ProjectDeclarationView> notPrepared(): ProjectInventory<T> =
            ProjectInventory(Status.NOT_PREPARED, emptyList(), emptyList())
    }
}
