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
import com.felipebz.zpa.metadata.Block
import com.felipebz.zpa.metadata.FormsMetadata
import com.felipebz.zpa.parser.PlSqlParser
import com.felipebz.zpa.project.FileId
import com.felipebz.zpa.project.ProjectAnalysisContext
import com.felipebz.zpa.project.ProjectIndexPreparation
import com.felipebz.zpa.project.ProjectSource
import com.felipebz.zpa.squid.*
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/** The result of the Oracle Forms built-ins, with the Forms metadata of the scan. */
class FormsBuiltInTest {

    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val forms = FormsMetadata().apply { blocks = listOf(Block("ORDERS", arrayOf("TOTAL"))) }

    private val specs = "create package pk_slot as\n  procedure add_value(p_col varchar2, p_val varchar2);\n" +
        "  procedure add_value(p_col varchar2, p_val number);\n  procedure add_value(p_col varchar2, p_val date);\nend;\n/\n" +
        "create package pk_flag as\n  procedure take(p boolean);\n  procedure take(p number);\nend;\n/\n"

    private fun analyze(text: String, forms: FormsMetadata?, project: String = specs, query: PlSqlVisitorContext.(AstNode) -> List<String>): List<String> {
        val prepared = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation().prepare(listOf("specs.sql" to project, "u.sql" to text).map { (id, t) -> ProjectSource(FileId(id)) { t } }, concurrent = false)
        )
        val root = PlSqlParser.create(PlSqlConfiguration(StandardCharsets.UTF_8, false)).parse(text)
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                rows += context.query(node)
            }
        }
        PlSqlAstWalker(SemanticAnalysisPipeline(prepared).create(FileId("u.sql")).all + check)
            .walk(PlSqlVisitorContext(root, Source("u.sql", text), forms), SemanticScanCapabilities(createProjectAnalysis(prepared)))
        return rows
    }

    private fun text(node: AstNode) = node.tokens.joinToString("") { it.originalValue }

    /** `call=category` for the value of each assignment of [text]. */
    private fun assigned(text: String, forms: FormsMetadata?, project: String = specs) = analyze(text, forms, project) { root ->
        root.getDescendants(PlSqlGrammar.ASSIGNMENT_STATEMENT).map { assignment ->
            val call = assignment.getFirstDescendant(PlSqlGrammar.METHOD_CALL)
            "${text(call)}=${valueCategory(call)}"
        }
    }

    /** `status formal` of each call of a procedure of the project in [text]. */
    private fun bound(text: String, forms: FormsMetadata?) = analyze(text, forms) { root ->
        root.getDescendants(PlSqlGrammar.CALL_STATEMENT).map { statement ->
            val typed = (callBinding(statement.getFirstDescendant(PlSqlGrammar.METHOD_CALL).firstChild) as CallBinding.Project).resolution
            typed.status.toString() + typed.selected.map { " " + it.declaration.parameters.last().typeRef.name }.orElse("")
        }
    }

    private fun block(vararg statements: String) = "declare\n  v varchar2(100);\nbegin\n" + statements.joinToString("") { "  $it\n" } + "end;\n/\n"

    @Test
    fun nameInIsACharacterStringWithFormsMetadata() {
        val text = block("v := name_in('ORDERS.TOTAL');")
        assertThat(assigned(text, forms)).containsExactly("name_in('ORDERS.TOTAL')=Scalar(CHARACTER)")
        assertThat(assigned(text, null).single()).doesNotContain("Scalar")
    }

    @Test
    fun aDeclarationOfTheFileOrOfTheProjectTakesTheName() {
        val local = "declare\n  v varchar2(100);\n  function name_in(p varchar2) return number is begin return 1; end;\nbegin\n  v := name_in('ORDERS.TOTAL');\nend;\n/\n"
        assertThat(assigned(local, forms)).containsExactly("name_in('ORDERS.TOTAL')=Scalar(NUMERIC)")
        val project = specs + "create function name_in(p varchar2) return date is begin return sysdate; end;\n/\n"
        assertThat(assigned(block("v := name_in('ORDERS.TOTAL');"), forms, project)).containsExactly("name_in('ORDERS.TOTAL')=Scalar(DATETIME)")
    }

    @Test
    fun aBuiltInsResultChoosesTheOverload() {
        val text = block("pk_slot.add_value('START', name_in('ORDERS.TOTAL'));", "pk_flag.take(form_success);", "pk_flag.take(show_alert('ASK'));")
        assertThat(bound(text, forms)).containsExactly("RESOLVED varchar2", "RESOLVED boolean", "RESOLVED number")
        assertThat(bound(text, null)).containsExactly("AMBIGUOUS", "AMBIGUOUS", "AMBIGUOUS")
    }

    @Test
    fun eachReturnTypeOfTheBuiltIns() {
        val text = block(
            "v := get_item_property('ORDERS.TOTAL', 1);", "v := show_alert('ASK');", "v := checkbox_checked('ORDERS.TOTAL');",
            "v := get_group_char_cell('ORDERS.TOTAL', 1);", "v := get_group_number_cell('ORDERS.TOTAL', 1);", "v := get_group_date_cell('ORDERS.TOTAL', 1);"
        )
        assertThat(assigned(text, forms)).containsExactly(
            "get_item_property('ORDERS.TOTAL',1)=Scalar(CHARACTER)",
            "show_alert('ASK')=Scalar(NUMERIC)",
            "checkbox_checked('ORDERS.TOTAL')=Scalar(BOOLEAN)",
            "get_group_char_cell('ORDERS.TOTAL',1)=Scalar(CHARACTER)",
            "get_group_number_cell('ORDERS.TOTAL',1)=Scalar(NUMERIC)",
            "get_group_date_cell('ORDERS.TOTAL',1)=Scalar(DATETIME)"
        )
    }

    @Test
    fun aGroupCellResultChoosesTheOverloadOfAnOuterCall() {
        val text = block("pk_slot.add_value('START', get_group_number_cell('ORDERS.TOTAL', 1));", "pk_slot.add_value('START', get_group_char_cell('ORDERS.TOTAL', 1));")
        assertThat(bound(text, forms)).containsExactly("RESOLVED number", "RESOLVED varchar2")
        assertThat(bound(text, null)).containsExactly("AMBIGUOUS", "AMBIGUOUS")
    }

    /** `name=category` for the value of each assignment of [text], a name written without parentheses. */
    private fun assignedNames(text: String, forms: FormsMetadata?, project: String = specs) = analyze(text, forms, project) { root ->
        root.getDescendants(PlSqlGrammar.ASSIGNMENT_STATEMENT).map { assignment ->
            val name = assignment.children[2].let { if (it.type === PlSqlGrammar.VARIABLE_NAME) it else it.getFirstDescendant(PlSqlGrammar.VARIABLE_NAME) }
            "${text(name)}=${valueCategory(name)}"
        }
    }

    @Test
    fun aBuiltInWithoutArgumentsWrittenWithoutParentheses() {
        val text = "declare\n  b boolean;\nbegin\n  b := form_success;\n  b := form_failure;\n  b := form_fatal;\nend;\n/\n"
        assertThat(assignedNames(text, forms)).containsExactly("form_success=Scalar(BOOLEAN)", "form_failure=Scalar(BOOLEAN)", "form_fatal=Scalar(BOOLEAN)")
        assertThat(assignedNames(text, null)).noneMatch { it.endsWith("Scalar(BOOLEAN)") }
        // A function of the project takes the name.
        val project = specs + "create function form_success return number is begin return 1; end;\n/\n"
        assertThat(assignedNames(text, forms, project).first()).isNotEqualTo("form_success=Scalar(BOOLEAN)")
    }
}
