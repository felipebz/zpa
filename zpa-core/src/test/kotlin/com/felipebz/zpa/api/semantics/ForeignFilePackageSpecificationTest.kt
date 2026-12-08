//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.api.semantics

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.api.project.*
import com.felipebz.zpa.project.*
import com.felipebz.zpa.squid.AstScanner
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/**
 * A package specification in a file the project does not hold decides whether a member of the package captures a name,
 * as the specification of a project file does.
 */
class ForeignFilePackageSpecificationTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val api = "create package g_api as\n" +
        "  procedure set_value(k varchar2, v varchar2);\n" +
        "  procedure set_value(k varchar2, v number);\n" +
        "  procedure set_value(k varchar2, v date);\n" +
        "end;\n/\n"

    private val metadata = ProjectExternalMetadata.builder("test").completeSchema("SHOP")
        .relation(ProjectExternalRelation.of("SHOP", "YARD_T", true, listOf(
            ProjectExternalColumn.of("ID", 1, ProjectExternalDatatype.of("NUMBER", null, null, null, null, null)),
            ProjectExternalColumn.of("AT", 2, ProjectExternalDatatype.of("DATE", null, null, null, null, null)))))
        .build()

    /** The file `u.sql` is scanned, and is not one of the [project] sources. */
    private fun answers(foreign: String, vararg project: String): List<String> {
        val external = ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("SHOP"), ProjectSchemaPaths.none())
        val sources = project.withIndex().associate { (i, text) -> "project$i.sql" to text }
        val context = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(sources.map { (id, text) -> ProjectSource(FileId(id)) { text } }, concurrent = false)
        )
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.MEMBER_EXPRESSION).filter { it.tokens.first().originalValue == "g_api" }.forEach {
                    rows += "${it.token.line}:" + when (val binding = this.context.callBinding(it)) {
                        is CallBinding.Project -> {
                            val resolution = binding.resolution
                            resolution.status.toString() + resolution.selected.map { s -> " (" + s.declaration.parameters.last().typeRef.name.toString().uppercase() + ")" }.orElse("")
                        }
                        else -> binding.toString()
                    }
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("u.sql", foreign), listOf(check), FileId("u.sql"))
        return rows
    }

    private fun pack(specMembers: String) = "create package pack_copy as\n$specMembers  procedure run;\nend;\n/\n" +
        "create package body pack_copy as\n" +
        "  procedure run is\n" +
        "    v_at yard_t.at%type;\n" +
        "  begin\n" +
        "    g_api.set_value('AT', v_at);\n" +
        "  end;\n" +
        "end;\n/\n"

    @Test
    fun anAnchorInTheBodyIsTypedWhenTheSpecificationInTheSameFileDoesNotDeclareItsFirstName() {
        assertThat(answers(pack(""), api)).containsExactly("9:RESOLVED (DATE)")
    }

    @Test
    fun aMemberOfTheSpecificationNamedLikeTheAnchorsFirstNameStillCapturesIt() {
        assertThat(answers(pack("  yard_t varchar2(10);\n"), api)).containsExactly("10:AMBIGUOUS")
    }

    @Test
    fun aSpecificationOfThePackageInTheProjectDecidesInsteadOfTheFilesOwn() {
        val inProject = "create package pack_copy as\n  yard_t varchar2(10);\n  procedure run;\nend;\n/\n"
        assertThat(answers(pack(""), api, inProject)).containsExactly("9:AMBIGUOUS")
    }
}
