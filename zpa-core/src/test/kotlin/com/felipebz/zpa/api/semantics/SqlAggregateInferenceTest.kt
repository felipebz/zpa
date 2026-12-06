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
import com.felipebz.zpa.project.FileId
import com.felipebz.zpa.project.ProjectAnalysisContext
import com.felipebz.zpa.project.ProjectIndexPreparation
import com.felipebz.zpa.project.ProjectSource
import com.felipebz.zpa.squid.AstScanner
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

class SqlAggregateInferenceTest {
    @Test
    fun aggregatesChooseOverloadsFromTheirResultTypes() {
        val spec = """create package pk_sample as
            function pick(p number) return number;
            function pick(p varchar2) return number;
            function pick(p date) return number;
            function pick(p binary_double) return number;
        end;
        /
        """.trimIndent()
        val expressions = listOf(
            "count(*)" to "number",
            "count(distinct dummy)" to "number",
            "count(all *) over ()" to "number",
            "sum(1)" to "number",
            "avg(distinct 1) over ()" to "number",
            "sum(all 1) keep (dense_rank first order by 1)" to "number",
            "min(dummy)" to "varchar2",
            "max(distinct dummy) over ()" to "varchar2",
            "min(all dummy)" to "varchar2",
            "max(1)" to "number",
            "sum(missing_value)" to "unresolved"
        )
        val body = "create procedure p_sample is v number; begin\n" +
            expressions.joinToString("\n") { "select pk_sample.pick(${it.first}) into v from dual;" } +
            "\nfor r in (select decode(dummy, 'X', 1, 2.5d) a, decode(1, 1d, 2, 3) b from dual) loop\n" +
            "v := pk_sample.pick(r.a); v := pk_sample.pick(r.b);\nend loop;\nend;\n/\n"
        val files = mapOf("sample.pks" to spec, "sample.sql" to body)
        val context = ProjectAnalysisContext.prepared(ProjectIndexPreparation().prepare(files.map { (id, text) ->
            ProjectSource(FileId(id)) { text }
        }, concurrent = false))
        val selected = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.METHOD_CALL).map { it.firstChild }
                    .filter { it.tokens.joinToString("") { token -> token.originalValue }.equals("pk_sample.pick", true) }
                    .forEach { name ->
                        val binding = this.context.callBinding(name) as CallBinding.Project
                        selected += binding.resolution.selected.map { it.declaration.parameters.single().typeRef.name.toString() }.orElse("unresolved")
                    }
            }
        }
        val file = object : PlSqlFile {
            override fun contents() = body
            override fun fileName() = "sample.sql"
            override fun path(): Path = Path.of(fileName())
            override fun type() = PlSqlFile.Type.MAIN
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(file, listOf(check), FileId("sample.sql"))
        assertThat(selected).containsExactlyElementsOf(expressions.map { it.second } + listOf("binary_double", "number"))
    }
}
