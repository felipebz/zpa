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
 * A collection never matches a record formal and a record never matches a collection formal; a `%ROWTYPE` row matches a
 * record of either kind with the same number of fields whose types pair one by one, and two such candidates leave the
 * call undecided.
 */
class RecordCollectionOverloadTest {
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
        .relation(table("YARD_T", "ID" to type("NUMBER"), "LABEL" to type("VARCHAR2", 10)))
        .relation(table("YARD_U", "ID" to type("NUMBER"), "LABEL" to type("VARCHAR2", 10)))
        .relation(table("YARD_W", "CODE" to type("VARCHAR2", 5), "AT" to type("DATE")))
        .relation(table("YARD_K", "ID" to type("NUMBER"), "PIC" to type("BFILE")))
        .build()

    private val tables = "create table yard_ddl (id number, label varchar2(10));\n"

    private val api = """
        create package pk_rec as
          type rows_t is table of yard_t%rowtype index by pls_integer;
          type rec_same is record (id number, label varchar2(10));
          type rec_swap is record (id varchar2(5), label number);
          type rec_one is record (id number);
          procedure update_value(x rows_t, t varchar2);
          procedure update_value(x yard_t%rowtype, t varchar2);
          procedure audit(r yard_t%rowtype);
          procedure audit(r yard_w%rowtype);
          procedure q(r yard_t%rowtype);
          procedure q4(r rec_same);
          procedure q2(r yard_t%rowtype);
          procedure q2(r rec_same);
          procedure q3(r yard_t%rowtype);
          procedure q3(r rec_swap);
          procedure pick(x rows_t);
          procedure pick(x rec_same);
          procedure take_rows(x rows_t);
          procedure u(r yard_t%rowtype);
          procedure u(r rec_one);
          procedure u2(r yard_t%rowtype);
          procedure u2(r rec_same);
        end;
        /
    """.trimIndent() + "\n"

    private fun context(sources: Map<String, String>): ProjectAnalysisContext {
        val external = ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP"), ProjectSchemaPaths.none())
        return ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(sources.map { (id, text) -> ProjectSource(FileId(id)) { text } }, concurrent = false)
        )
    }

    private fun scan(context: ProjectAnalysisContext, text: String, check: PlSqlCheck) {
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("u.sql", text), listOf(check), FileId("u.sql"))
    }

    private fun written(reference: ProjectTypeReference) = reference.name.toString().uppercase() + reference.anchor.map { "%$it" }.orElse("")

    /** `call -> status first-parameter-type` for each `pk_rec.` call of [user], a call from another file. */
    private fun projectCalls(user: String): List<String> {
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.METHOD_CALL).filter { it.tokens.first().originalValue == "pk_rec" }.forEach { call ->
                    val resolution = (this.context.callBinding(call.firstChild) as CallBinding.Project).resolution
                    val selected = resolution.selected.map { " " + written(it.declaration.parameters.first().typeRef) }.orElse("")
                    rows += "${call.tokens.joinToString("") { it.originalValue }} -> ${resolution.status}$selected"
                }
            }
        }
        scan(context(mapOf("api.sql" to api, "tables.sql" to tables, "u.sql" to user)), user, check)
        return rows
    }

    private fun declarations(prefix: String) = """
          l_rows pk_rec.rows_t;
          l_row yard_t%rowtype;
          l_u yard_u%rowtype;
          l_w yard_w%rowtype;
          l_ddl yard_ddl%rowtype;
          l_kr yard_k%rowtype;
          l_same pk_rec.rec_same;
          l_swap pk_rec.rec_swap;
          type rec_a is record (id number, label varchar2(10));
          type rec_b is record (a number, b varchar2(3));
          type rec_c is record (id number, label char(10));
          type rec_d is record (id varchar2(5), label number);
          type rec_e is record (id number);
          type rec_f is record (id pls_integer, label varchar2(10));
          type rec_k is record (id number, pic bfile);
          type tab_loc is table of number;
          v_a rec_a;
          v_b rec_b;
          v_c rec_c;
          v_d rec_d;
          v_e rec_e;
          v_f rec_f;
          v_k rec_k;
          l_tab tab_loc;
          cursor c_all is select * from yard_t;
          l_cur c_all%rowtype;
          cursor c_own is select id, label from yard_t;
          l_own c_own%rowtype;
    """.trimIndent().replace("pk_rec.", prefix).prependIndent("  ")

    private fun caller(vararg statements: String) =
        "create procedure run_rec is\n${declarations("pk_rec.")}\nbegin\n" + statements.joinToString("") { "  $it\n" } + "end;\n/\n"

    @Test
    fun aCallFromAnotherUnitBindsTheOverloadWhoseKindAndFieldsMatch() {
        val user = caller(
            "pk_rec.update_value(l_rows, 'a');", "pk_rec.update_value(l_row, 'a');",
            "pk_rec.audit(l_row);", "pk_rec.audit(l_w);",
            "pk_rec.q4(l_row);", "pk_rec.q2(l_row);", "pk_rec.q2(l_same);",
            "pk_rec.q3(l_row);", "pk_rec.q3(l_swap);", "pk_rec.q3(l_cur);",
            "pk_rec.pick(l_rows);", "pk_rec.pick(l_same);"
        )
        assertThat(projectCalls(user)).containsExactly(
            "pk_rec.update_value(l_rows,'a') -> RESOLVED ROWS_T",
            "pk_rec.update_value(l_row,'a') -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.audit(l_row) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.audit(l_w) -> RESOLVED YARD_W%ROWTYPE",
            "pk_rec.q4(l_row) -> RESOLVED REC_SAME",
            // A row and a record type with the same fields both receive the value: Oracle does not choose.
            "pk_rec.q2(l_row) -> AMBIGUOUS",
            "pk_rec.q2(l_same) -> AMBIGUOUS",
            "pk_rec.q3(l_row) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.q3(l_swap) -> RESOLVED REC_SWAP",
            "pk_rec.q3(l_cur) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.pick(l_rows) -> RESOLVED ROWS_T",
            "pk_rec.pick(l_same) -> RESOLVED REC_SAME"
        )
    }

    @Test
    fun aRowFormalTakesARecordOfEitherKindWithPairedFieldTypes() {
        val user = caller(
            "pk_rec.q(l_u);", "pk_rec.q(l_ddl);", "pk_rec.q(v_a);", "pk_rec.q(v_b);", "pk_rec.q(v_c);", "pk_rec.q(l_cur);", "pk_rec.q(l_own);",
            "pk_rec.q(l_w);", "pk_rec.q(v_d);", "pk_rec.q(v_e);", "pk_rec.q(v_f);", "pk_rec.q(l_rows);", "pk_rec.q(l_tab);"
        )
        assertThat(projectCalls(user)).containsExactly(
            // The same number of fields, each pair of the same base type; names and lengths do not count, CHAR is VARCHAR2.
            "pk_rec.q(l_u) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.q(l_ddl) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.q(v_a) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.q(v_b) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.q(v_c) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.q(l_cur) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.q(l_own) -> RESOLVED YARD_T%ROWTYPE",
            // Other types, another number of fields, PLS_INTEGER for NUMBER, and a collection.
            "pk_rec.q(l_w) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.q(v_d) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.q(v_e) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.q(v_f) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.q(l_rows) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.q(l_tab) -> NO_COMPATIBLE_CANDIDATE"
        )
    }

    @Test
    fun aRecordTypeFormalTakesNoOtherRecordTypeNorACollection() {
        val user = caller(
            "pk_rec.q4(l_row);", "pk_rec.q4(l_cur);", "pk_rec.q4(l_same);", "pk_rec.q4(v_a);", "pk_rec.q4(l_rows);",
            "pk_rec.take_rows(l_row);", "pk_rec.take_rows(l_same);", "pk_rec.take_rows(v_a);", "pk_rec.take_rows(l_rows);"
        )
        assertThat(projectCalls(user)).containsExactly(
            "pk_rec.q4(l_row) -> RESOLVED REC_SAME",
            "pk_rec.q4(l_cur) -> RESOLVED REC_SAME",
            "pk_rec.q4(l_same) -> RESOLVED REC_SAME",
            // Another record type with the same fields is another type.
            "pk_rec.q4(v_a) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.q4(l_rows) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.take_rows(l_row) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.take_rows(l_same) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.take_rows(v_a) -> NO_COMPATIBLE_CANDIDATE",
            "pk_rec.take_rows(l_rows) -> RESOLVED ROWS_T"
        )
    }

    @Test
    fun aFieldWhoseTypeIsNotKnownKeepsTheCandidate() {
        val user = caller("pk_rec.u(l_kr);", "pk_rec.u(v_k);", "pk_rec.u2(l_kr);")
        assertThat(projectCalls(user)).containsExactly(
            // The count of fields rules out rec_one; the BFILE field leaves yard_t%rowtype undecided, and it is the call.
            "pk_rec.u(l_kr) -> RESOLVED YARD_T%ROWTYPE",
            "pk_rec.u(v_k) -> RESOLVED YARD_T%ROWTYPE",
            // Neither the row nor the record type can be told apart from the BFILE row.
            "pk_rec.u2(l_kr) -> AMBIGUOUS"
        )
    }

    private val localSpec = """
        create package pk_loc as
          type rows_t is table of yard_t%rowtype index by pls_integer;
          type rec_same is record (id number, label varchar2(10));
          type rec_swap is record (id varchar2(5), label number);
          type rec_one is record (id number);
          procedure update_value(x rows_t, t varchar2);
          procedure update_value(x yard_t%rowtype, t varchar2);
          procedure audit(r yard_t%rowtype);
          procedure audit(r yard_w%rowtype);
          procedure q(r yard_t%rowtype);
          procedure q4(r rec_same);
          procedure q2(r yard_t%rowtype);
          procedure q2(r rec_same);
          procedure q3(r yard_t%rowtype);
          procedure q3(r rec_swap);
          procedure pick(x rows_t);
          procedure pick(x rec_same);
          procedure u(r yard_t%rowtype);
          procedure u(r rec_one);
          procedure u2(r yard_t%rowtype);
          procedure u2(r rec_same);
          procedure run_inside;
        end;
        /
    """.trimIndent() + "\n"

    private fun localBody(vararg statements: String) = """
        create package body pk_loc as
          procedure update_value(x rows_t, t varchar2) is begin null; end;
          procedure update_value(x yard_t%rowtype, t varchar2) is begin null; end;
          procedure audit(r yard_t%rowtype) is begin null; end;
          procedure audit(r yard_w%rowtype) is begin null; end;
          procedure q(r yard_t%rowtype) is begin null; end;
          procedure q4(r rec_same) is begin null; end;
          procedure q2(r yard_t%rowtype) is begin null; end;
          procedure q2(r rec_same) is begin null; end;
          procedure q3(r yard_t%rowtype) is begin null; end;
          procedure q3(r rec_swap) is begin null; end;
          procedure pick(x rows_t) is begin null; end;
          procedure pick(x rec_same) is begin null; end;
          procedure u(r yard_t%rowtype) is begin null; end;
          procedure u(r rec_one) is begin null; end;
          procedure u2(r yard_t%rowtype) is begin null; end;
          procedure u2(r rec_same) is begin null; end;
          procedure run_inside is
    """.trimIndent() + "\n" + declarations("").prependIndent("    ") + "\n    begin\n" +
        statements.joinToString("") { "      $it\n" } + "    end;\n  end;\n/\n"

    /** `call -> status declaration` for each call statement of the body of `pk_loc`. */
    private fun localCalls(vararg statements: String): List<String> {
        val text = tables + localSpec + localBody(*statements)
        val lines = text.lines()
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT)) {
                    val call = statement.getFirstDescendant(PlSqlGrammar.METHOD_CALL)
                    val binding = this.context.callBinding(call.firstChild) as CallBinding.Local
                    val selected = binding.selected?.let { " " + lines[it.line - 1].trim().substringBefore(" is ").removeSuffix(";") } ?: ""
                    rows += "${call.tokens.joinToString("") { it.originalValue }} -> ${binding.status}$selected"
                }
            }
        }
        scan(context(mapOf("u.sql" to text)), text, check)
        return rows
    }

    @Test
    fun aCallInsideThePackageBodyBindsTheOverloadWhoseKindAndFieldsMatch() {
        assertThat(
            localCalls(
                "update_value(l_rows, 'a');", "update_value(l_row, 'a');", "audit(l_row);", "audit(l_w);", "q4(l_row);", "q2(l_row);", "q2(l_same);",
                "q3(l_row);", "q3(l_swap);", "q3(l_cur);", "pick(l_rows);", "pick(l_same);"
            )
        ).containsExactly(
            "update_value(l_rows,'a') -> RESOLVED procedure update_value(x rows_t, t varchar2)",
            "update_value(l_row,'a') -> RESOLVED procedure update_value(x yard_t%rowtype, t varchar2)",
            "audit(l_row) -> RESOLVED procedure audit(r yard_t%rowtype)",
            "audit(l_w) -> RESOLVED procedure audit(r yard_w%rowtype)",
            "q4(l_row) -> RESOLVED procedure q4(r rec_same)",
            "q2(l_row) -> AMBIGUOUS",
            "q2(l_same) -> AMBIGUOUS",
            "q3(l_row) -> RESOLVED procedure q3(r yard_t%rowtype)",
            "q3(l_swap) -> RESOLVED procedure q3(r rec_swap)",
            "q3(l_cur) -> RESOLVED procedure q3(r yard_t%rowtype)",
            "pick(l_rows) -> RESOLVED procedure pick(x rows_t)",
            "pick(l_same) -> RESOLVED procedure pick(x rec_same)"
        )
    }

    @Test
    fun aRowFormalInsideThePackageBodyTakesARecordOfEitherKindWithPairedFieldTypes() {
        assertThat(
            localCalls(
                "q(l_u);", "q(l_ddl);", "q(v_a);", "q(v_b);", "q(v_c);", "q(l_cur);", "q(l_own);",
                "q(l_w);", "q(v_d);", "q(v_e);", "q(v_f);", "q(l_rows);", "q(l_tab);", "q4(v_a);", "q4(l_rows);"
            )
        ).containsExactly(
            "q(l_u) -> RESOLVED procedure q(r yard_t%rowtype)",
            "q(l_ddl) -> RESOLVED procedure q(r yard_t%rowtype)",
            "q(v_a) -> RESOLVED procedure q(r yard_t%rowtype)",
            "q(v_b) -> RESOLVED procedure q(r yard_t%rowtype)",
            "q(v_c) -> RESOLVED procedure q(r yard_t%rowtype)",
            "q(l_cur) -> RESOLVED procedure q(r yard_t%rowtype)",
            "q(l_own) -> RESOLVED procedure q(r yard_t%rowtype)",
            "q(l_w) -> NO_COMPATIBLE_CANDIDATE",
            "q(v_d) -> NO_COMPATIBLE_CANDIDATE",
            "q(v_e) -> NO_COMPATIBLE_CANDIDATE",
            "q(v_f) -> NO_COMPATIBLE_CANDIDATE",
            "q(l_rows) -> NO_COMPATIBLE_CANDIDATE",
            "q(l_tab) -> NO_COMPATIBLE_CANDIDATE",
            "q4(v_a) -> NO_COMPATIBLE_CANDIDATE",
            "q4(l_rows) -> NO_COMPATIBLE_CANDIDATE"
        )
    }

    @Test
    fun aFieldWhoseTypeIsNotKnownKeepsTheCandidateInsideThePackageBody() {
        assertThat(localCalls("u(l_kr);", "u(v_k);", "u2(l_kr);")).containsExactly(
            "u(l_kr) -> RESOLVED procedure u(r yard_t%rowtype)",
            "u(v_k) -> RESOLVED procedure u(r yard_t%rowtype)",
            "u2(l_kr) -> AMBIGUOUS"
        )
    }
}
