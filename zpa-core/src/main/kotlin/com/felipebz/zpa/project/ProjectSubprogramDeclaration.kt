//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

public enum class ParameterMode {
    IN,
    OUT,
    IN_OUT
}

public data class ProjectParameter(
    val name: OracleIdentifier,
    val ordinal: Int,
    val mode: ParameterMode,
    val nocopy: Boolean,
    val typeRef: TypeRef,
    val defaultPresent: Boolean,
    val sourceRange: SourceRange
) {
    init {
        require(ordinal > 0) { "Parameter ordinals are one-based" }
    }
}

public class ParameterOverloadIdentity(
    public val name: OracleIdentifier,
    public val typeKey: String
) {
    override fun equals(other: Any?): Boolean = other is ParameterOverloadIdentity &&
        name == other.name && typeKey == other.typeKey

    override fun hashCode(): Int = 31 * name.hashCode() + typeKey.hashCode()

    override fun toString(): String = "$name:$typeKey"
}

public class ParameterHeaderIdentity(
    public val name: OracleIdentifier,
    public val mode: ParameterMode,
    public val typeKey: String
) {
    override fun equals(other: Any?): Boolean = other is ParameterHeaderIdentity &&
        name == other.name && mode == other.mode && typeKey == other.typeKey

    override fun hashCode(): Int = 31 * (31 * name.hashCode() + mode.hashCode()) + typeKey.hashCode()

    override fun toString(): String = "$name:$mode:$typeKey"
}

/** Identity of a callable overload candidate. Oracle does not overload by mode or return type. */
public class SubprogramOverloadIdentity(
    public val kind: ProjectDeclarationKind,
    public val name: QualifiedName,
    parameters: List<ParameterOverloadIdentity>
) {
    public val parameters: List<ParameterOverloadIdentity> = immutableList(parameters)

    override fun equals(other: Any?): Boolean = other is SubprogramOverloadIdentity &&
        kind == other.kind && name == other.name && parameters == other.parameters

    override fun hashCode(): Int = 31 * (31 * kind.hashCode() + name.hashCode()) + parameters.hashCode()

    override fun toString(): String = "$kind:$name(${parameters.joinToString(",")})"
}

/** Identity used to correlate a specification declaration with its implementation header. */
public class SubprogramHeaderIdentity(
    public val overload: SubprogramOverloadIdentity,
    parameters: List<ParameterHeaderIdentity>,
    public val returnTypeKey: String?
) {
    public val parameters: List<ParameterHeaderIdentity> = immutableList(parameters)

    override fun equals(other: Any?): Boolean = other is SubprogramHeaderIdentity &&
        overload == other.overload && parameters == other.parameters && returnTypeKey == other.returnTypeKey

    override fun hashCode(): Int = 31 * (31 * overload.hashCode() + parameters.hashCode()) + (returnTypeKey?.hashCode() ?: 0)

    override fun toString(): String = "$overload[${parameters.joinToString(",")},return=$returnTypeKey]"
}

public sealed interface PackageSubprogramDeclaration : ProjectDeclaration {
    public val owner: QualifiedName
    public val name: OracleIdentifier
    public val parameters: List<ProjectParameter>

    /** Stable overload identity; excludes mode, NOCOPY, defaults, and function return type. */
    public fun overloadIdentity(): SubprogramOverloadIdentity = SubprogramOverloadIdentity(
        kind,
        owner.append(name),
        parameters.map { ParameterOverloadIdentity(it.name, it.typeRef.structuralKey()) }
    )

    /** Header-correlation identity; excludes NOCOPY and defaults but includes parameter mode. */
    public fun headerIdentity(): SubprogramHeaderIdentity = SubprogramHeaderIdentity(
        overloadIdentity(),
        parameters.map { ParameterHeaderIdentity(it.name, it.mode, it.typeRef.headerIdentityKey()) },
        (this as? PackageFunctionDeclaration)?.returnType?.headerIdentityKey()
    )
}

public class PackageProcedureDeclaration(
    override val owner: QualifiedName,
    override val name: OracleIdentifier,
    parameters: List<ProjectParameter>,
    override val fileId: FileId,
    override val sourceRange: SourceRange,
    override val role: DeclarationRole = DeclarationRole.SPECIFICATION
) : PackageSubprogramDeclaration {
    override val parameters: List<ProjectParameter> = immutableList(parameters)
    override val kind: ProjectDeclarationKind = ProjectDeclarationKind.PACKAGE_PROCEDURE
    init {
        require(role == DeclarationRole.SPECIFICATION || role == DeclarationRole.BODY)
    }

    override fun equals(other: Any?): Boolean = other is PackageProcedureDeclaration &&
        owner == other.owner && name == other.name && parameters == other.parameters &&
        fileId == other.fileId && sourceRange == other.sourceRange && role == other.role

    override fun hashCode(): Int = listOf(owner, name, parameters, fileId, sourceRange, role).hashCode()

    override fun toString(): String = "PackageProcedureDeclaration($owner.$name, $parameters, $fileId, $sourceRange)"
}

public class PackageFunctionDeclaration(
    override val owner: QualifiedName,
    override val name: OracleIdentifier,
    parameters: List<ProjectParameter>,
    public val returnType: TypeRef,
    override val fileId: FileId,
    override val sourceRange: SourceRange,
    override val role: DeclarationRole = DeclarationRole.SPECIFICATION,
    public val deterministic: Boolean = false
) : PackageSubprogramDeclaration {
    override val parameters: List<ProjectParameter> = immutableList(parameters)
    override val kind: ProjectDeclarationKind = ProjectDeclarationKind.PACKAGE_FUNCTION
    init {
        require(role == DeclarationRole.SPECIFICATION || role == DeclarationRole.BODY)
    }

    override fun equals(other: Any?): Boolean = other is PackageFunctionDeclaration &&
        owner == other.owner && name == other.name && parameters == other.parameters &&
        returnType == other.returnType && fileId == other.fileId && sourceRange == other.sourceRange &&
        role == other.role && deterministic == other.deterministic

    override fun hashCode(): Int = listOf(owner, name, parameters, returnType, fileId, sourceRange, role, deterministic).hashCode()

    override fun toString(): String = "PackageFunctionDeclaration($owner.$name, $parameters, $returnType, $fileId, $sourceRange, deterministic=$deterministic)"
}

/**
 * A standalone `CREATE PROCEDURE`. The name is kept exactly as written (one or two segments); a
 * leading segment is never interpreted as a package owner or inferred schema.
 */
public class StandaloneProcedureDeclaration(
    public val name: QualifiedName,
    parameters: List<ProjectParameter>,
    override val fileId: FileId,
    override val sourceRange: SourceRange
) : ProjectDeclaration {
    public val parameters: List<ProjectParameter> = immutableList(parameters)
    override val kind: ProjectDeclarationKind = ProjectDeclarationKind.STANDALONE_PROCEDURE
    override val role: DeclarationRole = DeclarationRole.STANDALONE

    override fun equals(other: Any?): Boolean = other is StandaloneProcedureDeclaration &&
        name == other.name && parameters == other.parameters &&
        fileId == other.fileId && sourceRange == other.sourceRange

    override fun hashCode(): Int = listOf(name, parameters, fileId, sourceRange).hashCode()

    override fun toString(): String = "StandaloneProcedureDeclaration($name, $parameters, $fileId, $sourceRange)"
}

/** A standalone `CREATE FUNCTION`; same naming rules as [StandaloneProcedureDeclaration]. */
public class StandaloneFunctionDeclaration(
    public val name: QualifiedName,
    parameters: List<ProjectParameter>,
    public val returnType: TypeRef,
    override val fileId: FileId,
    override val sourceRange: SourceRange,
    public val deterministic: Boolean = false
) : ProjectDeclaration {
    public val parameters: List<ProjectParameter> = immutableList(parameters)
    override val kind: ProjectDeclarationKind = ProjectDeclarationKind.STANDALONE_FUNCTION
    override val role: DeclarationRole = DeclarationRole.STANDALONE

    override fun equals(other: Any?): Boolean = other is StandaloneFunctionDeclaration &&
        name == other.name && parameters == other.parameters && returnType == other.returnType &&
        fileId == other.fileId && sourceRange == other.sourceRange && deterministic == other.deterministic

    override fun hashCode(): Int = listOf(name, parameters, returnType, fileId, sourceRange, deterministic).hashCode()

    override fun toString(): String =
        "StandaloneFunctionDeclaration($name, $parameters, $returnType, $fileId, $sourceRange, deterministic=$deterministic)"
}
