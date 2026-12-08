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

/**
 * A method called inside its object type body, alone or through `SELF`, runs the overload Oracle prefers among the
 * candidates that all receive the call, as a call of package overloads does.
 */
class TypeBodyOverloadPreferenceTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    /** `call -> text of the selected declaration's line, or the status` for each call of the body of `run`. */
    private fun calls(text: String): List<String> {
        val context = ProjectAnalysisContext.prepared(ProjectIndexPreparation().prepare(listOf(ProjectSource(FileId("u.sql")) { text }), concurrent = false))
        val lines = text.lines()
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                val written = node.getDescendants(PlSqlGrammar.CALL_STATEMENT).map { it.firstChild } +
                    node.getDescendants(PlSqlGrammar.ASSIGNMENT_STATEMENT).map { it.lastChild.previousSibling }
                for (expression in written.sortedBy { it.token.line }) {
                    val last = if (expression.type === PlSqlGrammar.OBJECT_REFERENCE) expression.lastChild else expression
                    val name = if (last.type === PlSqlGrammar.METHOD_CALL) last.firstChild else last
                    val call = expression.tokens.joinToString("") { it.originalValue }
                    val outcome = when (val binding = this.context.callBinding(name)) {
                        is CallBinding.Local -> binding.selected?.let { lines[it.line - 1].trim() } ?: binding.status.toString()
                        is CallBinding.Method -> binding.resolution.selected.orElse(null)
                            ?.let { "member " + it.method.parameters.joinToString { p -> p.typeRef.toString() } }
                            ?: binding.resolution.status.toString()
                        else -> binding.toString()
                    }
                    rows += "$call -> $outcome"
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("u.sql", text), listOf(check), FileId("u.sql"))
        return rows
    }

    private fun box(vararg statements: String) = """
        create or replace type box_t as object (
          k number,
          member function pick(v varchar2) return number,
          member function pick(v pls_integer) return number,
          static function twice(v varchar2) return number,
          static function twice(v pls_integer) return number,
          member procedure run
        );
        /
        create or replace type body box_t as
          member function pick(v varchar2) return number is begin return 1; end;
          member function pick(v pls_integer) return number is begin return 2; end;
          static function twice(v varchar2) return number is begin return 1; end;
          static function twice(v pls_integer) return number is begin return 2; end;
          member procedure run is
            i_text varchar2(10);
            l number;
          begin
        ${statements.joinToString("\n") { "    $it" }}
          end;
        end;
        /
    """.trimIndent()

    @Test
    fun aMemberCallInsideTheBodyPrefersTheOverloadOfTheActualsExactType() {
        val rows = calls(box("l := pick(i_text);", "l := pick(1);", "l := self.pick(i_text);", "l := self.pick(1);"))
        assertThat(rows).hasSize(4)
        assertThat(rows[0]).contains("-> member function pick(v varchar2)").doesNotContain("pls_integer")
        assertThat(rows[1]).contains("pls_integer")
        assertThat(rows[2]).contains("varchar2").doesNotContain("pls_integer")
        assertThat(rows[3]).contains("pls_integer")
    }

    private val putTypes = listOf("varchar2", "number", "boolean", "clob", "binary_double", "item_a_t", "item_b_t", "item_c_t")

    private val itemTypes = listOf("item_a_t", "item_b_t", "item_c_t").joinToString("\n") {
        "create or replace type $it as object (n number);\n/"
    }

    @Test
    fun aMemberProcedureWithEightOverloadsAndAVarchar2ActualBindsTheVarchar2One() {
        val text = """
            $itemTypes
            create or replace type bag_t as object (
              n number,
        ${putTypes.joinToString("\n") { "      member procedure put(k varchar2, v $it, pos pls_integer default null)," }}
              member procedure run
            );
            /
            create or replace type body bag_t as
        ${putTypes.joinToString("\n") { "      member procedure put(k varchar2, v $it, pos pls_integer default null) is begin null; end;" }}
              member procedure run is
                i_text varchar2(10);
              begin
                put('k', i_text);
              end;
            end;
            /
        """.trimIndent()
        val row = calls(text).single()
        assertThat(row).contains("v varchar2").doesNotContain("v number")
    }

    @Test
    fun aPackageProcedureWithEightOverloadsAndAVarchar2ActualBindsTheVarchar2One() {
        val text = """
            $itemTypes
            create or replace package bag_p as
        ${putTypes.joinToString("\n") { "      procedure put(k varchar2, v $it, pos pls_integer default null);" }}
              procedure run;
            end;
            /
            create or replace package body bag_p as
        ${putTypes.joinToString("\n") { "      procedure put(k varchar2, v $it, pos pls_integer default null) is begin null; end;" }}
              procedure run is
                i_text varchar2(10);
              begin
                put('k', i_text);
              end;
            end;
            /
        """.trimIndent()
        val row = calls(text).single()
        assertThat(row).contains("v varchar2").doesNotContain("v number")
    }
}
