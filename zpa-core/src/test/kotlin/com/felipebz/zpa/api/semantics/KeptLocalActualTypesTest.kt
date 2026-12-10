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

/** The types a call kept local gives its actuals, for a caller that resolves the call by other means. */
class KeptLocalActualTypesTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val api = "create package g_api as\n  function tag(k varchar2, v number) return varchar2;\n  function tag(k varchar2, v varchar2) return varchar2;\nend;\n/\n"

    private val metadata = ProjectExternalMetadata.builder("test").completeSchema("SHOP").completePublicSynonyms()
        .relation(
            ProjectExternalRelation.of(
                "SHOP", "YARD_T", true, listOf(
                    ProjectExternalColumn.of("AMOUNT", 1, ProjectExternalDatatype.of("NUMBER", null, null, null, null, null)),
                    ProjectExternalColumn.of("LABEL", 2, ProjectExternalDatatype.of("VARCHAR2", null, 10, ProjectExternalDatatype.LengthSemantics.BYTE, null, null))
                )
            )
        )
        .build()

    private fun procedure(vararg statements: String) =
        "create procedure p_use is\n  l_text varchar2(100);\n  l_cond varchar2(30);\nbegin\n" + statements.joinToString("") { "  $it\n" } + "end;\n/\n"

    private fun render(binding: CallBinding): String = when (binding) {
        is CallBinding.KeptLocal -> "${binding.reason} " + binding.actualTypes.joinToString(prefix = "[", postfix = "]") { it.family.map { family -> family.name }.orElse(it.kind.name) }
        else -> binding.toString()
    }

    /** The binding of each call of `g_api`, in the code and then in the dynamic texts of the unit, in order. */
    private fun bindings(unit: String): List<String> {
        val external = ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("SHOP"), ProjectSchemaPaths.none())
        val context = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(listOf(ProjectSource(FileId("api.sql")) { api }, ProjectSource(FileId("u.sql")) { unit }), concurrent = false)
        )
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            private fun calls(root: AstNode) = root.getDescendants(PlSqlGrammar.METHOD_CALL).map { it.firstChild }
                .filter { name -> name.tokens.joinToString("") { it.originalValue }.startsWith("g_api", ignoreCase = true) }

            override fun leaveFile(node: AstNode) {
                calls(node).forEach { rows += render(this.context.callBinding(it)) }
                for (statement in node.getDescendants(PlSqlGrammar.EXECUTE_IMMEDIATE_STATEMENT)) {
                    val text = this.context.dynamicSql(statement.children[2]) ?: continue
                    calls(text.root).forEach { rows += render(this.context.callBinding(it)) }
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("u.sql", unit), listOf(check), FileId("u.sql"))
        return rows
    }

    @Test
    fun aCallOfADynamicTextWithAnUnknownPartKeepsTheTypesOfItsActuals() {
        assertThat(bindings(procedure(
            "execute immediate 'select g_api.tag(''k'', y.amount) from yard_t y where ' || l_cond || ' = 1' into l_text;",
            "execute immediate 'select g_api.tag(''k'', y.label) from yard_t y where ' || l_cond || ' = 1' into l_text;",
            "execute immediate 'select g_api.tag(''k'', 1) from dual where ' || l_cond || ' = 1' into l_text;",
            "execute immediate 'select g_api.tag(''k'', ''x'') from dual where ' || l_cond || ' = 1' into l_text;"
        ))).containsExactly(
            "INCOMPLETE [CHARACTER, NUMERIC]",
            "INCOMPLETE [CHARACTER, CHARACTER]",
            "INCOMPLETE [CHARACTER, NUMERIC]",
            "INCOMPLETE [CHARACTER, CHARACTER]"
        )
    }

    @Test
    fun anActualThatTheTextLeavesUnknownHasNoType() {
        // The value of the part is written into the actual; the table named by the part may be any table.
        assertThat(bindings(procedure(
            "execute immediate 'select g_api.tag(''k'', ' || l_cond || ') from dual' into l_text;",
            "execute immediate 'select g_api.tag(''k'', y.amount) from ' || l_cond || ' y' into l_text;"
        ))).containsExactly(
            "INCOMPLETE [CHARACTER, UNKNOWN]",
            "INCOMPLETE [CHARACTER, UNKNOWN]"
        )
    }

    @Test
    fun aCallOfTheCodeThatAMissingSpecificationMayHideKeepsTheTypesOfItsActuals() {
        // The specification of box_t is not in the project: a member of it may take the name g_api.
        assertThat(bindings(
            "create package body box_t as\n  procedure run is\n    l_text varchar2(100);\n  begin\n" +
                "    select g_api.tag('k', 1) into l_text from dual;\n" +
                "    select g_api.tag('k', y.label) into l_text from yard_t y;\n" +
                "  end;\nend;\n/\n"
        )).containsExactly(
            "INCOMPLETE [CHARACTER, NUMERIC]",
            "INCOMPLETE [CHARACTER, CHARACTER]"
        )
    }
}
