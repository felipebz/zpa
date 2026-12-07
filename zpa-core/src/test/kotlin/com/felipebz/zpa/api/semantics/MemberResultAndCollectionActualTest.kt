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

class MemberResultAndCollectionActualTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val declarations = """
        create package pk_data as
          type row_t is record (amount number, label varchar2(30));
          type rows_t is table of row_t index by pls_integer;
          rows rows_t;
          procedure take_value(x number);
          procedure take_value(x varchar2);
          procedure take_object(x app.result_t);
          procedure take_object(x number);
          procedure take_rows(x rows_t);
          procedure take_rows(x number);
        end;
        /
    """.trimIndent()

    private val metadata = ProjectExternalMetadata.builder("fixture")
        .completeSchema("APP")
        .completePublicSynonyms()
        .objectType(ProjectExternalObjectType.of(
            "APP", "RESULT_T", ProjectExternalObjectType.Kind.OBJECT, null, null, emptyList(), emptyList()
        ))
        .objectType(ProjectExternalObjectType.of(
            "APP", "SOURCE_T", ProjectExternalObjectType.Kind.OBJECT, null, null, emptyList(), listOf(
                ProjectExternalTypeMethod.function("GET_OBJECT", false, emptyList(), datatype("RESULT_T", "APP")),
                ProjectExternalTypeMethod.function("GET_LABEL", false, emptyList(), datatype("VARCHAR2"))
            )
        ))
        .build()

    private fun datatype(name: String, owner: String? = null) =
        ProjectExternalDatatype.of(name, owner, null, null, null, null)

    private fun answers(user: String): List<String> {
        val sources = mapOf("data.sql" to declarations, "user.sql" to user)
        val external = ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP"), ProjectSchemaPaths.none())
        val project = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(sources.map { (id, text) -> ProjectSource(FileId(id)) { text } }, concurrent = false)
        )
        val answers = mutableListOf<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.MEMBER_EXPRESSION)
                    .filter { it.tokens.joinToString("") { token -> token.originalValue }.startsWith("pk_data.take_") }
                    .forEach {
                        val binding = this.context.callBinding(it)
                        answers += when (binding) {
                            is CallBinding.Project -> {
                                val resolution = binding.resolution
                                val selected = resolution.selected.map { candidate ->
                                    " (" + candidate.declaration.parameters.joinToString { parameter -> parameter.typeRef.name.toString().uppercase() } + ")"
                                }.orElse("")
                                "${resolution.status}$selected"
                            }
                            else -> binding.toString()
                        }
                    }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, project)
            .scanFile(Source("user.sql", user), listOf(check), FileId("user.sql"))
        return answers
    }

    @Test
    fun parameterlessMemberResultsHaveTheSameTypeWithAndWithoutParentheses() {
        val user = """
            create procedure run_test is
              source app.source_t;
            begin
              pk_data.take_object(source.get_object);
              pk_data.take_object(source.get_object());
              pk_data.take_value(source.get_label);
              pk_data.take_value(source.get_label());
              pk_data.take_value(source.missing_member);
            end;
            /
        """.trimIndent()
        assertThat(answers(user)).containsExactly(
            "RESOLVED (APP.RESULT_T)", "RESOLVED (APP.RESULT_T)",
            "RESOLVED (VARCHAR2)", "RESOLVED (VARCHAR2)",
            "AMBIGUOUS"
        )
    }

    @Test
    fun fieldsOfAnElementOfAPackageCollectionInAnotherFileRetainTheirTypes() {
        val user = """
            create procedure run_test is
              local_rows pk_data.rows_t;
            begin
              pk_data.take_value(local_rows(1).amount);
              pk_data.take_value(local_rows(1).label);
              pk_data.take_value(pk_data.rows(1).amount);
              pk_data.take_value(pk_data.rows(1).label);
              pk_data.take_value(local_rows(1).missing_field);
            end;
            /
        """.trimIndent()
        assertThat(answers(user)).containsExactly(
            "RESOLVED (NUMBER)", "RESOLVED (VARCHAR2)",
            "RESOLVED (NUMBER)", "RESOLVED (VARCHAR2)",
            "AMBIGUOUS"
        )
    }

    @Test
    fun aQualifiedLocalPackageFunctionResultKeepsItsCollectionType() {
        val user = """
            create package pk_local as
              function make_rows return pk_data.rows_t;
              procedure run_test;
            end;
            /
            create package body pk_local as
              function make_rows return pk_data.rows_t is
                result pk_data.rows_t;
              begin
                return result;
              end;
              procedure run_test is
              begin
                pk_data.take_rows(pk_local.make_rows());
              end;
            end;
            /
        """.trimIndent()
        assertThat(answers(user)).containsExactly("RESOLVED (ROWS_T)")
    }
}
