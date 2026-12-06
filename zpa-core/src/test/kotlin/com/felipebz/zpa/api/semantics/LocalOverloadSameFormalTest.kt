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
 * A package's own overloaded call inside its body: an unknown or NULL actual whose formal is the same exact type in
 * every candidate leaves the choice to the other actuals, as for the same call from another file.
 */
class LocalOverloadSameFormalTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    /** `call -> status line` for each call statement of the procedure `run_inside` of [text]. */
    private fun calls(text: String): List<String> {
        val context = ProjectAnalysisContext.prepared(ProjectIndexPreparation().prepare(listOf(ProjectSource(FileId("u.sql")) { text }), concurrent = false))
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT)) {
                    val call = statement.getFirstDescendant(PlSqlGrammar.METHOD_CALL)
                    val binding = this.context.callBinding(call.firstChild) as CallBinding.Local
                    rows += "${call.tokens.joinToString("") { it.originalValue }} -> ${binding.status}" + (binding.selected?.let { " ${it.line}" } ?: "")
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("u.sql", text), listOf(check), FileId("u.sql"))
        return rows
    }

    private fun pack(spec: String, bodies: String, vararg calls: String) =
        "create package pk_slot as\n$spec\nend;\n/\n" +
            "create package body pk_slot as\n$bodies\n" +
            "  procedure run_inside is\n  begin\n    for r in (select col_name from unknown_t) loop\n" +
            calls.joinToString("") { "      $it\n" } +
            "    end loop;\n  end;\nend;\n/\n"

    private val slots = pack(
        "  procedure add_value(p_col varchar2, p_val varchar2);\n  procedure add_value(p_col varchar2, p_val number);\n" +
            "  procedure add_value(p_col varchar2, p_val date);\n  procedure run_inside;",
        "  procedure add_value(p_col varchar2, p_val varchar2) is begin null; end;\n" +
            "  procedure add_value(p_col varchar2, p_val number) is begin null; end;\n" +
            "  procedure add_value(p_col varchar2, p_val date) is begin null; end;",
        "add_value(r.col_name, 'X');", "add_value(r.col_name, 10);", "add_value(r.col_name, sysdate);",
        "add_value(null, 'X');", "add_value(null, 10);", "add_value(null, sysdate);"
    )

    @Test
    fun anUnknownOrNullActualWhoseFormalIsTheSameEverywhereLeavesTheChoiceToTheOthers() {
        // The bodies of the VARCHAR2, NUMBER and DATE overloads start at lines 9, 10 and 11.
        assertThat(calls(slots)).containsExactly(
            "add_value(r.col_name,'X') -> RESOLVED 9",
            "add_value(r.col_name,10) -> RESOLVED 10",
            "add_value(r.col_name,sysdate) -> RESOLVED 11",
            "add_value(null,'X') -> RESOLVED 9",
            "add_value(null,10) -> RESOLVED 10",
            "add_value(null,sysdate) -> RESOLVED 11"
        )
    }

    @Test
    fun aFormalOfAnotherExactTypeOrAnAnchoredOneKeepsTheCallUndecided() {
        val mixed = pack(
            "  procedure q(p_a char, p_b number);\n  procedure q(p_a varchar2, p_b varchar2);\n  procedure run_inside;",
            "  procedure q(p_a char, p_b number) is begin null; end;\n  procedure q(p_a varchar2, p_b varchar2) is begin null; end;",
            "q(r.col_name, 10);"
        )
        assertThat(calls(mixed)).containsExactly("q(r.col_name,10) -> AMBIGUOUS")
        val anchored = pack(
            "  g_col varchar2(10);\n  procedure s(p_a g_col%type, p_b varchar2);\n  procedure s(p_a g_col%type, p_b number);\n  procedure run_inside;",
            "  procedure s(p_a g_col%type, p_b varchar2) is begin null; end;\n  procedure s(p_a g_col%type, p_b number) is begin null; end;",
            "s(r.col_name, 10);"
        )
        assertThat(calls(anchored)).containsExactly("s(r.col_name,10) -> AMBIGUOUS")
    }
}
