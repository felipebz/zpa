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
import com.felipebz.zpa.api.project.ProjectExternalContext
import com.felipebz.zpa.project.*
import com.felipebz.zpa.squid.AstScanner
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

class CompoundNullActualTest {
    private class Source(private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = "consumer.sql"
        override fun path(): Path = Path.of(fileName())
        override fun type() = PlSqlFile.Type.MAIN
    }

    @Test
    fun nullBranchesAdoptTheOtherBranchTypeAndAllNullProjectionsAreCharacter() {
        val definitions = """
            create package sample_api as
              procedure accept_value(p varchar2);
              procedure accept_value(p number);
            end;
            /
        """.trimIndent()
        val consumer = """
            create procedure sample_use is
            begin
              for r in (select null val from dual union all select 42 from dual) loop
                sample_api.accept_value(r.val);
              end loop;
              for r in (select 42 val from dual union all select null from dual) loop
                sample_api.accept_value(r.val);
              end loop;
              for r in (select null val from dual union all select null from dual) loop
                sample_api.accept_value(r.val);
              end loop;
              for r in (select null val from dual) loop
                sample_api.accept_value(r.val);
              end loop;
              sample_api.accept_value((select null from dual union all select 42 from dual));
              sample_api.accept_value((select null from dual union all select null from dual));
            end;
            /
        """.trimIndent()
        val sources = listOf(ProjectSource(FileId("definitions.sql")) { definitions }, ProjectSource(FileId("consumer.sql")) { consumer })
        val context = ProjectAnalysisContext.prepared(ProjectIndexPreparation.withSchemas(
            ProjectDeclarationExtractor(), ProjectExternalContext.none()
        ).prepare(sources, concurrent = false))
        val results = mutableListOf<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.MEMBER_EXPRESSION)
                    .filter { it.tokens.first().originalValue == "sample_api" }
                    .forEach {
                        val binding = this.context.callBinding(it) as CallBinding.Project
                        results += binding.resolution.selected.map { selected ->
                            selected.declaration.parameters.single().typeRef.name.toString().uppercase()
                        }.orElse(binding.resolution.status.toString())
                    }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context)
            .scanFile(Source(consumer), listOf(check), FileId("consumer.sql"))
        assertThat(results).containsExactly("NUMBER", "NUMBER", "VARCHAR2", "VARCHAR2", "NUMBER", "VARCHAR2")
    }
}
