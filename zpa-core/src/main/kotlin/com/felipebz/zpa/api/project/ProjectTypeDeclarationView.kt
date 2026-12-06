//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import java.util.*

/** A type declaration occurrence (standalone type, package type or package subtype). */
@ZpaExperimentalApi
public interface ProjectTypeDeclarationView : ProjectDeclarationView

/** The kind of a collection type. */
@ZpaExperimentalApi
public enum class ProjectCollectionKind { ASSOCIATIVE_ARRAY, NESTED_TABLE, VARRAY }

/** Type declaration whose extractor-retained shape may be known. */
@ZpaExperimentalApi
public interface ProjectShapedTypeView : ProjectTypeDeclarationView {
    /** Empty when the extractor retained no classification; this does not mean the type is invalid. */
    public val shape: Optional<ProjectTypeShape>

    /** Direct, unresolved collection element type; empty when absent or unsupported. */
    public val elementType: Optional<ProjectTypeReference>

    /**
     * The kind of a COLLECTION: `TABLE OF … INDEX BY` is an associative array, `TABLE OF` a nested table, `VARRAY` or
     * `VARYING ARRAY` a VARRAY. Empty for another shape, or when the extractor did not recognize the collection's head.
     */
    public val collectionKind: Optional<ProjectCollectionKind>
}

/** Standalone (schema-level) `CREATE TYPE` declaration. */
@ZpaExperimentalApi
public interface ProjectStandaloneTypeView : ProjectShapedTypeView {
    /**
     * Runtime-unmodifiable attributes this declaration writes, in source order; empty unless the shape is OBJECT. A
     * subtype lists its own attributes only: an inherited one is its supertype's. Each [ProjectRecordFieldView.sourceRange]
     * starts at the attribute's name.
     */
    public val attributes: List<ProjectRecordFieldView>

    /**
     * False when an attribute could not be extracted, or when conditional-compilation text the configured settings do
     * not decide lies in the declaration: [attributes] may then not be those Oracle compiles. `ALTER TYPE` is not
     * reflected here: see [ProjectSnapshot.isAttributeListAltered].
     */
    public val attributesComplete: Boolean

    /**
     * The methods this declaration writes, constructors included, in source order; a subtype lists its own methods
     * only. Each one's [ProjectTypeMethodView.ordinal] is its position here.
     */
    public val methods: List<ProjectTypeMethodView>
}

/** Package specification TYPE declaration. */
@ZpaExperimentalApi
public interface ProjectPackageTypeView : ProjectShapedTypeView {
    public val owner: ProjectQualifiedName
    public val localName: ProjectIdentifier

    /** Runtime-unmodifiable fields in source order; empty unless the shape is RECORD. */
    public val recordFields: List<ProjectRecordFieldView>
}

/** Package specification SUBTYPE declaration; the base remains unresolved syntax. */
@ZpaExperimentalApi
public interface ProjectSubtypeView : ProjectTypeDeclarationView {
    public val owner: ProjectQualifiedName
    public val localName: ProjectIdentifier
    public val baseType: ProjectTypeReference
}

/** One retained record field. [ordinal] is zero-based. */
@ZpaExperimentalApi
public interface ProjectRecordFieldView {
    public val name: ProjectIdentifier
    public val ordinal: Int
    public val typeRef: ProjectTypeReference
    public val sourceRange: ProjectSourceRange
}
