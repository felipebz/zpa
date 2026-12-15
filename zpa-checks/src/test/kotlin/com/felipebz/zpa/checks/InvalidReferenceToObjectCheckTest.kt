//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.zpa.checks.verifier.PlSqlCheckVerifier
import com.felipebz.zpa.metadata.Block
import com.felipebz.zpa.metadata.FormsMetadata
import com.felipebz.zpa.metadata.FormsParameter
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class InvalidReferenceToObjectCheckTest : BaseCheckTest() {

    @Test
    fun test() {
        val metadata = FormsMetadata()
        metadata.alerts = listOf("foo")
        metadata.blocks = listOf(Block("foo", arrayOf("item1")))
        metadata.lovs = listOf("foo")
        PlSqlCheckVerifier.verify(getPath("invalid_reference_to_object.sql"), InvalidReferenceToObjectCheck(), metadata)
    }

    private fun forms(vararg parameters: String) = FormsMetadata().apply {
        blocks = listOf(Block("ORDERS", arrayOf("REGION_ID", "CODE")), Block("LINES", arrayOf("ORDER_ID")))
        this.parameters = parameters.map { FormsParameter(it) }
    }

    /** [fixture] with its issue markers removed: no issue is expected there. */
    private fun unmarked(dir: File, fixture: String) =
        File(dir, "unmarked.sql").apply { writeText(File(getPath(fixture)).readText().replace("-- Noncompliant", "--")) }.path

    @Test
    fun aHostVariableOfARecordGroupQueryNamesABlockAndAnItemOfTheForm() {
        PlSqlCheckVerifier.verify(getPath("invalid_reference_to_host_variable.sql"), InvalidReferenceToObjectCheck(), forms())
    }

    @Test
    fun withoutMetadataNoHostVariableIsReported(@TempDir dir: File) {
        PlSqlCheckVerifier.verify(unmarked(dir, "invalid_reference_to_host_variable.sql"), InvalidReferenceToObjectCheck())
    }

    @Test
    fun aParameterIsCheckedOnlyAgainstAListThatHasSome(@TempDir dir: File) {
        PlSqlCheckVerifier.verify(getPath("invalid_reference_to_parameter.sql"), InvalidReferenceToObjectCheck(), forms("P_REGION"))
        PlSqlCheckVerifier.verify(unmarked(dir, "invalid_reference_to_parameter.sql"), InvalidReferenceToObjectCheck(), forms("P_REGION", "P_KIND"))
        // An empty list may mean that the metadata does not list the parameters.
        PlSqlCheckVerifier.verify(unmarked(dir, "invalid_reference_to_parameter.sql"), InvalidReferenceToObjectCheck(), forms())
    }

    @Test
    fun globalsSystemVariablesUnqualifiedNamesAndTriggerCorrelationNamesAreNotChecked() {
        PlSqlCheckVerifier.verify(getPath("invalid_reference_to_host_variable_ignored.sql"), InvalidReferenceToObjectCheck(), forms("P_REGION"))
    }

    @Test
    fun theQueryAndWhereTextsOfFormsBuiltInsAreChecked() {
        PlSqlCheckVerifier.verify(getPath("invalid_reference_to_query_text.sql"), InvalidReferenceToObjectCheck(), forms())
    }

    @Test
    fun withoutMetadataNoQueryTextIsReported(@TempDir dir: File) {
        PlSqlCheckVerifier.verify(unmarked(dir, "invalid_reference_to_query_text.sql"), InvalidReferenceToObjectCheck())
    }

    @Test
    fun anIssueInAQueryTextCoversTheReferenceAsTheFileWritesIt() {
        PlSqlCheckVerifier.verify(getPath("invalid_reference_to_query_text_range.sql"), InvalidReferenceToObjectCheck(), forms())
    }
}
