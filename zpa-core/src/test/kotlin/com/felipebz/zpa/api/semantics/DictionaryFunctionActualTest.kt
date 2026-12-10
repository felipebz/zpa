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
 * A call of a function of a package only the dictionary describes, used as an actual, has the return type of the
 * overload its own actuals bind, as a call of a project package function does; with no single overload its result is unknown.
 */
class DictionaryFunctionActualTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val project = """
        create package g_api as
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v date);
        end;
        /
        create type box_t as object (
          id number,
          member procedure put(k varchar2, v varchar2),
          member procedure put(k varchar2, v number),
          member procedure put(k varchar2, v date)
        );
        /
    """.trimIndent()

    private fun datatype(name: String) = ProjectExternalDatatype.of(name, null, null, null, null, null)
    private fun parameter(name: String, type: String, defaulted: Boolean = false) =
        ProjectExternalSubprogramParameter.of(name, ProjectExternalMethodParameter.Mode.IN, datatype(type), null, defaulted)

    private val metadata = ProjectExternalMetadata.builder("fixture")
        .completeSchema("APP")
        .completePublicSynonyms()
        .synonym(ProjectExternalSynonym.of("PUBLIC", "DBMS_LOB", "SYS", "DBMS_LOB", null))
        .subprogram(ProjectExternalSubprogram.function("SYS", "DBMS_LOB", "SUBSTR", 1, listOf(parameter("LOB_LOC", "CLOB"), parameter("AMOUNT", "INTEGER", true), parameter("OFFSET", "INTEGER", true)), datatype("VARCHAR2")))
        .subprogram(ProjectExternalSubprogram.function("SYS", "DBMS_LOB", "SUBSTR", 2, listOf(parameter("LOB_LOC", "BLOB"), parameter("AMOUNT", "INTEGER", true), parameter("OFFSET", "INTEGER", true)), datatype("RAW")))
        .subprogram(ProjectExternalSubprogram.function("SYS", "DBMS_LOB", "SUBSTR", 3, listOf(parameter("FILE_LOC", "BFILE"), parameter("AMOUNT", "INTEGER", true), parameter("OFFSET", "INTEGER", true)), datatype("RAW")))
        .subprogram(ProjectExternalSubprogram.function("SYS", "DBMS_LOB", "GETLENGTH", 1, listOf(parameter("LOB_LOC", "CLOB")), datatype("INTEGER")))
        .subprogram(ProjectExternalSubprogram.function("SYS", "DBMS_LOB", "GETLENGTH", 2, listOf(parameter("LOB_LOC", "BLOB")), datatype("INTEGER")))
        .build()

    private fun bindings(user: String): List<String> {
        val external = ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP"), ProjectSchemaPaths.none())
        val context = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(mapOf("project.sql" to project, "user.sql" to user).map { (name, text) -> ProjectSource(FileId(name)) { text } }, concurrent = false)
        )
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT)) {
                    val expression = statement.firstChild
                    val last = if (expression.type === PlSqlGrammar.OBJECT_REFERENCE) expression.lastChild else expression
                    val name = if (last.type === PlSqlGrammar.METHOD_CALL) last.firstChild else last
                    val text = expression.tokens.joinToString("") { it.originalValue }
                    rows += text + " -> " + when (val binding = this.context.callBinding(name)) {
                        is CallBinding.Project -> binding.resolution.let { r ->
                            r.status.toString() + r.selected.map { s -> " (" + s.declaration.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
                        }
                        is CallBinding.Method -> binding.resolution.let { r ->
                            r.status.toString() + r.selected.map { s -> " (" + s.method.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
                        }
                        else -> binding.toString()
                    }
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("user.sql", user), listOf(check), FileId("user.sql"))
        return rows
    }

    @Test
    fun aPackageProcedureBindsTheOverloadOfTheDictionaryFunctionsResult() {
        val user = """
            create procedure run_test(l_text clob, l_data blob) is
            begin
              g_api.put('k', dbms_lob.substr(l_text, 4000, 1));
              g_api.put('k', dbms_lob.substr(l_data, 4000, 1));
              g_api.put('k', dbms_lob.getlength(l_text));
              g_api.put('k', sys.dbms_lob.getlength(l_data));
            end;
            /
        """.trimIndent()
        assertThat(bindings(user)).containsExactly(
            "g_api.put('k',dbms_lob.substr(l_text,4000,1)) -> RESOLVED (varchar2, varchar2)",
            "g_api.put('k',dbms_lob.substr(l_data,4000,1)) -> RESOLVED (varchar2, varchar2)",
            "g_api.put('k',dbms_lob.getlength(l_text)) -> RESOLVED (varchar2, number)",
            "g_api.put('k',sys.dbms_lob.getlength(l_data)) -> RESOLVED (varchar2, number)"
        )
    }

    @Test
    fun aMemberMethodBindsTheOverloadOfTheDictionaryFunctionsResult() {
        val user = """
            create procedure run_test(l_text clob) is
              l_box box_t;
            begin
              l_box.put('k', dbms_lob.substr(l_text, 4000, 1));
              l_box.put('k', dbms_lob.getlength(l_text));
            end;
            /
        """.trimIndent()
        assertThat(bindings(user)).containsExactly(
            "l_box.put('k',dbms_lob.substr(l_text,4000,1)) -> RESOLVED (varchar2, varchar2)",
            "l_box.put('k',dbms_lob.getlength(l_text)) -> RESOLVED (varchar2, number)"
        )
    }

    @Test
    fun aBfileOverloadOfTheDictionaryFunctionIsRuledOutByTheOtherLobActuals() {
        val user = """
            create procedure run_test(l_text clob, l_file bfile) is
              l_box box_t;
            begin
              g_api.put('k', dbms_lob.substr(l_text, 4000, 1));
              l_box.put('k', dbms_lob.substr(l_text, 4000, 1));
              g_api.put('k', dbms_lob.substr(l_file, 4000, 1));
            end;
            /
        """.trimIndent()
        assertThat(bindings(user)).containsExactly(
            "g_api.put('k',dbms_lob.substr(l_text,4000,1)) -> RESOLVED (varchar2, varchar2)",
            "l_box.put('k',dbms_lob.substr(l_text,4000,1)) -> RESOLVED (varchar2, varchar2)",
            "g_api.put('k',dbms_lob.substr(l_file,4000,1)) -> RESOLVED (varchar2, varchar2)"
        )
    }

    @Test
    fun anActualOfUnknownTypeLeavesTheResultUnknownAndTheCallAmbiguous() {
        val user = """
            create procedure run_test is
              l_box box_t;
            begin
              g_api.put('k', dbms_lob.substr(other_pk.value, 4000, 1));
              l_box.put('k', dbms_lob.substr(other_pk.value, 4000, 1));
            end;
            /
        """.trimIndent()
        assertThat(bindings(user)).containsExactly(
            "g_api.put('k',dbms_lob.substr(other_pk.value,4000,1)) -> AMBIGUOUS",
            "l_box.put('k',dbms_lob.substr(other_pk.value,4000,1)) -> SEVERAL_APPLICABLE"
        )
    }
}
