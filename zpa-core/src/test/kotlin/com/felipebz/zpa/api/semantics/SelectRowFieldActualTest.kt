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
 * The fields of the row of a query typed as the columns they come from: a `SELECT *`, `t.*` or `*` among other items
 * is expanded to the columns of the relations and inline views it covers, and a column of a relation of the `FROM`
 * clause has the column's type whatever package encloses the query.
 */
class SelectRowFieldActualTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private fun type(name: String, length: Int? = null) = ProjectExternalDatatype.of(
        name, null, length, length?.let { ProjectExternalDatatype.LengthSemantics.BYTE }, null, null
    )

    private fun table(name: String, vararg columns: Pair<String, ProjectExternalDatatype>) = ProjectExternalRelation.of(
        "APP", name, true, columns.mapIndexed { index, (column, datatype) -> ProjectExternalColumn.of(column, index + 1, datatype) }
    )

    private val metadata = ProjectExternalMetadata.builder("fixture").completeSchema("APP")
        .relation(table("YARD_STOCK", "UNIT_NO" to type("NUMBER"), "LABEL" to type("VARCHAR2", 10)))
        .relation(table("YARD_ITEM", "UNIT_NO" to type("NUMBER"), "MADE" to type("DATE"), "LABEL" to type("VARCHAR2", 10)))
        .relation(table("YARD_T", "ID" to type("NUMBER"), "AT" to type("DATE"), "CODE" to type("VARCHAR2", 5)))
        .build()

    private val api = """
        create package g_api as
          type rec_c is record (unit_no number, label varchar2(5), made date);
          type rec_d is record (unit_no number, label number, made date);
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v date);
          procedure set_value(k varchar2, v varchar2);
          procedure set_value(k varchar2, v number);
          procedure set_value(k varchar2, v date);
          procedure fit(r rec_c);
          procedure fit(r rec_d);
        end;
        /
        create type item_t as object (
          n number,
          member procedure put(k varchar2, v varchar2),
          member procedure put(k varchar2, v number),
          member procedure put(k varchar2, v date)
        );
        /
    """.trimIndent() + "\n"

    private fun lastParameter(binding: CallBinding): String = when (binding) {
        is CallBinding.Project -> binding.resolution.let { resolution ->
            resolution.selected.map { it.declaration.parameters.last().typeRef.name.toString().uppercase() }.orElse(resolution.status.toString())
        }
        is CallBinding.Method -> binding.resolution.let { resolution ->
            resolution.selected.map { it.method.parameters.last().typeRef.name.toString().uppercase() }.orElse(resolution.status.toString())
        }
        else -> binding.toString()
    }

    /** `call -> type of the last formal of the overload it binds, or the status` for each call statement of [user]. */
    private fun calls(user: String): List<String> {
        val external = ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP"), ProjectSchemaPaths.none())
        val context = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(mapOf("api.sql" to api, "u.sql" to user).map { (id, text) -> ProjectSource(FileId(id)) { text } }, concurrent = false)
        )
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT).sortedBy { it.token.line }) {
                    val written = statement.firstChild
                    val last = if (written.type === PlSqlGrammar.OBJECT_REFERENCE) written.lastChild else written
                    val name = if (last.type === PlSqlGrammar.METHOD_CALL) last.firstChild else last
                    rows += "${written.tokens.joinToString("") { it.originalValue }} -> ${lastParameter(this.context.callBinding(name))}"
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("u.sql", user), listOf(check), FileId("u.sql"))
        return rows
    }

    private fun procedure(body: String, declarations: String = "") =
        "create procedure run_rows is\n$declarations\nbegin\n$body\nend;\n/\n"

    @Test
    fun aFieldOfASelectStarRowHasTheTypeOfTheColumnItExpandsTo() {
        val user = procedure("""
            for r in (select * from yard_stock) loop
              g_api.put('k', r.unit_no);
              g_api.put('k', r.label);
              g_api.put('k', r.missing);
            end loop;
            for r in (select s.* from yard_stock s) loop
              g_api.put('k', r.unit_no);
            end loop;
        """.trimIndent())
        assertThat(calls(user)).containsExactly(
            "g_api.put('k',r.unit_no) -> NUMBER",
            "g_api.put('k',r.label) -> VARCHAR2",
            "g_api.put('k',r.missing) -> AMBIGUOUS",
            "g_api.put('k',r.unit_no) -> NUMBER"
        )
    }

    @Test
    fun aFieldOfAStarOverAnInlineViewHasTheTypeOfTheViewsSelectItem() {
        val user = procedure("""
            for r in (select * from (select s.unit_no, row_number() over (order by s.unit_no) rn from yard_stock s) where rn >= 1) loop
              g_api.put('k', r.unit_no);
              g_api.put('k', r.rn);
              g_api.put('k', r.missing);
            end loop;
        """.trimIndent())
        assertThat(calls(user)).containsExactly(
            "g_api.put('k',r.unit_no) -> NUMBER",
            "g_api.put('k',r.rn) -> NUMBER",
            "g_api.put('k',r.missing) -> AMBIGUOUS"
        )
    }

    @Test
    fun aFieldOfAStarOverAJoinIsTheColumnOfTheOneRelationThatHasIt() {
        val user = procedure("""
            for r in (select * from yard_stock s, yard_item i where s.unit_no = i.unit_no) loop
              g_api.put('k', r.made);
              g_api.put('k', r.unit_no);
              g_api.put('k', r.label);
              g_api.put('k', r.missing);
            end loop;
        """.trimIndent())
        assertThat(calls(user)).containsExactly(
            "g_api.put('k',r.made) -> DATE",
            "g_api.put('k',r.unit_no) -> AMBIGUOUS",
            "g_api.put('k',r.label) -> AMBIGUOUS",
            "g_api.put('k',r.missing) -> AMBIGUOUS"
        )
    }

    @Test
    fun aStarAmongOtherItemsGivesItsColumnsBesideThem() {
        val user = procedure("""
            for r in (select s.*, i.made from yard_stock s, yard_item i where s.unit_no = i.unit_no) loop
              g_api.put('k', r.made);
              g_api.put('k', r.unit_no);
              g_api.put('k', r.label);
            end loop;
            for r in (select s.*, s.unit_no from yard_stock s) loop
              g_api.put('k', r.unit_no);
            end loop;
        """.trimIndent())
        assertThat(calls(user)).containsExactly(
            "g_api.put('k',r.made) -> DATE",
            "g_api.put('k',r.unit_no) -> NUMBER",
            "g_api.put('k',r.label) -> VARCHAR2",
            "g_api.put('k',r.unit_no) -> AMBIGUOUS"
        )
    }

    @Test
    fun theFieldsOfALocalCursorWithAStarAreTypedForPackageAndObjectCalls() {
        val user = procedure(
            """
            for r in c_item loop
              g_api.put('k', r.made);
              l_item.put('k', r.made);
              l_item.put('k', r.unit_no);
              l_item.put('k', r.missing);
            end loop;
            """.trimIndent(),
            "  l_item item_t;\n  cursor c_item is select * from yard_item;"
        )
        assertThat(calls(user)).containsExactly(
            "g_api.put('k',r.made) -> DATE",
            "l_item.put('k',r.made) -> DATE",
            "l_item.put('k',r.unit_no) -> NUMBER",
            "l_item.put('k',r.missing) -> SEVERAL_APPLICABLE"
        )
    }

    @Test
    fun aRowWithAStarMatchesARecordFormalByTheTypesOfItsColumns() {
        val user = procedure(
            """
            for r in c_mix loop
              g_api.fit(r);
            end loop;
            """.trimIndent(),
            "  cursor c_mix is select s.*, i.made from yard_stock s, yard_item i where s.unit_no = i.unit_no;"
        )
        assertThat(calls(user)).containsExactly("g_api.fit(r) -> REC_C")
    }

    @Test
    fun aColumnOfARelationInAQueryIsNotCapturedByAMemberOfThePackageNamedLikeTheRelation() {
        val user = """
            create package pack_copy as
              function yard_t return number;
            end;
            /
            create package body pack_copy as
              function yard_t return number is begin return 1; end;
              cursor cur is select yard_t.id, yard_t.code from yard_t where yard_t.code = 'A';
              procedure run is
              begin
                for r in cur loop
                  g_api.set_value('ID', r.id);
                  g_api.set_value('CODE', r.code);
                end loop;
              end;
            end;
            /
        """.trimIndent() + "\n"
        assertThat(calls(user)).containsExactly(
            "g_api.set_value('ID',r.id) -> NUMBER",
            "g_api.set_value('CODE',r.code) -> VARCHAR2"
        )
    }
}
