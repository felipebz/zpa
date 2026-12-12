//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.checks

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.*
import com.felipebz.zpa.api.project.ProjectExternalDatatype.LengthSemantics
import com.felipebz.zpa.checks.verifier.PlSqlCheckVerifier
import com.felipebz.zpa.checks.verifier.ProjectPlSqlCheckVerifier
import com.felipebz.zpa.checks.verifier.ProjectTestSource
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ColumnIntoSmallerVariableCheckTest : BaseCheckTest() {

    private fun text(name: String, length: Int, semantics: LengthSemantics?) = ProjectExternalDatatype.of(name, null, length, semantics, null, null)
    private fun number(precision: Int?, scale: Int?) = ProjectExternalDatatype.of("NUMBER", null, null, null, precision, scale)

    private val metadata = ProjectExternalMetadata.builder("test").completeSchema("APP")
        .relation(ProjectExternalRelation.of("APP", "CRATE", true, listOf(
            ProjectExternalColumn.of("ID", 1, number(null, null)),
            ProjectExternalColumn.of("CODE", 2, text("VARCHAR2", 10, LengthSemantics.CHAR)),
            ProjectExternalColumn.of("WIDE", 3, text("VARCHAR2", 5, LengthSemantics.CHAR)),
            ProjectExternalColumn.of("PAD", 4, text("CHAR", 10, LengthSemantics.BYTE)),
            ProjectExternalColumn.of("NAME", 5, text("NVARCHAR2", 10, LengthSemantics.CHAR)),
            ProjectExternalColumn.of("HASH", 6, ProjectExternalDatatype.of("RAW", null, 16, LengthSemantics.BYTE, null, null)),
            ProjectExternalColumn.of("QTY", 7, number(6, 0)),
            ProjectExternalColumn.of("PRICE", 8, number(7, 2)),
            ProjectExternalColumn.of("LOOSE", 9, number(null, null)),
            ProjectExternalColumn.of("WIDE2", 10, text("VARCHAR2", 10, LengthSemantics.CHAR))
        )))
        .relation(ProjectExternalRelation.of("APP", "BIN", true, listOf(ProjectExternalColumn.of("SHORT_CODE", 1, text("VARCHAR2", 3, LengthSemantics.BYTE)))))
        .build()

    private val fixture = getPath("column_into_smaller_variable.sql")

    @Test
    fun withMetadata() {
        PlSqlCheckVerifier.verifyWithExternalContext(fixture, ColumnIntoSmallerVariableCheck(), ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP")))
    }

    @Test
    fun withoutMetadataNothingIsReported(@TempDir dir: File) {
        val unmarked = File(dir, "unmarked.sql").apply { writeText(File(fixture).readText().replace(Regex("-- Noncompliant.*"), "")) }
        PlSqlCheckVerifier.verify(unmarked.path, ColumnIntoSmallerVariableCheck())
    }

    private val tables = ProjectTestSource(
        "tables.sql",
        """
        create table bin_tag (code varchar2(10), label varchar2(4 char), qty number(6), tag char);
        """.trimIndent()
    )

    private val readers = ProjectTestSource(
        "readers.sql",
        """
        create procedure read_tags(p_qty number) is
          v_code  varchar2(5);
          v_wide  varchar2(10);
          v_label varchar2(3);
          v_qty   number(4);
          v_tag   varchar2(1);
        begin
          select code into v_code from bin_tag where qty = p_qty; -- Noncompliant {{Column "CODE" holds up to 10 bytes, but "V_CODE" holds 5: a longer value raises ORA-06502.}}
          select label into v_label from bin_tag where qty = p_qty; -- Noncompliant {{Column "LABEL" holds up to 4 characters, but "V_LABEL" holds 3: a longer value raises ORA-06502.}}
          select qty into v_qty from bin_tag where qty = p_qty; -- Noncompliant
          select code into v_wide from bin_tag where qty = p_qty;
          select tag into v_tag from bin_tag where qty = p_qty;
        end;
        /
        """.trimIndent()
    )

    @Test
    fun aTableCreatedInAnotherFileOfTheProject() {
        ProjectPlSqlCheckVerifier.verifyWithExternalContext(
            listOf(tables, readers), ColumnIntoSmallerVariableCheck(), ProjectExternalContext.of(ProjectExternalMetadata.none(), ProjectIdentifier.fromSource("APP"))
        )
    }

    @Test
    fun theMetadataComesBeforeTheTableOfTheSources() {
        val narrower = ProjectExternalMetadata.builder("test").completeSchema("APP")
            .relation(ProjectExternalRelation.of("APP", "BIN_TAG", true, listOf(
                ProjectExternalColumn.of("CODE", 1, text("VARCHAR2", 5, LengthSemantics.CHAR)),
                ProjectExternalColumn.of("LABEL", 2, text("VARCHAR2", 3, LengthSemantics.CHAR)),
                ProjectExternalColumn.of("QTY", 3, number(4, 0)),
                ProjectExternalColumn.of("TAG", 4, text("CHAR", 1, LengthSemantics.CHAR))
            )))
            .build()
        val unmarked = ProjectTestSource(readers.fileName, readers.contents.replace(Regex("-- Noncompliant.*"), ""))
        ProjectPlSqlCheckVerifier.verifyWithExternalContext(
            listOf(tables, unmarked), ColumnIntoSmallerVariableCheck(), ProjectExternalContext.of(narrower, ProjectIdentifier.fromSource("APP"))
        )
    }

    @Test
    fun aSubtypeOfAPackageInAnotherFile() {
        val spec = ProjectTestSource(
            "pk_sizes.pks",
            """
            create package pk_sizes as
              subtype t_short is varchar2(5);
              subtype t_long is varchar2(10);
            end;
            /
            """.trimIndent()
        )
        val reader = ProjectTestSource(
            "read_crates.sql",
            """
            create procedure read_crates(p_id number) is
              v_short pk_sizes.t_short;
              v_long  pk_sizes.t_long;
            begin
              select code into v_short from crate where id = p_id; -- Noncompliant
              select code into v_long from crate where id = p_id;
            end;
            /
            """.trimIndent()
        )
        ProjectPlSqlCheckVerifier.verifyWithExternalContext(
            listOf(spec, reader), ColumnIntoSmallerVariableCheck(), ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP"))
        )
    }
}
