//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.checks

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.*
import com.felipebz.zpa.checks.verifier.PlSqlCheckVerifier
import com.felipebz.zpa.checks.verifier.ProjectPlSqlCheckVerifier
import com.felipebz.zpa.checks.verifier.ProjectTestSource
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class NullTestOnNotNullColumnCheckTest : BaseCheckTest() {

    private fun code(nullable: Boolean?) = listOf(ProjectExternalColumn.of("CODE", 1, null, nullable))

    private val metadata = ProjectExternalMetadata.builder("test").completeSchema("APP")
        .relation(ProjectExternalRelation.of("APP", "ORDERS", true, listOf(
            ProjectExternalColumn.of("CODE", 1, null, false),
            ProjectExternalColumn.of("NOTE", 2, null, true)
        )))
        .relation(ProjectExternalRelation.of("APP", "ITEMS", true, code(false)))
        // NOT NULL, and a primary key: no row holds null.
        .relation(ProjectExternalRelation.of("APP", "NN_TAB", true, code(false)))
        .relation(ProjectExternalRelation.of("APP", "PK_TAB", true, code(false)))
        // NOT NULL ENABLE NOVALIDATE, NOT NULL DISABLE and NOT NULL DEFERRABLE show NULLABLE = 'Y'.
        .relation(ProjectExternalRelation.of("APP", "NOVALIDATE_TAB", true, code(true)))
        .relation(ProjectExternalRelation.of("APP", "DISABLED_TAB", true, code(true)))
        .relation(ProjectExternalRelation.of("APP", "DEFERRED_TAB", true, code(true)))
        // CHECK (code IS NOT NULL) shows NULLABLE = 'Y' too, and still keeps every row from null.
        .relation(ProjectExternalRelation.of("APP", "CHECK_TAB", true, code(false)))
        // A view's column over a NOT NULL column, and over the outer-joined side of a join.
        .relation(ProjectExternalRelation.view("APP", "NN_VIEW", true, code(false)))
        .relation(ProjectExternalRelation.view("APP", "OJ_VIEW", true, code(true)))
        .relation(ProjectExternalRelation.of("APP", "UNSTATED_TAB", true, code(null)))
        .build()

    private val fixture = getPath("null_test_on_not_null_column.sql")

    @Test
    fun withMetadata() {
        PlSqlCheckVerifier.verifyWithExternalContext(
            fixture, NullTestOnNotNullColumnCheck(), ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP"))
        )
    }

    @Test
    fun withoutMetadataNothingIsReported(@TempDir dir: File) {
        val text = File(fixture).readLines().filterNot { it.trimStart().removePrefix("--").trimStart().startsWith("^") }
            .joinToString("\n").replace("-- Noncompliant", "--")
        val unmarked = File(dir, "unmarked.sql").apply { writeText(text) }
        PlSqlCheckVerifier.verify(unmarked.path, NullTestOnNotNullColumnCheck())
        PlSqlCheckVerifier.verifyWithExternalContext(
            unmarked.path, NullTestOnNotNullColumnCheck(),
            ProjectExternalContext.of(ProjectExternalMetadata.none(), ProjectIdentifier.fromSource("APP"))
        )
    }

    @Test
    fun theTablesCreatedInTheSourcesWithoutMetadata() {
        PlSqlCheckVerifier.verifyWithExternalContext(
            getPath("null_test_on_not_null_column_source_tables.sql"), NullTestOnNotNullColumnCheck(),
            ProjectExternalContext.of(ProjectExternalMetadata.none(), ProjectIdentifier.fromSource("APP"))
        )
    }

    @Test
    fun aCheckConstraintOfATableInAnotherFile() {
        val tables = """
            create table bin_box (
              a number check (a is not null),
              b number,
              c number not null,
              d number,
              e number,
              f number,
              g number check (g is not null) disable,
              h number,
              k number,
              m number not null deferrable,
              constraint bin_box_b check (b is not null),
              constraint bin_box_d check ("D" IS NOT NULL) novalidate,
              constraint bin_box_e check (e is not null and e > 0),
              constraint bin_box_h check (h is not null) deferrable initially deferred
            );
            alter table bin_box add constraint bin_box_f check (f is not null);
            alter table bin_box add primary key (k);
        """.trimIndent()
        val queries = """
            create procedure count_boxes is
              n number;
            begin
              select count(*) into n from bin_box where a is null; -- Noncompliant {{Column "A" is never null, so this condition is always false.}}
              select count(*) into n from bin_box where b is not null; -- Noncompliant {{Column "B" is never null, so this condition is always true.}}
              select count(*) into n from bin_box where c is null; -- Noncompliant
              select count(*) into n from bin_box where d is null;
              select count(*) into n from bin_box where e is null; -- Noncompliant
              select count(*) into n from bin_box where f is null; -- Noncompliant
              select count(*) into n from bin_box where g is null;
              select count(*) into n from bin_box where h is null;
              select count(*) into n from bin_box where k is null; -- Noncompliant
              select count(*) into n from bin_box where m is null;
            end;
            /
        """.trimIndent()
        ProjectPlSqlCheckVerifier.verifyWithExternalContext(
            listOf(ProjectTestSource("tables.sql", tables), ProjectTestSource("count_boxes.sql", queries)),
            NullTestOnNotNullColumnCheck(),
            ProjectExternalContext.of(ProjectExternalMetadata.none(), ProjectIdentifier.fromSource("APP"))
        )
    }

}
