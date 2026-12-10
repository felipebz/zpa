//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

import java.util.Collections
import java.util.IdentityHashMap

/**
 * The kinds of schema object whose creation and removal a file's statements decide. Types, functions, procedures,
 * packages and tables share one namespace per schema (the name of one is taken for the others); a package body has its
 * own. A type body gives no fact, so it is not followed.
 */
internal enum class SchemaObjectKind(val sharesNamespace: Boolean) {
    TYPE(true),
    FUNCTION(true),
    PROCEDURE(true),
    PACKAGE(true),
    PACKAGE_BODY(false),
    TABLE(true)
}

/** A statement of a file that creates or removes a schema object, in the order Oracle runs it. */
internal sealed interface FileStatement

/**
 * `CREATE` of [name]: [declarations] are the facts the statement gave the index, and [dependsOn] the types it names (a
 * type's attributes, element, supertype and method signatures, a table's columns and `OF` clause). [force] is
 * `CREATE OR REPLACE TYPE ... FORCE`. [incomplete] is `CREATE TYPE name;`, a type without a definition, which any later
 * creation of the type completes.
 */
internal class ObjectCreation(
    val kind: SchemaObjectKind,
    val name: QualifiedName,
    val orReplace: Boolean,
    val force: Boolean,
    val declarations: List<ProjectDeclaration>,
    val dependsOn: List<QualifiedName> = emptyList(),
    val incomplete: Boolean = false
) : FileStatement

/** `DROP` of [name]; [force] is `DROP TYPE ... FORCE`. */
internal class ObjectDrop(val kind: SchemaObjectKind, val name: QualifiedName, val force: Boolean) : FileStatement

/** The types a type declaration names: its attributes, element, supertype and the signatures of its methods. */
internal fun StandaloneTypeDeclaration.referencedTypes(): List<QualifiedName> = buildList {
    fun refer(ref: TypeRef?) {
        when (ref) {
            is NamedTypeRef -> add(ref.name)
            is RefTypeRef -> add(ref.name)
            else -> Unit
        }
    }
    refer(elementType)
    refer(supertype)
    attributes.forEach { refer(it.typeRef) }
    methods.forEach { method ->
        method.parameters.forEach { refer(it.typeRef) }
        refer(method.selfParameter?.typeRef)
        refer(method.returnType)
    }
}

/** The facts, by identity, of the creations of one file that its end state does not keep. */
internal class SupersededCreations(val declarations: Set<ProjectDeclaration>) {
    companion object {
        val NONE = SupersededCreations(emptySet())

        /**
         * Runs [statements] in order, as Oracle runs the file, in a schema whose objects are named [fileSchema] when
         * written without an owner, and returns the creations that are not in the database at the end:
         * - `CREATE OR REPLACE` of an object that exists replaces it, so the earlier creation is superseded;
         * - a plain `CREATE` of a name that is taken (by an object of any kind of the shared namespace) fails, so the
         *   later one is superseded;
         * - `DROP` removes the object, with the body of a package; a creation after it is the creation;
         * - replacing or dropping a type that a type or table created in the file names, and that is not dropped,
         *   fails unless `FORCE` is written, so the replacement (or the drop) has no effect.
         *
         * A table or a type that depends on another through a statement the extraction did not read is not known to
         * be a dependent.
         */
        fun of(statements: List<FileStatement>, fileSchema: OracleIdentifier?): SupersededCreations {
            if (statements.isEmpty()) return NONE
            val alive = HashMap<ObjectKey, ObjectCreation>()
            val superseded = ArrayList<ObjectCreation>()

            fun keyOf(kind: SchemaObjectKind, name: QualifiedName) =
                ObjectKey(kind.takeUnless { it.sharesNamespace }, if (name.segments.size == 2) name.segments.first() else fileSchema, name.last)

            fun hasDependents(type: ObjectCreation, key: ObjectKey) = alive.values.any { other ->
                other !== type && (other.kind == SchemaObjectKind.TYPE || other.kind == SchemaObjectKind.TABLE) &&
                    other.dependsOn.any { keyOf(SchemaObjectKind.TYPE, it) == key }
            }

            fun removable(current: ObjectCreation, key: ObjectKey, force: Boolean) =
                current.kind != SchemaObjectKind.TYPE || force || !hasDependents(current, key)

            fun completes(current: ObjectCreation, statement: ObjectCreation) =
                current.incomplete && !statement.incomplete && statement.kind == current.kind

            for (statement in statements) {
                when (statement) {
                    is ObjectCreation -> {
                        val key = keyOf(statement.kind, statement.name)
                        val current = alive[key]
                        if (current == null) {
                            alive[key] = statement
                        } else if (completes(current, statement) ||
                            statement.orReplace && statement.kind == current.kind && removable(current, key, statement.force)
                        ) {
                            superseded += current
                            alive[key] = statement
                        } else {
                            superseded += statement
                        }
                    }
                    is ObjectDrop -> {
                        val key = keyOf(statement.kind, statement.name)
                        val current = alive[key]
                        if (current != null && current.kind == statement.kind && removable(current, key, statement.force)) {
                            superseded += current
                            alive.remove(key)
                            if (statement.kind == SchemaObjectKind.PACKAGE) {
                                alive.remove(keyOf(SchemaObjectKind.PACKAGE_BODY, statement.name))?.let(superseded::add)
                            }
                        }
                    }
                }
            }
            if (superseded.isEmpty()) return NONE
            val facts = Collections.newSetFromMap(IdentityHashMap<ProjectDeclaration, Boolean>())
            superseded.forEach { facts += it.declarations }
            return SupersededCreations(facts)
        }
    }

    private data class ObjectKey(val namespace: SchemaObjectKind?, val schema: OracleIdentifier?, val name: OracleIdentifier)
}
