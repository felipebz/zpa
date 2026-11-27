//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/**
 * Read-only view of one indexed declaration occurrence. Output contract only: views are not
 * cached, so use [id] (not object identity) to compare occurrences.
 */
@ZpaExperimentalApi
public interface ProjectDeclarationView {
    public val id: ProjectDeclarationId
    public val kind: ProjectDeclarationKind
    public val role: ProjectDeclarationRole

    /** Full qualified name as indexed (package members include their owner). */
    public val qualifiedName: ProjectQualifiedName
    public val fileId: String
    public val sourceRange: ProjectSourceRange
}
