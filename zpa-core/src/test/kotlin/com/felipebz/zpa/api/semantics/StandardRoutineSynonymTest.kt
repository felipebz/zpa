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
import com.felipebz.zpa.api.project.ProjectCallArgument
import com.felipebz.zpa.api.project.ProjectCallArguments
import com.felipebz.zpa.api.project.ProjectCallKind
import com.felipebz.zpa.api.project.ProjectCallTarget
import com.felipebz.zpa.api.project.ProjectQualifiedName
import com.felipebz.zpa.project.*
import com.felipebz.zpa.squid.AstScanner
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/**
 * A one-segment name that STANDARD or DBMS_STANDARD declares as a routine is that routine, whatever a public synonym of
 * the same name leads to: neither the binding of the call nor the type of an actual reads the synonym. A public synonym
 * of any other name is followed.
 */
class StandardRoutineSynonymTest {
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
        create function yard.zz_n(p number) return date is begin return null; end;
        /
        create function yard.zz_s(p varchar2) return date is begin return null; end;
        /
        create procedure yard.zz_p(p number) is begin null; end;
        /
    """.trimIndent()

    private fun datatype(name: String) = ProjectExternalDatatype.of(name, null, null, null, null, null)
    private fun parameter(name: String, type: String) =
        ProjectExternalSubprogramParameter.of(name, ProjectExternalMethodParameter.Mode.IN, datatype(type), null, false)

    private fun metadata(more: ProjectExternalMetadata.Builder.() -> Unit = {}) = ProjectExternalMetadata.builder("fixture")
        .completeSchema("APP")
        .completePublicSynonyms()
        .synonym(ProjectExternalSynonym.of("PUBLIC", "EXP", "YARD", "ZZ_N", null))
        .synonym(ProjectExternalSynonym.of("PUBLIC", "LENGTH", "YARD", "ZZ_S", null))
        .synonym(ProjectExternalSynonym.of("PUBLIC", "LOGIN_USER", "YARD", "ZZ_LU", null))
        .synonym(ProjectExternalSynonym.of("PUBLIC", "RAISE_APPLICATION_ERROR", "YARD", "ZZ_P", null))
        .synonym(ProjectExternalSynonym.of("PUBLIC", "ZZ_PUB", "YARD", "ZZ_S", null))
        .subprogram(ProjectExternalSubprogram.function("YARD", null, "ZZ_LU", null, emptyList(), datatype("NUMBER")))
        .apply(more)
        .build()

    private fun actualBindings(metadata: ProjectExternalMetadata, user: String): List<String> {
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
                    val text = expression.tokens.joinToString("") { it.originalValue }
                    rows += text + " -> " + when (val binding = this.context.callBinding(name)) {
                        is CallBinding.Project -> binding.resolution.let { r ->
                            r.status.toString() + r.selected.map { s -> " (" + s.declaration.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
                        }
                        else -> binding.toString()
                    }
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source("user.sql", user), listOf(check), FileId("user.sql"))
        return rows
    }

    private fun resolve(metadata: ProjectExternalMetadata, name: String, kind: ProjectCallKind = ProjectCallKind.FUNCTION, arguments: Int = 1) =
        ProjectSnapshots.prepare(listOf(ProjectSourceInput.ofText("project.sql", project)), false).preferring(app, metadata).resolveCall(
            ProjectCallTarget.written(ProjectQualifiedName.of(name)), kind, ProjectCallArguments.of(List(arguments) { ProjectCallArgument.positional() })
        )

    @Test
    fun aStandardRoutineIsNotBoundThroughAPublicSynonym() {
        val md = metadata()
        for (name in listOf("exp", "length")) {
            val call = resolve(md, name)
            assertThat(call.status).`as`(name).isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)
            assertThat(call.synonyms).`as`(name).isEmpty()
        }
        val candidates = ProjectSnapshots.prepare(listOf(ProjectSourceInput.ofText("project.sql", project)), false).preferring(app, md)
            .findCallCandidates(ProjectCallTarget.written(ProjectQualifiedName.of("length")))
        assertThat(candidates.status).isEqualTo(ProjectCallCandidates.Status.NOT_FOUND_IN_PROJECT)
        assertThat(candidates.synonyms).isEmpty()
    }

    @Test
    fun aDbmsStandardRoutineIsNotBoundThroughAPublicSynonym() {
        val md = metadata()
        val function = resolve(md, "login_user", arguments = 0)
        assertThat(function.status).isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)
        assertThat(function.synonyms).isEmpty()
        val procedure = resolve(md, "raise_application_error", ProjectCallKind.PROCEDURE)
        assertThat(procedure.status).isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)
        assertThat(procedure.synonyms).isEmpty()
    }

    @Test
    fun aPublicSynonymOfAnotherNameIsFollowed() {
        val call = resolve(metadata(), "zz_pub")
        assertThat(call.status).isEqualTo(ProjectCallResolution.Status.RESOLVED)
        assertThat(call.selected.get().declaration.qualifiedName).isEqualTo(ProjectQualifiedName.of("yard", "zz_s"))
        assertThat(call.synonyms.single().isPublic).isTrue()
    }

    @Test
    fun aRoutineOfTheMetadatasStandardPackageIsNotBoundThroughAPublicSynonym() {
        val md = metadata {
            synonym(ProjectExternalSynonym.of("PUBLIC", "ZZ_RELEASE_FN", "YARD", "ZZ_S", null))
            synonym(ProjectExternalSynonym.of("PUBLIC", "ZZ_RELEASE_PROC", "YARD", "ZZ_S", null))
            subprogram(ProjectExternalSubprogram.function("SYS", "STANDARD", "ZZ_RELEASE_FN", 1, listOf(parameter("P", "VARCHAR2")), datatype("NUMBER")))
            subprogram(ProjectExternalSubprogram.function("SYS", "DBMS_STANDARD", "ZZ_RELEASE_PROC", 1, listOf(parameter("P", "VARCHAR2")), datatype("NUMBER")))
        }
        for (name in listOf("zz_release_fn", "zz_release_proc")) {
            assertThat(resolve(md, name).status).`as`(name).isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)
        }
        // The same names without those packages in the metadata are ordinary synonyms.
        val without = ProjectExternalMetadata.builder("fixture").completeSchema("APP").completePublicSynonyms()
            .synonym(ProjectExternalSynonym.of("PUBLIC", "ZZ_RELEASE_FN", "YARD", "ZZ_S", null)).build()
        assertThat(resolve(without, "zz_release_fn").status).isEqualTo(ProjectCallResolution.Status.RESOLVED)
    }

    @Test
    fun theTypeOfAnActualIsThatOfTheStandardRoutine() {
        val user = """
            create procedure run_test is
            begin
              g_api.put(exp(1));
              g_api.put(length('abc'));
              g_api.put(login_user);
              g_api.put(zz_pub('abc'));
            end;
            /
        """.trimIndent()
        assertThat(actualBindings(metadata(), user)).containsExactly(
            "g_api.put(exp(1)) -> RESOLVED (number)",
            "g_api.put(length('abc')) -> RESOLVED (number)",
            "g_api.put(login_user) -> RESOLVED (varchar2)",
            "g_api.put(zz_pub('abc')) -> RESOLVED (date)"
        )
    }
}
