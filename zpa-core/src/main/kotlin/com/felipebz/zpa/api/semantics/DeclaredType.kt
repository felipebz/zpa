//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.semantics

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.ProjectExternalTypeDescription
import com.felipebz.zpa.api.project.ProjectQualifiedName
import com.felipebz.zpa.api.project.ProjectTypeDeclarationView
import com.felipebz.zpa.api.project.ProjectTypeReference

/**
 * What a written datatype declares, following subtypes and `%TYPE` anchors to where they end, as the local name
 * resolution and, for declarations in other files, the prepared project decide it. [Unknown] is never a proof.
 *
 * Every answer carries the [category] of a value of the type: the [ValueCategory] the same walk gives, also for
 * [Unknown] and [Unavailable] answers.
 */
@ZpaExperimentalApi
public sealed interface DeclaredType {
    /** The category of a value of this type, from the same walk as the answer. */
    public val category: ValueCategory

    /**
     * A predefined type. [name] is its words upper-cased and without constraints (`VARCHAR2`, `TIMESTAMP WITH TIME ZONE`,
     * `INTERVAL DAY TO SECOND`). [constraints] are those that apply to the declaration: the ones written at the nearest
     * use along its subtypes and `%TYPE` anchors that writes any (`s_vc(20)` of a subtype `s_vc`, which replace a
     * constrained subtype's own), else the predefined type's. One that cannot be decided is
     * [WrittenTypeConstraint.Unknown]; a null one is written nowhere along the chain.
     */
    public class BuiltIn(public val name: String, public val constraints: WrittenTypeConstraints, override val category: ValueCategory) : DeclaredType {
        override fun equals(other: Any?): Boolean = other is BuiltIn && name == other.name && constraints == other.constraints

        override fun hashCode(): Int = name.hashCode() * 31 + constraints.hashCode()

        override fun toString(): String = "BuiltIn($name$constraints)"
    }

    /**
     * A record type of this file: its [declaration] and its [fields] in written order, each with the declaration
     * `fieldBinding` gives for it.
     */
    public class Record(public val declaration: NameDeclaration, fields: List<DeclaredField>, override val category: ValueCategory) : DeclaredType {
        public val fields: List<DeclaredField> = fields.toList()

        override fun equals(other: Any?): Boolean = other is Record && declaration == other.declaration && fields == other.fields

        override fun hashCode(): Int = declaration.hashCode() * 31 + fields.hashCode()

        override fun toString(): String = "Record($declaration)"
    }

    /**
     * A collection type of this file: its [declaration], [kind], and the `DATATYPE` node of its element, which this query
     * describes in turn. [element] is null when the element's node is not in the tree this was asked from.
     */
    public class Collection(
        public val declaration: NameDeclaration, public val kind: CollectionKind?, public val element: AstNode?, override val category: ValueCategory
    ) : DeclaredType {
        override fun equals(other: Any?): Boolean = other is Collection && declaration == other.declaration && kind == other.kind && element === other.element

        override fun hashCode(): Int = declaration.hashCode() * 31 + (kind?.hashCode() ?: 0)

        override fun toString(): String = "Collection($declaration, ${kind ?: "?"})"
    }

    /** Another declaration of this file whose shape this query does not describe: a REF CURSOR type, or a cursor's row. */
    public class OtherLocal(public val declaration: NameDeclaration, override val category: ValueCategory) : DeclaredType {
        override fun equals(other: Any?): Boolean = other is OtherLocal && declaration == other.declaration

        override fun hashCode(): Int = declaration.hashCode()

        override fun toString(): String = "OtherLocal($declaration)"
    }

    /** A type declared in another file of the project, or at schema level: the [declaration] its [description] reaches. */
    public class Project(
        public val declaration: ProjectTypeDeclarationView, public val description: ProjectExternalTypeDescription, override val category: ValueCategory
    ) : DeclaredType {
        override fun equals(other: Any?): Boolean = other is Project && declaration.id == other.declaration.id

        override fun hashCode(): Int = declaration.id.hashCode()

        override fun toString(): String = "Project(${declaration.qualifiedName})"
    }

    /**
     * A `%ROWTYPE`, or a `%TYPE` of a column, of the relation [name] written before the anchor; a `%TYPE` of a field of
     * a package value declared as a relation's `%ROWTYPE` is that column's (`pk.g_cust.name%TYPE` gives
     * `customer.name%TYPE` when `g_cust` is a `customer%ROWTYPE`). [description] is the project's reading of it, with the
     * scan's external metadata when it has any; without metadata the relation's columns are not known here.
     */
    public class Anchored(
        public val anchor: ProjectTypeReference.Anchor, public val name: ProjectQualifiedName, public val description: ProjectExternalTypeDescription,
        override val category: ValueCategory
    ) : DeclaredType {
        override fun equals(other: Any?): Boolean = other is Anchored && anchor == other.anchor && name == other.name

        override fun hashCode(): Int = anchor.hashCode() * 31 + name.hashCode()

        override fun toString(): String = "Anchored($name%$anchor)"
    }

    /** Not decided; [reasons] says what the analysis could not see. Never a proof. */
    public class Unknown(reasons: Set<Uncertainty>, override val category: ValueCategory) : DeclaredType {
        public val reasons: Set<Uncertainty> = reasons.toSet()

        override fun equals(other: Any?): Boolean = other is Unknown && reasons == other.reasons

        override fun hashCode(): Int = reasons.hashCode()

        override fun toString(): String = "Unknown$reasons"
    }

    /** No evidence: the file was not analyzed, or the node is not a datatype or a type name this query covers. */
    public class Unavailable(public val reason: Unavailability, override val category: ValueCategory = ValueCategory.Unavailable(reason)) : DeclaredType {
        override fun equals(other: Any?): Boolean = other is Unavailable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unavailable($reason)"
    }
}
