//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project.extraction

import com.felipebz.flr.api.GenericTokenType
import com.felipebz.flr.api.Token
import com.felipebz.zpa.project.*

/**
 * Per-extraction unit discovery and dispatch: finds candidate `CREATE` units by value, selects the extractor, and
 * advances through the token list. It owns the (eagerly built, thread-confined) component graph of one extraction.
 */
internal class UnitDispatcher(fileId: FileId, tokens: List<Token>, private val discardedText: DiscardedSourceText) {
    private val stream = TokenStream(fileId, tokens)
    private val bounds = UnitBounds(stream)
    private val datatypeShape = DatatypeShape(stream)
    private val typeReferences = TypeReferences(stream)
    private val collectionElements = CollectionElementSyntax(stream, datatypeShape, typeReferences)
    private val bodyBoundaries = BodyBoundaryScanner(stream)
    private val procedureFlows = ProcedureFlowReader(stream, bodyBoundaries)
    private val initializerShape = InitializerShape(stream)
    private val packageValues = PackageValueRecognizer(stream, datatypeShape, typeReferences, initializerShape)
    private val callSpecifications = CallSpecificationScanner(stream, datatypeShape)
    private val memberParser = PackageMemberParser(stream, typeReferences, collectionElements, datatypeShape, callSpecifications)
    private val schemaUnits = SchemaUnitExtractor(stream, typeReferences, bounds, collectionElements, ObjectMethodSyntax(stream, typeReferences, memberParser), discardedText)
    private val callableProperties = CallableProperties(stream)
    private val packageBodies = PackageBodyExtractor(stream, bodyBoundaries, memberParser, typeReferences, bounds, discardedText, procedureFlows)
    private val packageSpecifications = PackageSpecificationExtractor(stream, bounds, packageValues, memberParser, discardedText)
    private val standaloneCallables = StandaloneCallableExtractor(
        stream, bounds, datatypeShape, typeReferences, callableProperties, callSpecifications, bodyBoundaries, procedureFlows
    )
    private val tables = TableExtractor(stream, bounds, discardedText)

    fun extract(): ProjectFileExtraction {
        val result = mutableListOf<ProjectDeclaration>()
        val bodies = mutableListOf<PackageBodyMemberNames>()
        val statements = ArrayList<Pair<Int, FileStatement>>()
        var cursor = 0
        while (cursor < stream.tokens.size) {
            val create = stream.nextValue(cursor, "CREATE") ?: break
            val parsed = parseCreate(create)
            if (parsed != null) {
                result += parsed.declarations
                parsed.bodyNames?.let(bodies::add)
                creationOf(create, parsed)?.let { statements += create to it }
                cursor = parsed.nextIndex.coerceAtLeast(create + 1)
            } else {
                cursor = create + 1
            }
        }
        val createdTables = tables.tables()
        for (table in createdTables) statements += table.tokenIndex to tableCreation(table)
        statements += drops()
        return ProjectFileExtraction(
            immutableList(result), standaloneCallables.omittedNames, alteredTypes(), immutableList(bodies), synonyms(),
            SourceTables(createdTables, tables.alteredTables()), immutableList(statements.sortedBy { it.first }.map { it.second }),
            procedureFlows.bodies
        )
    }

    private fun tableCreation(table: SourceTable) = ObjectCreation(
        SchemaObjectKind.TABLE, QualifiedName(listOfNotNull(table.owner, table.name)), orReplace = false, force = false,
        declarations = emptyList(), dependsOn = table.typeNames
    )

    /** The statement of the unit [parsed] that starts at [create]; null when its heading names no object of a known kind. */
    private fun creationOf(create: Int, parsed: ParsedUnit): ObjectCreation? {
        var index = create + 1
        val orReplace = stream.valueAt(index) == "OR" && stream.valueAt(index + 1) == "REPLACE"
        if (orReplace) index += 2
        if (stream.valueAt(index) == "EDITIONABLE" || stream.valueAt(index) == "NONEDITIONABLE") index++
        val word = stream.valueAt(index)
        val body = (word == "PACKAGE" || word == "TYPE") && stream.valueAt(index + 1) == "BODY"
        val kind = when (word) {
            "PACKAGE" -> if (body) SchemaObjectKind.PACKAGE_BODY else SchemaObjectKind.PACKAGE
            "TYPE" -> if (body) return null else SchemaObjectKind.TYPE
            "FUNCTION" -> SchemaObjectKind.FUNCTION
            "PROCEDURE" -> SchemaObjectKind.PROCEDURE
            else -> return null
        }
        var nameIndex = index + if (body) 2 else 1
        if (stream.valueAt(nameIndex) == "IF" && stream.valueAt(nameIndex + 1) == "NOT" && stream.valueAt(nameIndex + 2) == "EXISTS") nameIndex += 3
        val (name, afterName) = stream.qualifiedName(nameIndex) ?: return null
        if (name.segments.size > 2) return null
        val types = parsed.declarations.filterIsInstance<StandaloneTypeDeclaration>()
        val next = stream.valueAt(afterName)
        val type = kind == SchemaObjectKind.TYPE
        return ObjectCreation(
            kind, name, orReplace, type && next == "FORCE", parsed.declarations, types.flatMap { it.referencedTypes() },
            incomplete = type && (next == ";" || next == "/" || afterName >= stream.tokens.size || stream.tokenTypeAt(afterName) == GenericTokenType.EOF)
        )
    }

    /** `DROP` of a type, package, package body, function, procedure or table. */
    private fun drops(): List<Pair<Int, ObjectDrop>> {
        val found = ArrayList<Pair<Int, ObjectDrop>>()
        var cursor = 0
        while (cursor < stream.tokens.size) {
            val drop = stream.nextValue(cursor, "DROP") ?: break
            cursor = drop + 1
            if (!stream.isKeyword(drop, "DROP")) continue
            val word = stream.valueAt(drop + 1)
            val body = (word == "PACKAGE" || word == "TYPE") && stream.valueAt(drop + 2) == "BODY"
            val kind = when (word) {
                "PACKAGE" -> if (body) SchemaObjectKind.PACKAGE_BODY else SchemaObjectKind.PACKAGE
                "TYPE" -> if (body) continue else SchemaObjectKind.TYPE
                "FUNCTION" -> SchemaObjectKind.FUNCTION
                "PROCEDURE" -> SchemaObjectKind.PROCEDURE
                "TABLE" -> SchemaObjectKind.TABLE
                else -> continue
            }
            var nameIndex = drop + if (body) 3 else 2
            if (stream.valueAt(nameIndex) == "IF" && stream.valueAt(nameIndex + 1) == "EXISTS") nameIndex += 2
            val (name, afterName) = stream.qualifiedName(nameIndex) ?: continue
            if (name.segments.size > 2) continue
            found += drop to ObjectDrop(kind, name, force = kind == SchemaObjectKind.TYPE && stream.valueAt(afterName) == "FORCE")
        }
        return found
    }

    private fun synonyms(): List<SourceSynonym> {
        val found = ArrayList<SourceSynonym>()
        var cursor = 0
        while (cursor < stream.tokens.size) {
            val create = stream.nextValue(cursor, "CREATE") ?: break
            cursor = create + 1
            if (!stream.isKeyword(create, "CREATE")) continue
            synonymAt(create)?.let(found::add)
        }
        return immutableList(found)
    }

    private fun synonymAt(create: Int): SourceSynonym? {
        var index = create + 1
        if (stream.valueAt(index) == "OR" && stream.valueAt(index + 1) == "REPLACE") index += 2
        if (stream.valueAt(index) == "EDITIONABLE" || stream.valueAt(index) == "NONEDITIONABLE") index++
        val public = stream.valueAt(index) == "PUBLIC"
        if (public) index++
        if (stream.valueAt(index) != "SYNONYM") return null
        val (name, afterName) = stream.qualifiedName(index + 1) ?: return null
        if (name.segments.size > 2 || public && name.segments.size == 2 || stream.valueAt(afterName) != "FOR") return null
        val (target, afterTarget) = stream.qualifiedName(afterName + 1) ?: return null
        if (target.segments.size > 2) return null
        val end = minOf(bounds.statementEnd(afterTarget), stream.tokens.size - 1)
        val link = linkAfter(afterTarget, end) ?: return null
        if (discardedText.scan(stream.tokens, create, end).kinds.isNotEmpty()) return null
        return SourceSynonym(
            stream.fileId, public, name.segments.takeIf { it.size == 2 }?.first(), name.last,
            target.segments.takeIf { it.size == 2 }?.first(), target.last, link.ifEmpty { null }
        )
    }

    /**
     * What follows a synonym's target up to the statement [end]: the database link after `@`, empty when the statement
     * ends there, null for anything else, which is not this syntax.
     */
    private fun linkAfter(afterTarget: Int, end: Int): String? {
        val tail = (afterTarget..end).takeWhile { stream.valueAt(it) != ";" && stream.tokens[it].type !== GenericTokenType.EOF }
        if (tail.isEmpty()) return ""
        if (stream.valueAt(tail.first()) != "@" || tail.size == 1) return null
        return tail.drop(1).joinToString("") { stream.tokens[it].value }
    }

    private fun alteredTypes(): AlteredTypes {
        val altered = HashMap<QualifiedName, MutableSet<OracleIdentifier>>()
        val methods = HashSet<QualifiedName>()
        var cursor = 0
        while (cursor < stream.tokens.size) {
            val alter = stream.nextValue(cursor, "ALTER") ?: break
            cursor = alter + 1
            if (!stream.isKeyword(alter, "ALTER") || stream.valueAt(alter + 1) != "TYPE") continue
            val ifExists = stream.valueAt(alter + 2) == "IF" && stream.valueAt(alter + 3) == "EXISTS"
            val name = stream.qualifiedName(if (ifExists) alter + 4 else alter + 2) ?: continue
            val end = bounds.statementEnd(name.second)
            // REPLACE restates the whole specification.
            if (stream.valueAt(name.second) == "REPLACE") {
                methods += name.first
                val _ = altered.getOrPut(name.first, ::HashSet)
                continue
            }
            if ((name.second..end).any { (stream.valueAt(it) == "ADD" || stream.valueAt(it) == "DROP") && isMethodClause(it + 1) }) methods += name.first
            val attributes = (name.second..end).filter { stream.valueAt(it) == "ATTRIBUTE" }
            if (attributes.isEmpty()) continue
            val dropped = altered.getOrPut(name.first) { HashSet() }
            for (attribute in attributes) {
                if (stream.valueAt(attribute - 1) == "DROP") addDroppedAttributes(attribute, end, dropped)
            }
        }
        return AlteredTypes(altered.keys, altered.filterValues { it.isNotEmpty() }, methods)
    }

    /** Adds to [dropped] the names after the `ATTRIBUTE` at [attribute] of a `DROP ATTRIBUTE` clause: one name or a `( ... )` list. */
    private fun addDroppedAttributes(attribute: Int, end: Int, dropped: MutableSet<OracleIdentifier>) {
        if (stream.valueAt(attribute + 1) == "(") {
            val close = stream.matching(attribute + 1).coerceAtMost(end)
            var index = attribute + 2
            while (index < close) {
                stream.identifierAt(index)?.let { dropped += it.first }
                index = (index + 1 until close).firstOrNull { stream.valueAt(it) == "," }?.plus(1) ?: close
            }
        } else {
            stream.identifierAt(attribute + 1)?.let { dropped += it.first }
        }
    }

    /** `[NOT] OVERRIDING | FINAL | INSTANTIABLE ...` then MEMBER, STATIC, MAP, ORDER or CONSTRUCTOR. */
    private fun isMethodClause(start: Int): Boolean {
        var index = start
        while (stream.valueAt(index) in METHOD_MODIFIERS) index++
        return stream.valueAt(index) in METHOD_KINDS
    }

    private fun parseCreate(create: Int): ParsedUnit? {
        var index = create + 1
        val orReplace = stream.valueAt(index) == "OR" && stream.valueAt(index + 1) == "REPLACE"
        if (orReplace) index += 2
        if (stream.valueAt(index) == "EDITIONABLE" || stream.valueAt(index) == "NONEDITIONABLE") index++
        return when (stream.valueAt(index)) {
            "PACKAGE" -> parsePackage(create, index, orReplace)
            // The strict standalone path re-validates the whole prefix with token types.
            "PROCEDURE" -> standaloneCallables.parseStandaloneCallable(create, function = false)
            "FUNCTION" -> standaloneCallables.parseStandaloneCallable(create, function = true)
            "SEQUENCE" -> schemaUnits.parseSequence(create, index)
            "TYPE" -> if (stream.valueAt(index + 1) == "BODY") schemaUnits.parseTypeBody(index) else schemaUnits.parseStandaloneType(create, index)
            else -> null
        }
    }

    private fun parsePackage(create: Int, packageIndex: Int, orReplace: Boolean): ParsedUnit? {
        // The shared dispatch is value based; require real CREATE/PACKAGE tokens (and a prefix that
        // validates with token types) so quoted lookalikes never start a package unit.
        if (strictPackagePrefix(create) != (packageIndex to orReplace)) return null
        // `BODY` must be the keyword: `CREATE PACKAGE "BODY" AS ...` is a specification named "BODY".
        val body = stream.isKeyword(packageIndex + 1, "BODY")
        val kindEnd = if (body) packageIndex + 2 else packageIndex + 1
        // IF NOT EXISTS follows PACKAGE [BODY] and cannot be combined with OR REPLACE (ORA-11541).
        val ifNotExists = if (body) {
            stream.valueAt(kindEnd) == "IF" && stream.valueAt(kindEnd + 1) == "NOT" && stream.valueAt(kindEnd + 2) == "EXISTS"
        } else {
            stream.isKeyword(kindEnd, "IF") && stream.isKeyword(kindEnd + 1, "NOT") && stream.isKeyword(kindEnd + 2, "EXISTS")
        }
        if (ifNotExists && orReplace) return null
        val nameIndex = if (ifNotExists) kindEnd + 3 else kindEnd
        if (!body) return packageSpecifications.parsePackageSpecification(create, nameIndex)
        val name = stream.qualifiedName(nameIndex) ?: return null
        return packageBodies.parsePackageBody(create, name.first, name.second)
    }

    /** `CREATE [OR REPLACE] [EDITIONABLE|NONEDITIONABLE] PACKAGE` validated with token types. */
    private fun strictPackagePrefix(create: Int): Pair<Int, Boolean>? {
        if (!stream.isKeyword(create, "CREATE")) return null
        var index = create + 1
        val orReplace = stream.isKeyword(index, "OR") && stream.isKeyword(index + 1, "REPLACE")
        if (orReplace) index += 2
        if (stream.isKeyword(index, "EDITIONABLE") || stream.isKeyword(index, "NONEDITIONABLE")) index++
        return if (stream.isKeyword(index, "PACKAGE")) index to orReplace else null
    }

    private companion object {
        val METHOD_MODIFIERS = setOf("NOT", "OVERRIDING", "FINAL", "INSTANTIABLE")
        val METHOD_KINDS = setOf("MEMBER", "STATIC", "MAP", "ORDER", "CONSTRUCTOR")
    }
}
