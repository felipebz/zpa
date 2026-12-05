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

/** The call that names a collection type of the project: its constructor, which builds a value of that type. */
class CollectionConstructorTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val types = "create package pk_types as\n" +
        "  type t_nums is table of number;\n" +
        "  type t_arr is varray(5) of number;\n" +
        "  type t_assoc is table of number index by pls_integer;\n" +
        "end;\n/\n" +
        "create type t_codes as table of varchar2(10);\n/\n" +
        "create package pk_r as\n  procedure r(p pk_types.t_nums);\n  procedure r(p varchar2);\nend;\n/\n"

    /** `line:call=category` for each call of [text] outside a call statement, and `line:call -> status` for each call statement. */
    private fun answers(text: String, sources: Map<String, String> = mapOf("types.sql" to types)): List<String> {
        val context = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation().prepare((sources + ("u.sql" to text)).map { (id, t) -> ProjectSource(FileId(id)) { t } }, concurrent = false)
        )
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (assignment in node.getDescendants(PlSqlGrammar.ASSIGNMENT_STATEMENT)) {
                    val call = assignment.getFirstDescendant(PlSqlGrammar.METHOD_CALL)
                    rows += "${call.token.line}:${text(call)}=${this.context.valueCategory(call)}"
                }
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT)) {
                    val call = statement.getFirstDescendant(PlSqlGrammar.METHOD_CALL)
                    val typed = (this.context.callBinding(call.firstChild) as CallBinding.Project).resolution
                    val formal = typed.selected.map { " " + it.declaration.parameters.single().typeRef.name }.orElse("")
                    rows += "${call.token.line}:${text(call)} -> ${typed.status}$formal"
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("u.sql", text), listOf(check), FileId("u.sql"))
        return rows
    }

    private fun text(node: AstNode) = node.tokens.joinToString("") { it.originalValue }

    private val user = "create procedure u is\n" +
        "  a pk_types.t_nums;\n  b pk_types.t_arr;\n  c t_codes;\n  d pk_types.t_assoc;\n" +
        "begin\n" +
        "  a := pk_types.t_nums();\n" +
        "  b := pk_types.t_arr(1, 2);\n" +
        "  c := t_codes('A');\n" +
        "  d := pk_types.t_assoc();\n" +
        "  pk_r.r(pk_types.t_nums());\n" +
        "end;\n/\n"

    @Test
    fun theConstructorOfACollectionTypeOfThePackageOfAnotherFileOrOfTheSchema() {
        assertThat(answers(user)).containsExactly(
            "7:pk_types.t_nums()=Collection(NESTED_TABLE of Scalar(NUMERIC))",
            "8:pk_types.t_arr(1,2)=Collection(VARRAY of Scalar(NUMERIC))",
            "9:t_codes('A')=Collection(NESTED_TABLE of Scalar(CHARACTER))",
            // An associative array takes an empty qualified expression.
            "10:pk_types.t_assoc()=Collection(ASSOCIATIVE_ARRAY of Scalar(NUMERIC))",
            // The constructor's result chooses the overload.
            "11:pk_r.r(pk_types.t_nums()) -> RESOLVED pk_types.t_nums"
        )
    }

    @Test
    fun theConstructorOfACollectionTypeOfAPackageOfTheSameFile() {
        val text = "create package pk_local as\n  type t_ids is table of number;\nend;\n/\n" +
            "create procedure u is\n  a pk_local.t_ids;\nbegin\n  a := pk_local.t_ids(1);\nend;\n/\n"
        assertThat(answers(text)).containsExactly("8:pk_local.t_ids(1)=Collection(NESTED_TABLE of Scalar(NUMERIC))")
    }
}
