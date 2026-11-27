//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/** Reusable callable signature facet; carries no package membership. */
@ZpaExperimentalApi
public interface ProjectSubprogramView : ProjectDeclarationView {
    public val localName: ProjectIdentifier

    /** Runtime-unmodifiable formals in declaration order. */
    public val parameters: List<ProjectParameterView>
}

/** Function facet: return type syntax and retained DETERMINISTIC metadata. */
@ZpaExperimentalApi
public interface ProjectFunctionView : ProjectSubprogramView {
    public val returnType: ProjectTypeReference

    /** Retained metadata only; body declarations are not populated with it by the extractor. */
    public val isDeterministic: Boolean
}

/** Package membership facet; [packageOwner] is the declaring package as retained by the fact. */
@ZpaExperimentalApi
public interface ProjectPackageSubprogramView : ProjectSubprogramView {
    public val packageOwner: ProjectQualifiedName
}

/** One retained formal parameter. [ordinal] is one-based; no default expression is exposed. */
@ZpaExperimentalApi
public interface ProjectParameterView {
    public val name: ProjectIdentifier
    public val ordinal: Int
    public val mode: ProjectParameterMode
    public val isNocopy: Boolean
    public val typeRef: ProjectTypeReference
    public val isDefaultPresent: Boolean
    public val sourceRange: ProjectSourceRange
}

@ZpaExperimentalApi
public enum class ProjectParameterMode {
    IN,
    OUT,
    IN_OUT
}
