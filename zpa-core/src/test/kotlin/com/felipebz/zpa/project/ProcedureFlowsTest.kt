//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

import com.felipebz.zpa.squid.ConditionalCompilationSettings
import com.felipebz.zpa.squid.PlSqlConfiguration
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class ProcedureFlowsTest {

    private val chain = mapOf(
        "first.sql" to """
            create or replace procedure step_one(p_left number) is
            begin
              if p_left > 0 then
                step_two(p_left - 1);
              else
                null;
              end if;
            end;
            /
        """.trimIndent(),
        "second.sql" to """
            create or replace procedure step_two(p_left number) is
            begin
              step_one(p_left);
              step_three;
            end;
            /
            create or replace procedure step_three is
            begin
              raise program_error;
            end;
            /
        """.trimIndent()
    )

    @Test
    fun sharedRecursiveLoggerDoesNotMultiplyPaths() {
        val source = buildString {
            appendLine("create package pk_steps as procedure step_1(p number); end;")
            appendLine("/")
            appendLine("create package body pk_steps as")
            appendLine("procedure fail_it;")
            appendLine("procedure log_it(p varchar2) is begin if p is null then fail_it; else null; end if; end;")
            appendLine("procedure fail_it is begin log_it('failure'); raise_application_error(-20003, 'failure'); end;")
            for (level in 40 downTo 1) {
                appendLine("procedure step_$level(p number) is begin log_it('step');")
                if (level < 40) repeat(2) { appendLine("step_${level + 1}(p);") }
                appendLine("end;")
            }
            appendLine("end;")
            appendLine("/")
            appendLine("create procedure run_steps is begin pk_steps.step_1(1); end;")
            appendLine("/")
        }
        val project = flows(mapOf("steps.sql" to source))
        assertTimeoutPreemptively(Duration.ofSeconds(10)) {
            assertThat(project.of("RUN_STEPS")).isEqualTo(Flow.CONTINUES)
        }
    }

    @Test
    fun aRecursiveChainAcrossFilesGetsTheSameAnswerWhereverTheQuestionStarts() {
        val forward = flows(chain)
        val forwardAnswers = listOf("STEP_ONE", "STEP_TWO").map { forward.of(it) }
        val backward = flows(chain)
        val backwardAnswers = listOf("STEP_TWO", "STEP_ONE").map { backward.of(it) }.reversed()
        assertThat(forwardAnswers).isEqualTo(backwardAnswers).containsExactly(Flow.CONTINUES, Flow.STOPS)
    }

    @Test
    fun questionsAskedAtTheSameTimeGetTheAnswersAskedOneByOne() {
        val expected = flows(chain).let { flows -> NAMES.map { flows.of(it) } }
        val shared = flows(chain)
        val pool = Executors.newFixedThreadPool(8)
        try {
            val answers = pool.invokeAll((1..64).map { round -> Callable { NAMES.shuffled(java.util.Random(round.toLong())).associateWith { shared.of(it) } } })
                .map { it.get() }
            answers.forEach { answer -> assertThat(NAMES.map { answer.getValue(it) }).isEqualTo(expected) }
        } finally {
            pool.shutdown()
        }
    }

    @Test
    fun aBodyWithGotoOrAnUndecidedSelectionHasNoFlow() {
        val flows = flows(mapOf("units.sql" to """
            create or replace procedure jumps is
            begin
              goto finish;
              <<finish>>
              raise program_error;
            end;
            /
            create or replace procedure selects is
            begin
              ${'$'}if ${'$'}${'$'}feature_on ${'$'}then
                raise program_error;
              ${'$'}else
                null;
              ${'$'}end
            end;
            /
            create or replace procedure calls_unknown is
            begin
              not_in_project(1);
            end;
            /
            create or replace procedure unknown_then_raises is
            begin
              not_in_project(1);
              raise program_error;
            end;
            /
        """.trimIndent()))
        assertThat(listOf("JUMPS", "SELECTS", "CALLS_UNKNOWN", "UNKNOWN_THEN_RAISES").map { flows.of(it) })
            .containsExactly(Flow.UNKNOWN, Flow.UNKNOWN, Flow.UNKNOWN, Flow.STOPS)
    }

    @Test
    fun aDecidedSelectionKeepsTheFlow() {
        val settings = ConditionalCompilationSettings.of("feature_on:true", null)
        val flows = flows(mapOf("units.sql" to """
            create or replace procedure selects is
            begin
              ${'$'}if ${'$'}${'$'}feature_on ${'$'}then
                raise program_error;
              ${'$'}else
                null;
              ${'$'}end
            end;
            /
        """.trimIndent()), settings)
        assertThat(flows.of("SELECTS")).isEqualTo(Flow.STOPS)
    }

    private class Flows(private val index: ProjectSymbolIndex) {
        fun of(name: String): Flow =
            index.procedureFlows.ofDeclaration(index.findOccurrences(QualifiedName(OracleIdentifier.fromSource(name))).single().declaration)
    }

    private fun flows(files: Map<String, String>, settings: ConditionalCompilationSettings = ConditionalCompilationSettings.NONE): Flows {
        val configuration = PlSqlConfiguration(StandardCharsets.UTF_8, true, settings)
        val result = ProjectIndexPreparation(ProjectDeclarationExtractor(configuration))
            .prepare(files.map { (name, text) -> ProjectSource(FileId(name)) { text } }, concurrent = false)
        return Flows(result.index)
    }

    private companion object {
        val NAMES = listOf("STEP_ONE", "STEP_TWO", "STEP_THREE")
    }
}
