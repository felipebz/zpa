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
 * A call of a function of an object type the project holds, through the type's name and used as an actual, has the
 * RETURN type of the one function it binds; with no single function its result is unknown.
 */
class ObjectTypeFunctionActualTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val project = """
        create type shape_t as object (
          id number,
          static function blank return shape_t,
          static function sized(n number) return shape_t,
          static function pick(n number) return shape_t,
          static function pick(d date) return number,
          member function twin return shape_t,
          member function width return number
        );
        /
        create type box_t as object (
          id number,
          member procedure put(k varchar2, v varchar2),
          member procedure put(k varchar2, v number),
          member procedure put(k varchar2, v shape_t)
        );
        /
        create package g_api as
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v shape_t);
        end;
        /
    """.trimIndent()

    private fun bindings(user: String): List<String> {
        val context = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), ProjectExternalContext.none())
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
    fun aStaticFunctionBindsTheOverloadOfItsResultWhetherWrittenWithParenthesesOrNot() {
        val user = """
            create procedure run_test is
              l_box box_t;
            begin
              g_api.put('k', shape_t.blank);
              g_api.put('k', shape_t.sized(1));
              l_box.put('k', shape_t.blank);
              l_box.put('k', shape_t.sized(1));
            end;
            /
        """.trimIndent()
        assertThat(bindings(user)).containsExactly(
            "g_api.put('k',shape_t.blank) -> RESOLVED (varchar2, shape_t)",
            "g_api.put('k',shape_t.sized(1)) -> RESOLVED (varchar2, shape_t)",
            "l_box.put('k',shape_t.blank) -> RESOLVED (varchar2, shape_t)",
            "l_box.put('k',shape_t.sized(1)) -> RESOLVED (varchar2, shape_t)"
        )
    }

    @Test
    fun anOverloadedStaticFunctionHasTheResultOfTheOverloadItsActualsBind() {
        val user = """
            create procedure run_test is
            begin
              g_api.put('k', shape_t.pick(1));
              g_api.put('k', shape_t.pick(sysdate));
            end;
            /
        """.trimIndent()
        assertThat(bindings(user)).containsExactly(
            "g_api.put('k',shape_t.pick(1)) -> RESOLVED (varchar2, shape_t)",
            "g_api.put('k',shape_t.pick(sysdate)) -> RESOLVED (varchar2, number)"
        )
    }

    @Test
    fun aStaticFunctionBindingNoSingleOverloadLeavesTheCallAmbiguous() {
        val user = """
            create procedure run_test is
            begin
              g_api.put('k', shape_t.pick(other_pk.value));
            end;
            /
        """.trimIndent()
        assertThat(bindings(user)).containsExactly("g_api.put('k',shape_t.pick(other_pk.value)) -> AMBIGUOUS")
    }
}
