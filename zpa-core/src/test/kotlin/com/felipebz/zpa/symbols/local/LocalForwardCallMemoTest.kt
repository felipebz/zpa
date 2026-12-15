//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.symbols.local

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.ProjectSnapshots
import com.felipebz.zpa.api.project.ProjectSourceInput
import com.felipebz.zpa.api.project.ProjectTypedCallResolution
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Calls of one file alike in everything but one part never share an answer. */
@OptIn(ZpaExperimentalApi::class)
class LocalForwardCallMemoTest {
    private fun selectedParameter(call: LocalCallAnalysis): String {
        val typed = call.typed!!
        assertThat(typed.status).isEqualTo(ProjectTypedCallResolution.Status.RESOLVED)
        return typed.selected.get().declaration.parameters.single().name.originalSpelling
    }

    @Test
    fun theSameCallInTwoCompilationSchemasBindsTheSchemasOwnPackage() {
        val snapshot = ProjectSnapshots.prepare(
            listOf(
                ProjectSourceInput.ofText("app_ledger.sql", "create package app.pk_ledger as\n  procedure post(p_amount number);\nend;\n/\n"),
                ProjectSourceInput.ofText("archive_ledger.sql", "create package archive.pk_ledger as\n  procedure post(p_note number);\nend;\n/\n")
            ),
            false
        )
        val source = "create procedure app.run_post is\nbegin\n  pk_ledger.post(1);\nend;\n/\n" +
            "create procedure archive.run_post is\nbegin\n  pk_ledger.post(1);\nend;\n/\n"
        val calls = LocalForwardCallTest().analyze(source, snapshot).calls.filter { it.target.toString() == "pk_ledger.post" }
        assertThat(calls.map { it.outcome }).containsExactly(LocalCallOutcome.PROJECT, LocalCallOutcome.PROJECT)
        assertThat(calls.map(::selectedParameter)).containsExactly("p_amount", "p_note")
    }

    @Test
    fun theSameCallWrittenPositionalAndNamedBindsByItsNotation() {
        val snapshot = ProjectSnapshots.prepare(
            listOf(ProjectSourceInput.ofText("pk_ledger.sql", "create package pk_ledger as\n  procedure post(p_amount number);\n  procedure post(p_note number);\nend;\n/\n")),
            false
        )
        val source = "create procedure run_post is\nbegin\n  pk_ledger.post(1);\n  pk_ledger.post(p_note => 1);\nend;\n/\n"
        val calls = LocalForwardCallTest().analyze(source, snapshot).calls.filter { it.target.toString() == "pk_ledger.post" }
        assertThat(calls.map { it.typed!!.status }).containsExactly(ProjectTypedCallResolution.Status.AMBIGUOUS, ProjectTypedCallResolution.Status.RESOLVED)
        assertThat(selectedParameter(calls[1])).isEqualTo("p_note")
    }
}
