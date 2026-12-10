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
import com.felipebz.zpa.api.project.ProjectCallArgument
import com.felipebz.zpa.api.project.ProjectCallArguments
import com.felipebz.zpa.api.project.ProjectCallKind
import com.felipebz.zpa.api.project.ProjectCallTarget
import com.felipebz.zpa.api.project.ProjectQualifiedName
import com.felipebz.zpa.api.project.*
import com.felipebz.zpa.project.*
import com.felipebz.zpa.squid.AstScanner
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/**
 * The routines STANDARD and DBMS_STANDARD declare are the database's own: a database whose STANDARD lacks a routine runs
 * a public synonym of that name, one whose STANDARD has it never does, and metadata without the database's names uses
 * the fixed list.
 */
class DatabaseStandardRoutinesTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val app = ProjectIdentifier.fromSource("APP")

    private val project = """
        create package g_api as
          procedure put(p varchar2);
          procedure put(p number);
          procedure put(p date);
        end;
        /
        create function yard.zz_nv2(a number, b number, c number) return date is begin return null; end;
        /
        create function yard.zz_n(p number) return date is begin return null; end;
        /
    """.trimIndent()

    private val olderDatabase = listOf("ABS", "EXP", "LENGTH", "NVL", "SYSDATE")

    private fun metadata(databaseNames: List<String>?) = ProjectExternalMetadata.builder("fixture")
        .completeSchema("APP")
        .completePublicSynonyms()
        .synonym(ProjectExternalSynonym.of("PUBLIC", "NVL2", "YARD", "ZZ_NV2", null))
        .synonym(ProjectExternalSynonym.of("PUBLIC", "EXP", "YARD", "ZZ_N", null))
        .apply { if (databaseNames != null) standardRoutines(databaseNames) }
        .build()

    private fun actualBinding(metadata: ProjectExternalMetadata, call: String): String {
        val user = "create procedure run_test is\nbegin\n  $call;\nend;\n/\n"
        val external = ProjectExternalContext.of(metadata, app, ProjectSchemaPaths.none())
        val context = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(mapOf("project.sql" to project, "user.sql" to user).map { (name, text) -> ProjectSource(FileId(name)) { text } }, concurrent = false)
        )
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT)) {
                    val expression = statement.firstChild
                    val last = if (expression.type === PlSqlGrammar.OBJECT_REFERENCE) expression.lastChild else expression
                    val name = if (last.type === PlSqlGrammar.METHOD_CALL) last.firstChild else last
                    rows += when (val binding = this.context.callBinding(name)) {
                        is CallBinding.Project -> binding.resolution.let { r ->
                            r.status.toString() + r.selected.map { s -> " (" + s.declaration.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
                        }
                        else -> binding.toString()
                    }
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("user.sql", user), listOf(check), FileId("user.sql"))
        return rows.single()
    }

    private fun resolve(metadata: ProjectExternalMetadata, name: String, arguments: Int) =
        ProjectSnapshots.prepare(listOf(ProjectSourceInput.ofText("project.sql", project)), false).preferring(app, metadata).resolveCall(
            ProjectCallTarget.written(ProjectQualifiedName.of(name)), ProjectCallKind.FUNCTION, ProjectCallArguments.of(List(arguments) { ProjectCallArgument.positional() })
        )

    private fun declares(metadata: ProjectExternalMetadata, name: String) = ProjectStandardRoutines.declares(ProjectIdentifier.fromSource(name), metadata)

    @Test
    fun aPublicSynonymOfARoutineTheDatabasesStandardLacksIsFollowed() {
        val call = resolve(metadata(olderDatabase), "nvl2", 3)
        assertThat(call.status).isEqualTo(ProjectCallResolution.Status.RESOLVED)
        assertThat(call.selected.get().declaration.qualifiedName).isEqualTo(ProjectQualifiedName.of("yard", "zz_nv2"))
        assertThat(call.synonyms.single().isPublic).isTrue()
    }

    @Test
    fun theTypeOfAnActualIsThatOfTheSynonymsTargetWhenTheDatabasesStandardLacksTheRoutine() {
        assertThat(actualBinding(metadata(olderDatabase), "g_api.put(nvl2(1, 2, 3))")).isEqualTo("RESOLVED (date)")
    }

    @Test
    fun withoutTheDatabasesNamesTheFixedListKeepsTheRoutineAheadOfTheSynonym() {
        val md = metadata(null)
        val call = resolve(md, "nvl2", 3)
        assertThat(call.status).isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)
        assertThat(call.synonyms).isEmpty()
        assertThat(actualBinding(md, "g_api.put(nvl2(1, 2, 3))")).isNotEqualTo("RESOLVED (date)")
    }

    @Test
    fun aRoutineTheDatabasesStandardHasIsNeverFollowed() {
        val md = metadata(olderDatabase)
        val call = resolve(md, "exp", 1)
        assertThat(call.status).isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)
        assertThat(call.synonyms).isEmpty()
        assertThat(actualBinding(md, "g_api.put(exp(1))")).isEqualTo("RESOLVED (number)")
    }

    @Test
    fun theDatabasesNamesReplaceTheFixedList() {
        val md = metadata(olderDatabase)
        assertThat(declares(md, "exp")).isTrue()
        assertThat(declares(md, "sysdate")).isTrue()
        assertThat(declares(md, "nvl2")).isFalse()
        assertThat(declares(md, "json_value")).isFalse()
        assertThat(declares(metadata(null), "nvl2")).isTrue()
        assertThat(declares(metadata(null), "json_value")).isTrue()
        assertThat(declares(ProjectExternalMetadata.none(), "nvl2")).isTrue()
        assertThat(declares(md, "zz_pub")).isFalse()
    }

    @Test
    fun aSubprogramTheMetadataHoldsUnderStandardCountsWhateverNamesTheDatabaseGave() {
        val md = ProjectExternalMetadata.builder("fixture")
            .standardRoutines(olderDatabase)
            .subprogram(ProjectExternalSubprogram.function("SYS", "STANDARD", "ZZ_HELD", 1, emptyList(), ProjectExternalDatatype.of("NUMBER", null, null, null, null, null)))
            .build()
        assertThat(declares(md, "zz_held")).isTrue()
    }

    @Test
    fun theDatabasesNamesAreNeitherEmptyNorBlank() {
        assertThatThrownBy { ProjectExternalMetadata.builder("fixture").standardRoutines(emptyList()) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { ProjectExternalMetadata.builder("fixture").standardRoutines(listOf("EXP", " ")) }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
