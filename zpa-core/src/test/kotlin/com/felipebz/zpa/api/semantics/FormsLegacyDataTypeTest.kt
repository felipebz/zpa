//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.api.semantics

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlVisitorContext
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.metadata.Block
import com.felipebz.zpa.metadata.FormsItem
import com.felipebz.zpa.metadata.FormsMetadata
import com.felipebz.zpa.metadata.FormsParameter
import com.felipebz.zpa.parser.PlSqlParser
import com.felipebz.zpa.project.FileId
import com.felipebz.zpa.project.ProjectAnalysisContext
import com.felipebz.zpa.project.ProjectIndexPreparation
import com.felipebz.zpa.project.ProjectSource
import com.felipebz.zpa.squid.*
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/** Forms legacy data types (INT, EDATE, JDATE, RNUMBER, ALPHA…) choose the overload of a project package. */
class FormsLegacyDataTypeTest {

    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val spec = "create package g_api as\n  procedure put(v number);\n  procedure put(v varchar2);\n  procedure put(v date);\nend;\n/\n"

    private val metadata = FormsMetadata().apply {
        blocks = listOf(
            Block(
                "BLK", listOf(
                    FormsItem("INT_ITEM", "INT"),
                    FormsItem("EDATE_ITEM", "EDATE"),
                    FormsItem("JDATE_ITEM", "JDATE"),
                    FormsItem("RNUMBER_ITEM", "RNUMBER"),
                    FormsItem("ALPHA_ITEM", "ALPHA"),
                    FormsItem("ODD_ITEM", "WIDGET")
                )
            )
        )
        parameters = listOf(FormsParameter("P_INT", "INT"))
    }

    private fun text(node: AstNode) = node.tokens.joinToString("") { it.originalValue }

    private fun calls(actuals: List<String>): List<String> {
        val text = "begin\n" + actuals.joinToString("") { "  g_api.put($it);\n" } + "end;\n/\n"
        val project = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation().prepare(
                listOf("g_api.pks" to spec, "u.sql" to text).map { (id, t) -> ProjectSource(FileId(id)) { t } },
                concurrent = false
            )
        )
        val root = PlSqlParser.create(PlSqlConfiguration(StandardCharsets.UTF_8, false)).parse(text)
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                rows += node.getDescendants(PlSqlGrammar.METHOD_CALL).map { call ->
                    val typed = (context.callBinding(call.firstChild) as CallBinding.Project).resolution
                    val formal = typed.selected.map { " " + it.declaration.parameters.single().typeRef.name }.orElse("")
                    "${text(call.getFirstChild(PlSqlGrammar.ARGUMENTS)).drop(1).dropLast(1)} -> ${typed.status}$formal"
                }
            }
        }
        PlSqlAstWalker(SemanticAnalysisPipeline(project).create(FileId("u.sql")).all + check)
            .walk(PlSqlVisitorContext(root, Source("u.sql", text), metadata), SemanticScanCapabilities(createProjectAnalysis(project)))
        return rows
    }

    @Test
    fun legacyDataTypesChooseTheOverload() {
        assertThat(
            calls(listOf(":blk.int_item", ":blk.edate_item", ":blk.jdate_item", ":blk.rnumber_item", ":blk.alpha_item", ":parameter.p_int"))
        ).containsExactly(
            ":blk.int_item -> RESOLVED number",
            ":blk.edate_item -> RESOLVED number",
            ":blk.jdate_item -> RESOLVED number",
            ":blk.rnumber_item -> RESOLVED number",
            ":blk.alpha_item -> RESOLVED varchar2",
            ":parameter.p_int -> RESOLVED number"
        )
    }

    @Test
    fun anUnknownDataTypeStaysAmbiguous() {
        assertThat(calls(listOf(":blk.odd_item"))).containsExactly(":blk.odd_item -> AMBIGUOUS")
    }
}
