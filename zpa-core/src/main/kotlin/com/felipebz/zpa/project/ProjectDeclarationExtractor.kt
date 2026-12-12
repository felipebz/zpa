//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

import com.felipebz.zpa.lexer.PlSqlLexer
import com.felipebz.zpa.project.extraction.DiscardedSourceText
import com.felipebz.zpa.project.extraction.UnitDispatcher
import com.felipebz.zpa.squid.PlSqlConfiguration
import java.nio.charset.StandardCharsets
import java.util.*

/**
 * Extracts the small, project-relevant declaration slice without constructing an AST.
 * This scanner deliberately understands declaration boundaries only; it does not parse
 * PL/SQL statements or expressions.
 */
public fun interface ProjectDeclarationSourceExtractor {
    public fun extract(fileId: FileId, source: String): List<ProjectDeclaration>
}

public class ProjectDeclarationExtractor(
    configuration: PlSqlConfiguration = PlSqlConfiguration(StandardCharsets.UTF_8, true)
) : ProjectDeclarationSourceExtractor {
    /** FLR lexers keep mutable cursor state, so a concurrent preparation needs one per worker. */
    private val lexers = ThreadLocal.withInitial { PlSqlLexer.create(configuration) }

    override fun extract(fileId: FileId, source: String): List<ProjectDeclaration> = extractFile(fileId, source).declarations

    internal fun extractFile(fileId: FileId, source: String): ProjectFileExtraction {
        val tokens = lexers.get().lex(source)
        return UnitDispatcher(fileId, tokens, DiscardedSourceText(source)).extract()
    }
}

/**
 * Facts of one file plus name-only standalone coverage: the qualified names of standalone procedure/function
 * headings that were identified strictly but produced no fact. Only namespace evidence; never a candidate. Each
 * package body of the file adds the names it declares at its own level ([packageBodies]).
 */
internal class ProjectFileExtraction(
    val declarations: List<ProjectDeclaration>,
    omittedStandaloneCallables: Set<QualifiedName>,
    val alteredTypes: AlteredTypes = AlteredTypes.NONE,
    val packageBodies: List<PackageBodyMemberNames> = emptyList(),
    val synonyms: List<SourceSynonym> = emptyList(),
    val tables: SourceTables = SourceTables.EMPTY,
    /** The file's statements that create or remove a schema object, in file order. */
    val statements: List<FileStatement> = emptyList(),
    /** The bodies of the file's procedures, read from their tokens, by the declaration each one implements. */
    val procedureBodies: Map<ProjectDeclaration, ProcedureBody> = emptyMap()
) {
    val omittedStandaloneCallables: Set<QualifiedName> = Collections.unmodifiableSet(HashSet(omittedStandaloneCallables))
}
