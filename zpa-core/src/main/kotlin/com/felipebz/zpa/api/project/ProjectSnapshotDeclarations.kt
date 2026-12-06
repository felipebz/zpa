//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.*
import java.util.*
import com.felipebz.zpa.project.ProjectCollectionKind as FactCollectionKind
import com.felipebz.zpa.project.ProjectDeclarationKind as FactKind
import com.felipebz.zpa.project.ProjectTypeShape as FactShape

/** Projects public declaration views from canonical index occurrences. */
@OptIn(ZpaExperimentalApi::class)
internal object ProjectSnapshotDeclarations {
    @JvmSynthetic
    fun views(scope: ProjectSnapshotScope, occurrences: List<IndexedDeclaration>): List<ProjectDeclarationView> =
        immutableList(occurrences.map { view(scope, it) })

    @JvmSynthetic
    fun occurrencesFor(index: ProjectSymbolIndex, fileId: String): List<IndexedDeclaration> =
        // Blank IDs cannot name a file (they are rejected at preparation), so nothing matches.
        if (fileId.isBlank()) emptyList() else index.occurrencesFor(FileId(fileId))

    private fun view(scope: ProjectSnapshotScope, occurrence: IndexedDeclaration): ProjectDeclarationView =
        ProjectDeclarationId.create(scope, occurrence.fileId.value, occurrence.ordinal).let { id ->
            when (val fact = occurrence.declaration) {
                is StandaloneTypeDeclaration -> BackedStandaloneTypeView(id, fact)
                is PackageTypeDeclaration -> BackedPackageTypeView(id, fact)
                is PackageSubtypeDeclaration -> BackedSubtypeView(id, fact)
                is PackageProcedureDeclaration -> BackedPackageProcedureView(id, fact)
                is PackageFunctionDeclaration -> BackedPackageFunctionView(id, fact)
                is StandaloneProcedureDeclaration -> BackedStandaloneProcedureView(id, fact)
                is StandaloneFunctionDeclaration -> BackedStandaloneFunctionView(id, fact)
                is PackageValueDeclaration -> BackedPackageValueView(id, fact)
                is PackageExceptionDeclaration -> BackedPackageExceptionView(id, fact)
                is PackageCursorDeclaration -> BackedPackageCursorView(id, fact)
                else -> BackedDeclarationView(id, fact)
            }
        }

    /** Retains only the issued ID and the authoritative fact; never the snapshot or index. */
    private open class BackedDeclarationView(
        override val id: ProjectDeclarationId,
        fact: ProjectDeclaration
    ) : ProjectDeclarationView {
        private val fact: ProjectDeclaration = fact

        override val kind: ProjectDeclarationKind
            get() = when (fact.kind) {
            FactKind.PACKAGE -> ProjectDeclarationKind.PACKAGE
            FactKind.PACKAGE_BODY -> ProjectDeclarationKind.PACKAGE_BODY
            FactKind.STANDALONE_TYPE -> ProjectDeclarationKind.STANDALONE_TYPE
            FactKind.PACKAGE_TYPE -> ProjectDeclarationKind.PACKAGE_TYPE
            FactKind.PACKAGE_SUBTYPE -> ProjectDeclarationKind.PACKAGE_SUBTYPE
            FactKind.PACKAGE_PROCEDURE -> ProjectDeclarationKind.PACKAGE_PROCEDURE
            FactKind.PACKAGE_FUNCTION -> ProjectDeclarationKind.PACKAGE_FUNCTION
            FactKind.SEQUENCE -> ProjectDeclarationKind.SEQUENCE
            FactKind.STANDALONE_PROCEDURE -> ProjectDeclarationKind.STANDALONE_PROCEDURE
            FactKind.STANDALONE_FUNCTION -> ProjectDeclarationKind.STANDALONE_FUNCTION
            FactKind.PACKAGE_VARIABLE -> ProjectDeclarationKind.PACKAGE_VARIABLE
            FactKind.PACKAGE_CONSTANT -> ProjectDeclarationKind.PACKAGE_CONSTANT
            FactKind.PACKAGE_EXCEPTION -> ProjectDeclarationKind.PACKAGE_EXCEPTION
            FactKind.PACKAGE_CURSOR -> ProjectDeclarationKind.PACKAGE_CURSOR
        }

        override val role: ProjectDeclarationRole
            get() = when (fact.role) {
            DeclarationRole.SPECIFICATION -> ProjectDeclarationRole.SPECIFICATION
            DeclarationRole.BODY -> ProjectDeclarationRole.BODY
            DeclarationRole.STANDALONE -> ProjectDeclarationRole.STANDALONE
        }

        override val qualifiedName: ProjectQualifiedName
            get() = ProjectQualifiedName.wrap(fact.qualifiedName())

        override val fileId: String get() = fact.fileId.value

        override val sourceRange: ProjectSourceRange get() = fact.sourceRange.toPublic()

        override fun toString() = "$kind $qualifiedName [$id]"
    }

    private class BackedStandaloneTypeView(id: ProjectDeclarationId, fact: StandaloneTypeDeclaration) :
        BackedDeclarationView(id, fact), ProjectStandaloneTypeView {
        override val shape: Optional<ProjectTypeShape> = fact.shape.toPublicShape()
        override val elementType: Optional<ProjectTypeReference> = fact.elementType.toPublicReference()
        override val collectionKind: Optional<ProjectCollectionKind> = fact.collectionKind.toPublicKind()
        override val attributes: List<ProjectRecordFieldView> =
            immutableList(fact.attributes.map { BackedRecordFieldView(it) })
        override val attributesComplete: Boolean = fact.attributesComplete && !fact.conditional
        override val methods: List<ProjectTypeMethodView> =
            immutableList(fact.methods.mapIndexed { ordinal, method -> BackedTypeMethodView(id, ordinal, method) })
    }

    private class BackedTypeMethodView(
        override val declaringType: ProjectDeclarationId,
        override val ordinal: Int,
        private val method: ProjectTypeMethod
    ) : ProjectTypeMethodView {
        override val name: ProjectIdentifier get() = ProjectIdentifier.wrap(method.name)
        override val methodKind: ProjectTypeMethodKind
            get() = when (method.methodKind) {
                ProjectMethodKind.MEMBER -> ProjectTypeMethodKind.MEMBER
                ProjectMethodKind.STATIC -> ProjectTypeMethodKind.STATIC
                ProjectMethodKind.CONSTRUCTOR -> ProjectTypeMethodKind.CONSTRUCTOR
                ProjectMethodKind.MAP -> ProjectTypeMethodKind.MAP
                ProjectMethodKind.ORDER -> ProjectTypeMethodKind.ORDER
            }
        override val isFunction: Boolean get() = method.isFunction
        override val parameters: List<ProjectParameterView> = method.parameters.toParameterViews()
        override val returnType: Optional<ProjectTypeReference> get() = method.returnType.toPublicReference()
        override val sourceRange: ProjectSourceRange get() = method.sourceRange.toPublic()

        override fun equals(other: Any?): Boolean = other is ProjectTypeMethodView && declaringType == other.declaringType && ordinal == other.ordinal

        override fun hashCode(): Int = declaringType.hashCode() * 31 + ordinal

        override fun toString() = "$methodKind $name#$ordinal [$declaringType]"
    }

    private class BackedPackageTypeView(id: ProjectDeclarationId, private val typeFact: PackageTypeDeclaration) :
        BackedDeclarationView(id, typeFact), ProjectPackageTypeView {
        override val shape: Optional<ProjectTypeShape> = typeFact.shape.toPublicShape()
        override val elementType: Optional<ProjectTypeReference> = typeFact.elementType.toPublicReference()
        override val collectionKind: Optional<ProjectCollectionKind> = typeFact.collectionKind.toPublicKind()
        override val owner: ProjectQualifiedName get() = ProjectQualifiedName.wrap(typeFact.owner)
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(typeFact.name)
        override val recordFields: List<ProjectRecordFieldView> =
            immutableList(typeFact.recordFields.map { BackedRecordFieldView(it) })
    }

    private class BackedSubtypeView(id: ProjectDeclarationId, private val subtypeFact: PackageSubtypeDeclaration) :
        BackedDeclarationView(id, subtypeFact), ProjectSubtypeView {
        override val owner: ProjectQualifiedName get() = ProjectQualifiedName.wrap(subtypeFact.owner)
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(subtypeFact.name)
        override val baseType: ProjectTypeReference get() = ProjectTypeReference.from(subtypeFact.baseType)
    }

    private class BackedPackageProcedureView(id: ProjectDeclarationId, private val procedure: PackageProcedureDeclaration) :
        BackedDeclarationView(id, procedure), ProjectPackageSubprogramView {
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(procedure.name)
        override val packageOwner: ProjectQualifiedName get() = ProjectQualifiedName.wrap(procedure.owner)
        override val parameters: List<ProjectParameterView> = procedure.parameters.toParameterViews()
    }

    private class BackedPackageFunctionView(id: ProjectDeclarationId, private val function: PackageFunctionDeclaration) :
        BackedDeclarationView(id, function), ProjectPackageSubprogramView, ProjectFunctionView {
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(function.name)
        override val packageOwner: ProjectQualifiedName get() = ProjectQualifiedName.wrap(function.owner)
        override val parameters: List<ProjectParameterView> = function.parameters.toParameterViews()
        override val returnType: ProjectTypeReference get() = ProjectTypeReference.from(function.returnType)
        override val isDeterministic: Boolean get() = function.deterministic
    }

    private class BackedPackageValueView(id: ProjectDeclarationId, private val valueFact: PackageValueDeclaration) :
        BackedDeclarationView(id, valueFact), ProjectPackageValueView {
        override val owner: ProjectQualifiedName get() = ProjectQualifiedName.wrap(valueFact.owner)
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(valueFact.name)
        override val isConstant: Boolean get() = valueFact.constant
        override val typeRef: ProjectTypeReference get() = ProjectTypeReference.from(valueFact.typeRef)
    }

    private class BackedPackageExceptionView(id: ProjectDeclarationId, private val exceptionFact: PackageExceptionDeclaration) :
        BackedDeclarationView(id, exceptionFact), ProjectPackageExceptionView {
        override val owner: ProjectQualifiedName get() = ProjectQualifiedName.wrap(exceptionFact.owner)
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(exceptionFact.name)
    }

    private class BackedPackageCursorView(id: ProjectDeclarationId, private val cursorFact: PackageCursorDeclaration) :
        BackedDeclarationView(id, cursorFact), ProjectPackageCursorView {
        override val owner: ProjectQualifiedName get() = ProjectQualifiedName.wrap(cursorFact.owner)
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(cursorFact.name)
        override val parameters: List<ProjectParameterView> = cursorFact.parameters.toParameterViews()
        override val returnType: Optional<ProjectTypeReference> = cursorFact.returnType.toPublicReference()
        override val selectList: Optional<List<ProjectSelectItemView>> = Optional.ofNullable(cursorFact.selectList).map { list ->
            immutableList(list.items.mapIndexed { ordinal, item -> BackedSelectItemView(ordinal, item) })
        }
    }

    private class BackedSelectItemView(override val ordinal: Int, private val item: SelectItem) : ProjectSelectItemView {
        override val name: Optional<ProjectIdentifier> get() = Optional.ofNullable(item.name).map { ProjectIdentifier.wrap(it) }
        override val sourceRange: ProjectSourceRange get() = item.range.toPublic()
    }

    /** Standalone callables are never package members: no `packageOwner`, no schema inference. */
    private class BackedStandaloneProcedureView(id: ProjectDeclarationId, private val procedure: StandaloneProcedureDeclaration) :
        BackedDeclarationView(id, procedure), ProjectSubprogramView {
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(procedure.name.last)
        override val parameters: List<ProjectParameterView> = procedure.parameters.toParameterViews()
    }

    private class BackedStandaloneFunctionView(id: ProjectDeclarationId, private val function: StandaloneFunctionDeclaration) :
        BackedDeclarationView(id, function), ProjectFunctionView {
        override val localName: ProjectIdentifier get() = ProjectIdentifier.wrap(function.name.last)
        override val parameters: List<ProjectParameterView> = function.parameters.toParameterViews()
        override val returnType: ProjectTypeReference get() = ProjectTypeReference.from(function.returnType)
        override val isDeterministic: Boolean get() = function.deterministic
    }

    private fun List<ProjectParameter>.toParameterViews(): List<ProjectParameterView> =
        immutableList(map { BackedParameterView(it) })

    private class BackedParameterView(private val parameter: ProjectParameter) : ProjectParameterView {
        override val name: ProjectIdentifier get() = ProjectIdentifier.wrap(parameter.name)
        override val ordinal: Int get() = parameter.ordinal
        override val mode: ProjectParameterMode
            get() = when (parameter.mode) {
                ParameterMode.IN -> ProjectParameterMode.IN
                ParameterMode.OUT -> ProjectParameterMode.OUT
                ParameterMode.IN_OUT -> ProjectParameterMode.IN_OUT
            }
        override val isNocopy: Boolean get() = parameter.nocopy
        override val typeRef: ProjectTypeReference get() = ProjectTypeReference.from(parameter.typeRef)
        override val isDefaultPresent: Boolean get() = parameter.defaultPresent
        override val sourceRange: ProjectSourceRange get() = parameter.sourceRange.toPublic()
    }

    private class BackedRecordFieldView(private val fieldFact: ProjectRecordField) : ProjectRecordFieldView {
        override val name: ProjectIdentifier get() = ProjectIdentifier.wrap(fieldFact.name)
        override val ordinal: Int get() = fieldFact.ordinal
        override val typeRef: ProjectTypeReference get() = ProjectTypeReference.from(fieldFact.typeRef)
        override val sourceRange: ProjectSourceRange get() = fieldFact.sourceRange.toPublic()
    }

    private fun TypeRef?.toPublicReference(): Optional<ProjectTypeReference> =
        Optional.ofNullable(this?.let { ProjectTypeReference.from(it) })

    private fun FactCollectionKind?.toPublicKind(): Optional<ProjectCollectionKind> = Optional.ofNullable(
        when (this) {
            null -> null
            FactCollectionKind.ASSOCIATIVE_ARRAY -> ProjectCollectionKind.ASSOCIATIVE_ARRAY
            FactCollectionKind.NESTED_TABLE -> ProjectCollectionKind.NESTED_TABLE
            FactCollectionKind.VARRAY -> ProjectCollectionKind.VARRAY
        }
    )

    private fun FactShape?.toPublicShape(): Optional<ProjectTypeShape> = Optional.ofNullable(
        when (this) {
            null -> null
            FactShape.RECORD -> ProjectTypeShape.RECORD
            FactShape.OBJECT -> ProjectTypeShape.OBJECT
            FactShape.COLLECTION -> ProjectTypeShape.COLLECTION
            FactShape.REF_CURSOR -> ProjectTypeShape.REF_CURSOR
        }
    )
}

@OptIn(ZpaExperimentalApi::class)
@JvmSynthetic
internal fun SourceRange.toPublic() = ProjectSourceRange.create(fileId.value, startLine, startColumn, endLine, endColumn)
