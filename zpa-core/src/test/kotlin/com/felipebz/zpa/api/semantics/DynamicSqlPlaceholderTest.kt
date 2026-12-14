//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.api.semantics

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.*
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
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

/** What the context answers for the names of a dynamic SQL text: a placeholder stands for its hole. */
class DynamicSqlPlaceholderTest {

    private class Source(private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = "u.sql"
        override fun path(): Path = Path.of("u.sql")
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val source = """
        create or replace procedure probe_holes(p_name varchar2) is
          l_n number := 1;
          l_d date;
        begin
          execute immediate 'begin probe_q(' || l_n || ', ' || l_d || '); end;';
          execute immediate 'select count(*) from dual where dummy = ' || p_name;
        end;
        /
        """.trimIndent() + "\n"

    /** `text:name=category` for every name of each `EXECUTE IMMEDIATE` text, in order. */
    private fun categories(): List<String> {
        val project = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation().prepare(listOf(ProjectSource(FileId("u.sql")) { source }), concurrent = false)
        )
        val root = PlSqlParser.create(PlSqlConfiguration(StandardCharsets.UTF_8, false)).parse(source)
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.EXECUTE_IMMEDIATE_STATEMENT).forEachIndexed { index, statement ->
                    val expression = statement.children[statement.children.indexOfFirst { it.type === PlSqlKeyword.IMMEDIATE } + 1]
                    val text = checkNotNull(context.dynamicSql(expression))
                    for (name in text.root.getDescendants(PlSqlGrammar.VARIABLE_NAME)) {
                        rows += "${index + 1}:${name.tokenValue.uppercase()}=${context.valueCategory(name)}"
                    }
                }
            }
        }
        PlSqlAstWalker(SemanticAnalysisPipeline(project).create(FileId("u.sql")).all + check)
            .walk(PlSqlVisitorContext(root, Source(source), null), SemanticScanCapabilities(createProjectAnalysis(project)))
        return rows
    }

    @Test
    fun aPlaceholderHasTheCategoryOfItsHole() {
        val rows = categories()
        assertThat(rows).contains("1:ZPA$1=Scalar(NUMERIC)", "1:ZPA$2=Scalar(DATETIME)", "2:ZPA$1=Scalar(CHARACTER)")
        assertThat(rows.filter { it.startsWith("1:PROBE_Q=") || it.startsWith("2:DUMMY=") })
            .hasSize(2)
            .allMatch { it.endsWith("=Unavailable(NOT_A_COVERED_NAME)") }
    }
}
