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

/** STANDARD declares LONG as a subtype of VARCHAR2 and LONG RAW as a subtype of RAW: overloads bind as for those. */
class LongOverloadTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private fun type(name: String, length: Int? = null) = ProjectExternalDatatype.of(
        name, null, length, length?.let { ProjectExternalDatatype.LengthSemantics.BYTE }, null, null
    )

    private val metadata = ProjectExternalMetadata.builder("fixture").completeSchema("APP")
        .relation(ProjectExternalRelation.of("APP", "YARD_T", true, listOf(
            ProjectExternalColumn.of("ID", 1, type("NUMBER")),
            ProjectExternalColumn.of("LABEL", 2, type("VARCHAR2", 10)),
            ProjectExternalColumn.of("BODY", 3, type("LONG")),
            ProjectExternalColumn.of("PIC", 4, type("LONG RAW"))
        )))
        .build()

    private val tables = "create table yard_ddl (id number, body long, pic long raw);\n"

    private val api = """
        create package pk_long as
          procedure lv(v long);
          procedure lv(v varchar2);
          procedure ln(v long);
          procedure ln(v number);
          procedure ld(v long);
          procedure ld(v date);
          procedure lr(v long raw);
          procedure lr(v clob);
          procedure lc(v long);
          procedure lc(v clob);
          procedure store(k varchar2, v long);
          procedure store(k varchar2, v clob);
          procedure store(k varchar2, v blob);
          procedure lng(k varchar2, v long);
          procedure lng(k varchar2, v number);
          procedure lz(v long raw);
          procedure lz(v long);
          procedure lx(v long);
          procedure lx(v number);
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

    /** `call -> status last-parameter-type` for each `pk_long.` call of [user], a call from another file. */
    private fun projectCalls(user: String): List<String> {
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                node.getDescendants(PlSqlGrammar.METHOD_CALL).filter { it.tokens.first().originalValue == "pk_long" }.forEach { call ->
                    val binding = this.context.callBinding(call.firstChild) as CallBinding.Project
                    val resolution = binding.resolution
                    val selected = resolution.selected.map { " " + it.declaration.parameters.last().typeRef.name.toString().uppercase() }.orElse("")
                    rows += "${call.tokens.joinToString("") { it.originalValue }} -> ${resolution.status}$selected"
                }
            }
        }
        scan(context(mapOf("api.sql" to api, "tables.sql" to tables, "u.sql" to user)), user, check)
        return rows
    }

    private val caller = """
        create procedure run_long(l_raw raw, l_vc varchar2, l_lng long, l_clob clob, l_blob blob) is
          l_row yard_t%rowtype;
          l_body yard_t.body%type;
          l_pic yard_t.pic%type;
          l_dbody yard_ddl.body%type;
          l_dpic yard_ddl.pic%type;
        begin
          pk_long.lv('a');
          pk_long.ln(1);
          pk_long.ln('a');
          pk_long.ln(l_lng);
          pk_long.ld('a');
          pk_long.lr('a');
          pk_long.lr(l_raw);
          pk_long.lc('a');
          pk_long.lc(l_vc);
          pk_long.store('k', l_lng);
          pk_long.store('k', l_clob);
          pk_long.store('k', l_blob);
          pk_long.store('k', 'abc');
          pk_long.lng('k', l_row.id);
          pk_long.lz(l_clob);
          pk_long.lz(l_blob);
          pk_long.store('k', l_body);
          pk_long.store('k', l_dbody);
          pk_long.lx(l_pic);
          pk_long.lx(l_dpic);
        end;
        /
    """.trimIndent() + "\n"

    @Test
    fun aCallFromAnotherUnitBindsLongAsVarchar2AndLongRawAsRaw() {
        assertThat(projectCalls(caller)).containsExactly(
            // LONG and VARCHAR2 are one type to Oracle: PLS-00307.
            "pk_long.lv('a') -> AMBIGUOUS",
            "pk_long.ln(1) -> RESOLVED NUMBER",
            "pk_long.ln('a') -> RESOLVED LONG",
            "pk_long.ln(l_lng) -> RESOLVED LONG",
            "pk_long.ld('a') -> RESOLVED LONG",
            "pk_long.lr('a') -> RESOLVED LONG RAW",
            "pk_long.lr(l_raw) -> RESOLVED LONG RAW",
            "pk_long.lc('a') -> RESOLVED LONG",
            "pk_long.lc(l_vc) -> RESOLVED LONG",
            "pk_long.store('k',l_lng) -> RESOLVED LONG",
            "pk_long.store('k',l_clob) -> RESOLVED CLOB",
            "pk_long.store('k',l_blob) -> RESOLVED BLOB",
            "pk_long.store('k','abc') -> RESOLVED LONG",
            "pk_long.lng('k',l_row.id) -> RESOLVED NUMBER",
            // A CLOB does not convert to LONG RAW, a BLOB does not convert to LONG.
            "pk_long.lz(l_clob) -> RESOLVED LONG",
            "pk_long.lz(l_blob) -> RESOLVED LONG RAW",
            // A column of LONG is a character value; one of LONG RAW is a raw value, which a number rejects.
            "pk_long.store('k',l_body) -> RESOLVED LONG",
            "pk_long.store('k',l_dbody) -> RESOLVED LONG",
            "pk_long.lx(l_pic) -> RESOLVED LONG",
            "pk_long.lx(l_dpic) -> RESOLVED LONG"
        )
    }

    private val localSpec = """
        create package pk_loc as
          procedure lv(v long);
          procedure lv(v varchar2);
          procedure ln(v long);
          procedure ln(v number);
          procedure lr(v long raw);
          procedure lr(v clob);
          procedure store(k varchar2, v long);
          procedure store(k varchar2, v clob);
          procedure store(k varchar2, v blob);
          procedure lng(k varchar2, v long);
          procedure lng(k varchar2, v number);
          procedure lz(v long raw);
          procedure lz(v long);
          procedure run_inside;
        end;
        /
    """.trimIndent() + "\n"

    private val localBody = """
        create package body pk_loc as
          procedure lv(v long) is begin null; end;
          procedure lv(v varchar2) is begin null; end;
          procedure ln(v long) is begin null; end;
          procedure ln(v number) is begin null; end;
          procedure lr(v long raw) is begin null; end;
          procedure lr(v clob) is begin null; end;
          procedure store(k varchar2, v long) is begin null; end;
          procedure store(k varchar2, v clob) is begin null; end;
          procedure store(k varchar2, v blob) is begin null; end;
          procedure lng(k varchar2, v long) is begin null; end;
          procedure lng(k varchar2, v number) is begin null; end;
          procedure lz(v long raw) is begin null; end;
          procedure lz(v long) is begin null; end;
          procedure run_inside is
            l_raw raw(10);
            l_vc varchar2(10);
            l_lng long;
            l_clob clob;
            l_blob blob;
            l_row yard_t%rowtype;
            l_body yard_t.body%type;
          begin
            lv('a');
            ln(1);
            ln('a');
            ln(l_lng);
            lr('a');
            lr(l_raw);
            store('k', l_lng);
            store('k', l_clob);
            store('k', l_blob);
            store('k', 'abc');
            store('k', l_body);
            lng('k', l_row.id);
            lz(l_clob);
            lz(l_blob);
          end;
        end;
        /
    """.trimIndent() + "\n"

    /** `call -> status declaration` for each call statement of the body of `pk_loc`. */
    private fun localCalls(): List<String> {
        val text = localSpec + localBody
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
    fun aCallInsideThePackageBodyBindsLongAsVarchar2AndLongRawAsRaw() {
        assertThat(localCalls()).containsExactly(
            "lv('a') -> AMBIGUOUS",
            "ln(1) -> RESOLVED procedure ln(v number)",
            "ln('a') -> RESOLVED procedure ln(v long)",
            "ln(l_lng) -> RESOLVED procedure ln(v long)",
            "lr('a') -> RESOLVED procedure lr(v long raw)",
            "lr(l_raw) -> RESOLVED procedure lr(v long raw)",
            "store('k',l_lng) -> RESOLVED procedure store(k varchar2, v long)",
            "store('k',l_clob) -> RESOLVED procedure store(k varchar2, v clob)",
            "store('k',l_blob) -> RESOLVED procedure store(k varchar2, v blob)",
            "store('k','abc') -> RESOLVED procedure store(k varchar2, v long)",
            "store('k',l_body) -> RESOLVED procedure store(k varchar2, v long)",
            "lng('k',l_row.id) -> RESOLVED procedure lng(k varchar2, v number)",
            "lz(l_clob) -> RESOLVED procedure lz(v long)",
            "lz(l_blob) -> RESOLVED procedure lz(v long raw)"
        )
    }
}
