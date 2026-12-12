//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.api.semantics

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlVisitorContext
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

/** The cursor of a cursor FOR loop, and the types of a package specification used in its body in another file. */
class SpecificationAndLoopBindingTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val spec = "create package pk_ship as\n" +
        "  type t_line is record (line_no number, qty number);\n" +
        "  cursor c_open is select 1 as id from dual;\n" +
        "end;\n/\n"

    private val body = "create package body pk_ship as\n" +
        "  cursor c_body is select 1 as id from dual;\n" +
        "  v_line t_line;\n" +
        "  v_next pk_ship.t_line;\n" +
        "  procedure run is\n" +
        "    cursor c_items(p_min number) is select 1 as id from dual;\n" +
        "    v_min number;\n" +
        "  begin\n" +
        "    for r in c_items(v_min) loop null; end loop;\n" +
        "    for r in c_body loop null; end loop;\n" +
        "    for r in c_open loop null; end loop;\n" +
        "  end;\n" +
        "  procedure hide is\n" +
        "    cursor c_body is select 2 as id from dual;\n" +
        "    type t_line is record (other varchar2(10));\n" +
        "    v_own t_line;\n" +
        "  begin\n" +
        "    for r in c_body loop null; end loop;\n" +
        "  end;\n" +
        "end;\n/\n"

    private val report = "create procedure p_report is\n" +
        "  cursor c_items(p_min number) is select item_id from item where qty >= p_min;\n" +
        "  cursor c_all is select item_id from item;\n" +
        "begin\n" +
        "  for r in c_items(10) loop null; end loop;\n" +
        "  for r in c_all loop null; end loop;\n" +
        "  for r in c_missing loop null; end loop;\n" +
        "end;\n/\n"

    private val orphan = "create package body pk_lost as\n  v_line t_line;\nend;\n/\n"

    private val anchorProcedure = """
        create procedure p_anchor(p_in number) is
          v_total number;
          v_copy v_total%type;
          v_param p_in%type;
          v_row item%rowtype;
          v_qty item.qty%type;
          v_view item_view.qty%type;
          type t_rc is ref cursor return item%rowtype;
          v_rc t_rc;
          v_ret v_rc%rowtype;
          v_self v_self%type;
          v_early v_late%type;
          v_late number;
        begin
          null;
        end;
        /
        """.trimIndent() + "\n"

    private val anchorFields = """
        create procedure p_fields is
          type t_rec is record (a number, b varchar2(5));
          v_rec t_rec;
          v_row item%rowtype;
          v_a v_rec.a%type;
          v_qty v_row.qty%type;
        begin
          null;
        end;
        /
        """.trimIndent() + "\n"

    private val anchorSpecification = """
        create package pk_anch as
          g_val number;
          g_name varchar2(10);
          procedure run;
        end;
        /
        """.trimIndent() + "\n"

    private val anchorBody = """
        create package body pk_anch as
          v_plain g_val%type;
          v_qual pk_anch.g_name%type;
          procedure run is
            g_name number;
            v_shadow g_name%type;
            v_spec pk_anch.g_name%type;
          begin
            null;
          end;
        end;
        /
        """.trimIndent() + "\n"

    private val defaultsSpecification = """
        create package pk_dflt as
          c_early constant number := 5;
          procedure early(p_a number default c_early);
          procedure later(p_a number default c_later);
          c_later constant number := 6;
          procedure formal(p_a number, p_b number default p_a);
          procedure selfy(p_s number default p_s);
          procedure shadow(c_early number, p_b number default c_early);
        end;
        /
        """.trimIndent() + "\n"

    private val defaultsBody = """
        create package body pk_dflt as
          procedure b_early(p_a number default c_early) is begin null; end;
          procedure b_formal(p_a number, p_b number default p_a) is begin null; end;
          procedure b_shadow(c_early number, p_b number default c_early) is begin null; end;
          procedure b_outer(p_o number) is
            procedure b_inner(p_i number default p_o) is begin null; end;
          begin
            null;
          end;
        end;
        /
        """.trimIndent() + "\n"

    private val partSpecification = "create package pk_part as\n  g_val number;\n  subtype t_amt is number;\nend;\n/\n"

    private val partBody = "create package body pk_part as\n" +
        "  \$if \$\$flag \$then procedure other is begin null; end; \$else g_val varchar2(5); subtype t_amt is varchar2(5); \$end\n" +
        "  procedure run is\n" +
        "    v t_amt;\n" +
        "  begin\n" +
        "    g_val := 1;\n" +
        "  end;\n" +
        "end;\n/\n"

    private val anchorFormals = """
        create procedure p_formals(item item.qty%type, p_b item.qty%type) is begin null; end;
        /
        create procedure p_nested is
          cursor c_rows(item item.qty%type) is select 1 n from dual;
          procedure p_inner(item item.qty%type) is begin null; end;
        begin
          null;
        end;
        /
        """.trimIndent() + "\n"

    private val sources = mapOf(
        "formals.sql" to anchorFormals,
        "ship.pks" to spec, "ship.pkb" to body, "report.sql" to report, "lost.pkb" to orphan,
        "anchor.sql" to anchorProcedure, "fields.sql" to anchorFields,
        "anchor.pks" to anchorSpecification, "anchor.pkb" to anchorBody,
        "same.sql" to (anchorSpecification + anchorBody).replace("pk_anch", "pk_same"),
        "dflt.pks" to defaultsSpecification, "dflt.pkb" to defaultsBody,
        "part.pks" to partSpecification, "part.pkb" to partBody
    )

    private fun scan(file: String, answer: (PlSqlVisitorContext, AstNode) -> String?): List<String> {
        val context = ProjectAnalysisContext.prepared(ProjectIndexPreparation().prepare(sources.map { (id, text) -> ProjectSource(FileId(id)) { text } }, concurrent = false))
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.VARIABLE_NAME, PlSqlGrammar.MEMBER_EXPRESSION, PlSqlGrammar.DATATYPE).forEach { name ->
                    answer(this.context, name)?.let { rows += "${name.token.line}:${name.tokens.joinToString("") { it.originalValue }}=$it" }
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source(file, sources.getValue(file)), listOf(check), FileId(file))
        return rows
    }

    private fun names(file: String) = scan(file) { context, node -> if (node.type === PlSqlGrammar.DATATYPE) null else context.nameBinding(node).toString() }

    private fun types(file: String) = scan(file) { context, node ->
        if (node.parent.type === PlSqlGrammar.CUSTOM_DATATYPE) context.typeBinding(node).toString() else null
    }

    @Test
    fun theCursorOfACursorForLoop() {
        assertThat(names("report.sql").filter { it.startsWith("5:") || it.startsWith("6:") || it.startsWith("7:") }).containsExactly(
            "5:c_items=Local(CURSOR@2:9)",
            "6:c_all=Local(CURSOR@3:9)",
            "7:c_missing=NothingLocal"
        )
        assertThat(names("ship.pkb").filter { line -> listOf("9:", "10:", "11:", "18:").any { line.startsWith(it) } }).containsExactly(
            // A cursor of the procedure, with a local variable as its actual.
            "9:c_items=Local(CURSOR@6:11)",
            "9:v_min=Local(VARIABLE@7:4)",
            // A cursor of the package body, and one of the specification in another file.
            "10:c_body=Local(CURSOR@2:9)",
            "11:c_open=Local(CURSOR@ship.pks:3:2)",
            // A cursor of the procedure hides the body's.
            "18:c_body=Local(CURSOR@14:11)"
        )
    }

    @Test
    fun aTypeOfTheSpecificationInAnotherFile() {
        assertThat(types("ship.pkb")).containsExactly(
            "3:t_line=Local(TYPE@ship.pks:2:2)",
            "4:pk_ship.t_line=Local(TYPE@ship.pks:2:2)",
            // A type of the procedure hides the specification's.
            "16:t_line=Local(TYPE@15:9)"
        )
        // The specification is not in the project: undecided.
        assertThat(types("lost.pkb")).containsExactly("2:t_line=Unknown[DECLARATION_OUTSIDE_FILE]")
    }

    @Test
    fun theOtherAnswersAgreeWithTheBinding() {
        val answers = scan("ship.pkb") { context, node ->
            if (node.type !== PlSqlGrammar.DATATYPE || node.token.line != 3) null
            else {
                val declared = context.declaredType(node) as DeclaredType.Project
                val range = declared.declaration.sourceRange
                "${context.declaredType(node).category} ${declared.declaration.fileId}:${range.startLine}:${range.startColumn} " +
                    "${(context.declaredType(node.firstChild.firstChild) as? DeclaredType.Record)?.fields}"
            }
        }
        // The same declaration the binding names; its fields are the specification's, not a record type of this file.
        assertThat(answers).containsExactly("3:t_line=Record(RECORD_TYPE) ship.pks:2:2 null")
    }

    /** The name a `%TYPE` or `%ROWTYPE` anchors, whole; with [heads], only the first segment of a qualified one. */
    private fun anchors(file: String, heads: Boolean = false) = scan(file) { context, node ->
        val parent = node.parent
        val head = parent.type === PlSqlGrammar.MEMBER_EXPRESSION && parent.firstChild === node && parent.parent.type === PlSqlGrammar.ANCHORED_DATATYPE
        if (if (heads) head else parent.type === PlSqlGrammar.ANCHORED_DATATYPE) context.nameBinding(node).toString() else null
    }

    @Test
    fun theNameAnAnchorReads() {
        assertThat(anchors("anchor.sql")).containsExactly(
            // A variable, and a parameter.
            "3:v_total=Local(VARIABLE@2:2)",
            "4:p_in=Local(PARAMETER@1:26)",
            // A table, a table's column and a view's column are no declaration of the file.
            "5:item=NothingLocal",
            "6:item.qty=NothingLocal",
            "7:item_view.qty=NothingLocal",
            "8:item=NothingLocal",
            // A cursor variable of a ref cursor type with a return type.
            "10:v_rc=Local(VARIABLE@9:2)",
            // Oracle rejects both, a name anchored by itself and one declared later (PLS-00320): nothing binds.
            "11:v_self=Unknown[UNSUPPORTED_REFERENCE]",
            "12:v_late=Unknown[UNSUPPORTED_REFERENCE]"
        )
    }

    @Test
    fun aFormalIsNotVisibleInTheDatatypesOfItsHeading() {
        // A formal named like the table its own anchor reads, or another formal's: the anchor reads the table.
        assertThat(anchors("formals.sql")).containsExactly(
            "1:item.qty=NothingLocal",
            "1:item.qty=NothingLocal",
            "4:item.qty=NothingLocal",
            "5:item.qty=NothingLocal"
        )
    }

    @Test
    fun theVariableBehindAFieldAnchor() {
        assertThat(anchors("fields.sql", heads = true)).containsExactly(
            "5:v_rec=Local(VARIABLE@3:2)",
            "6:v_row=Local(VARIABLE@4:2)"
        )
    }

    @Test
    fun anAnchorToAMemberOfTheOwnPackage() {
        // The specification in another file.
        assertThat(anchors("anchor.pkb")).containsExactly(
            "2:g_val=Local(VARIABLE@anchor.pks:2:2)",
            "3:pk_anch.g_name=Local(VARIABLE@anchor.pks:3:2)",
            // A variable of the procedure hides the specification's, which the package's name still reaches.
            "6:g_name=Local(VARIABLE@5:4)",
            "7:pk_anch.g_name=Local(VARIABLE@anchor.pks:3:2)"
        )
        // The specification in the same file: its own declarations.
        assertThat(anchors("same.sql")).containsExactly(
            "8:g_val=Local(VARIABLE@2:2)",
            "9:pk_same.g_name=Local(VARIABLE@3:2)",
            "12:g_name=Local(VARIABLE@11:4)",
            "13:pk_same.g_name=Local(VARIABLE@3:2)"
        )
    }

    @Test
    fun aDefaultReadsOnlyAnEarlierConstantOrAnEnclosingFormal() {
        assertThat(names("dflt.pks")).containsExactly(
            "3:c_early=Local(VARIABLE@2:2)",
            // Oracle rejects a constant declared later (PLS-00320), a formal of the same list (PLS-00227) and the formal itself.
            "4:c_later=Unknown[UNSUPPORTED_REFERENCE]",
            "6:p_a=Unknown[UNSUPPORTED_REFERENCE]",
            "7:p_s=Unknown[UNSUPPORTED_REFERENCE]",
            // A formal that has the name of the constant takes it, and is rejected as well.
            "8:c_early=Unknown[UNSUPPORTED_REFERENCE]"
        )
        // The specification in another file; a formal of the enclosing procedure is a valid default.
        assertThat(names("dflt.pkb")).containsExactly(
            "2:c_early=Local(VARIABLE@dflt.pks:2:2)",
            "3:p_a=Unknown[UNSUPPORTED_REFERENCE]",
            "4:c_early=Unknown[UNSUPPORTED_REFERENCE]",
            "6:p_o=Local(PARAMETER@5:20)"
        )
    }

    @Test
    fun aPartialBodyKeepsTheSpecificationMemberAsCandidate() {
        val rows = scan("part.pkb") { context, node ->
            val binding = if (node.type === PlSqlGrammar.DATATYPE) null
            else if (node.parent.type === PlSqlGrammar.CUSTOM_DATATYPE) context.typeBinding(node) else context.nameBinding(node)
            (binding as? NameBinding.Unknown)?.let { "${Uncertainty.CONDITIONAL_COMPILATION in it.reasons}:${it.candidate}" }
        }
        // The conditional text may redeclare each name, so none is decided; the specification's member is the one it falls back to.
        assertThat(rows).containsExactly(
            "4:t_amt=true:TYPE@part.pks:3:2",
            "6:g_val=true:VARIABLE@part.pks:2:2"
        )
    }
}
