//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.api.semantics.CallBinding
import com.felipebz.zpa.project.FileId
import com.felipebz.zpa.project.ProjectAnalysisContext
import com.felipebz.zpa.project.ProjectIndexPreparation
import com.felipebz.zpa.project.ProjectSource
import com.felipebz.zpa.squid.AstScanner
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/**
 * An object created several times in one file is the creation Oracle leaves in the database when it runs the file in
 * order, for every answer built from the declarations; creations in different files stay candidates together.
 */
@OptIn(ZpaExperimentalApi::class)
class RepeatedCreationTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private fun snapshot(vararg files: Pair<String, String>) =
        ProjectSnapshots.prepare(files.map { (id, text) -> ProjectSourceInput.ofText(id, text) }, false)

    private fun n(vararg segments: String) = ProjectQualifiedName.of(*segments)

    /** The attributes of the one type [name] the snapshot resolves, in order. */
    private fun attributes(snapshot: ProjectSnapshot, name: String = "kv_t"): List<String> {
        val resolution = snapshot.resolveNamedType(n(name))
        assertThat(resolution.status).isEqualTo(ProjectNamedTypeResolution.Status.RESOLVED)
        return (resolution.declaration.get() as ProjectStandaloneTypeView).attributes.map { it.name.toString().uppercase() }
    }

    private fun functionCall(snapshot: ProjectSnapshot, name: String = "zz_f") = snapshot.resolveCall(
        ProjectCallTarget.standalone(n(name)), ProjectCallKind.FUNCTION, ProjectCallArguments.of(listOf(ProjectCallArgument.positional()))
    )

    private fun formal(resolution: ProjectCallResolution): String {
        assertThat(resolution.status).isEqualTo(ProjectCallResolution.Status.RESOLVED)
        return resolution.selected.get().declaration.parameters.single().name.toString().uppercase()
    }

    private fun function(formal: String) = "create function zz_f($formal number) return number is begin return 1; end;\n/\n"

    @Test
    fun theLastOfSeveralReplacementsOfATypeIsTheType() {
        val snapshot = snapshot(
            "defs.sql" to "create or replace type kv_t as object (a number);\n/\n" +
                "create or replace type kv_t as object (a number, b varchar2(10));\n/\n" +
                "create or replace type kv_t as object (a number, b varchar2(10), c date);\n/\n"
        )

        assertThat(attributes(snapshot)).containsExactly("A", "B", "C")
        assertThat(snapshot.findDeclarations(n("kv_t")).declarations).hasSize(1)
        assertThat(snapshot.declarations).hasSize(1)
        assertThat(snapshot.declarationsFor("defs.sql").declarations.map { it.id.ordinal }).containsExactly(0)
    }

    private val callers = """
        create package pk_data as
          procedure take_object(x kv_t);
          procedure take_object(x number);
        end;
        /
    """.trimIndent()

    /** `call -> binding` for each call statement of [user], read with the [files] prepared together with it. */
    private fun bindings(files: Map<String, String>, user: String): List<String> {
        val project = ProjectAnalysisContext.prepared(
            ProjectIndexPreparation().prepare((files + ("user.sql" to user)).map { (id, text) -> ProjectSource(FileId(id)) { text } }, concurrent = false)
        )
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT)) {
                    val expression = statement.firstChild
                    val last = if (expression.type === PlSqlGrammar.OBJECT_REFERENCE) expression.lastChild else expression
                    val name = if (last.type === PlSqlGrammar.METHOD_CALL) last.firstChild else last
                    rows += expression.tokens.joinToString("") { it.originalValue } + " -> " + when (val binding = this.context.callBinding(name)) {
                        is CallBinding.Project -> binding.resolution.let { r ->
                            r.status.toString() + r.selected.map { s -> " (" + s.declaration.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
                        }
                        is CallBinding.Method -> binding.resolution.let { r ->
                            r.status.toString() + r.selected.map { s -> " (" + s.method.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
                        }
                        else -> binding.toString()
                    }
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, project).scanFile(Source("user.sql", user), listOf(check), FileId("user.sql"))
        return rows
    }

    @Test
    fun aConstructorAndAnElementOfACollectionAreTypedFromTheKeptCreation() {
        val files = mapOf(
            "defs.sql" to "create or replace type kv_t as object (a number);\n/\n" +
                "create or replace type kv_t as object (a number, b varchar2(10));\n/\n" +
                "create or replace type kv_list as table of kv_t;\n/\n" + callers
        )
        val user = """
            create procedure run_test is
              l kv_list;
            begin
              pk_data.take_object(kv_t(1, 'x'));
              pk_data.take_object(l(1));
            end;
            /
        """.trimIndent()

        assertThat(bindings(files, user)).containsExactly(
            "pk_data.take_object(kv_t(1,'x')) -> RESOLVED (kv_t)",
            "pk_data.take_object(l(1)) -> RESOLVED (kv_t)"
        )
    }

    @Test
    fun aMethodOfAValueBindsTheMethodsOfTheKeptCreation() {
        val files = mapOf(
            "defs.sql" to "create or replace type kv_t as object (a number);\n/\n" +
                "create or replace type kv_t as object (a number, member procedure tag(p number), member procedure tag(p varchar2));\n/\n"
        )
        val user = """
            create procedure run_test is
              v kv_t;
            begin
              v.tag(1);
              v.tag('x');
            end;
            /
        """.trimIndent()

        assertThat(bindings(files, user)).containsExactly("v.tag(1) -> RESOLVED (number)", "v.tag('x') -> RESOLVED (varchar2)")
    }

    @Test
    fun aPlainCreateOfAFunctionThatExistsFailsAndTheEarlierOneStays() {
        val snapshot = snapshot("defs.sql" to function("a") + function("b"))

        assertThat(formal(functionCall(snapshot))).isEqualTo("A")
        assertThat(snapshot.findDeclarations(n("zz_f")).declarations).hasSize(1)
    }

    @Test
    fun aReplacementOfAFunctionReplacesTheEarlierOne() {
        val snapshot = snapshot("defs.sql" to function("a") + function("b").replace("create ", "create or replace "))

        assertThat(formal(functionCall(snapshot))).isEqualTo("B")
    }

    @Test
    fun aCreationAfterADropIsTheCreation() {
        val snapshot = snapshot("defs.sql" to function("a") + "drop function zz_f;\n" + function("b"))

        assertThat(formal(functionCall(snapshot))).isEqualTo("B")
        assertThat(snapshot.findDeclarations(n("zz_f")).declarations).hasSize(1)
    }

    @Test
    fun aDropWithNoLaterCreationLeavesNothingFromTheFile() {
        val dropped = snapshot("defs.sql" to function("a") + "drop function zz_f;\n")

        assertThat(dropped.findDeclarations(n("zz_f")).declarations).isEmpty()
        assertThat(functionCall(dropped).status).isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)

        // The creations of other files are not touched.
        val other = snapshot("defs.sql" to function("a") + "drop function zz_f;\n", "other.sql" to function("b"))
        assertThat(formal(functionCall(other))).isEqualTo("B")
    }

    @Test
    fun aDropOfAnotherKindOfObjectIsNoDrop() {
        val snapshot = snapshot("defs.sql" to function("a") + "drop procedure zz_f;\n" + function("b"))

        assertThat(formal(functionCall(snapshot))).isEqualTo("A")
    }

    @Test
    fun aNameTakenByAnotherKindOfObjectIsNotCreatedAgain() {
        val snapshot = snapshot(
            "defs.sql" to "create type kv_t as object (a number);\n/\n" + function("a").replace("zz_f", "kv_t").replace("create ", "create or replace ")
        )

        assertThat(snapshot.findDeclarations(n("kv_t")).declarations.map { it.kind.name }).containsExactly("STANDALONE_TYPE")
    }

    @Test
    fun aNameTakenByATableIsNotCreatedAgain() {
        val snapshot = snapshot("defs.sql" to "create table zz_f (n number);\n" + function("a").replace("create ", "create or replace "))

        assertThat(snapshot.findDeclarations(n("zz_f")).declarations).isEmpty()
    }

    @Test
    fun aTypeWithADependentTypeKeepsTheEarlierCreationUnlessForced() {
        val head = "create or replace type kv_t as object (a number);\n/\ncreate or replace type kv_list as table of kv_t;\n/\n"
        val replacement = "create or replace type kv_t as object (a number, b number);\n/\n"
        val forced = "create or replace type kv_t force as object (a number, b number);\n/\n"

        assertThat(attributes(snapshot("defs.sql" to head + replacement))).containsExactly("A")
        assertThat(attributes(snapshot("defs.sql" to head + forced))).containsExactly("A", "B")
        // A type created after the replacement is not a dependent of it.
        assertThat(attributes(snapshot("defs.sql" to head.substringBefore("create or replace type kv_list") + replacement + head.substringAfter("/\n")))).containsExactly("A", "B")
    }

    @Test
    fun anObjectTypeWithAnAttributeOrAMethodOfTheTypeIsADependent() {
        val head = "create or replace type kv_t as object (a number);\n/\n"
        val replacement = "create or replace type kv_t as object (a number, b number);\n/\n"

        assertThat(attributes(snapshot("defs.sql" to head + "create type kv_box as object (item kv_t);\n/\n" + replacement))).containsExactly("A")
        assertThat(attributes(snapshot("defs.sql" to head + "create type kv_ref as object (item ref kv_t);\n/\n" + replacement))).containsExactly("A")
        assertThat(attributes(snapshot("defs.sql" to head + "create type kv_use as object (n number, member procedure put(p kv_t));\n/\n" + replacement)))
            .containsExactly("A")
        assertThat(attributes(snapshot("defs.sql" to head + "create type kv_sub under kv_t (c number);\n/\n" + replacement))).containsExactly("A")
    }

    @Test
    fun aPackageOrAFunctionThatUsesTheTypeDoesNotBlockItsReplacement() {
        val head = "create or replace type kv_t as object (a number);\n/\n" +
            "create or replace package pk_use as procedure put(p kv_t); end;\n/\n" +
            "create or replace function kv_make return kv_t is begin return null; end;\n/\n"
        val replacement = "create or replace type kv_t as object (a number, b number);\n/\n"

        assertThat(attributes(snapshot("defs.sql" to head + replacement))).containsExactly("A", "B")
    }

    @Test
    fun aTableColumnOfTheTypeBlocksItsReplacement() {
        val head = "create or replace type kv_t as object (a number);\n/\n"
        val replacement = "create or replace type kv_t as object (a number, b number);\n/\n"

        assertThat(attributes(snapshot("defs.sql" to head + "create table t_kv (id number, c kv_t);\n/\n" + replacement))).containsExactly("A")
        assertThat(attributes(snapshot("defs.sql" to head + "create table t_kv of kv_t;\n/\n" + replacement))).containsExactly("A")
        assertThat(attributes(snapshot("defs.sql" to head + "create table t_kv (id number, c kv_t);\n/\n" + forcedReplacement()))).containsExactly("A", "B")
    }

    private fun forcedReplacement() = "create or replace type kv_t force as object (a number, b number);\n/\n"

    @Test
    fun aDependentThatWasDroppedBeforeTheReplacementDoesNotBlockIt() {
        val head = "create or replace type kv_t as object (a number);\n/\n"
        val replacement = "create or replace type kv_t as object (a number, b number);\n/\n"

        assertThat(attributes(snapshot("defs.sql" to head + "create table t_kv (c kv_t);\n/\ndrop table t_kv;\n" + replacement)))
            .containsExactly("A", "B")
        assertThat(attributes(snapshot("defs.sql" to head + "create type kv_list as table of kv_t;\n/\ndrop type kv_list;\n" + replacement)))
            .containsExactly("A", "B")
        // A dependent that is itself replaced by one that does not name the type is no longer one.
        assertThat(attributes(snapshot("defs.sql" to head + "create type kv_list as table of kv_t;\n/\ncreate or replace type kv_list as table of number;\n/\n" + replacement)))
            .containsExactly("A", "B")
    }

    @Test
    fun aTypeWithDependentsIsNotDroppedUnlessForced() {
        val head = "create type kv_t as object (a number);\n/\ncreate type kv_list as table of kv_t;\n/\n"
        val again = "create type kv_t as object (a number, b number);\n/\n"

        assertThat(attributes(snapshot("defs.sql" to head + "drop type kv_t;\n" + again))).containsExactly("A")
        assertThat(attributes(snapshot("defs.sql" to head + "drop type kv_t force;\n" + again))).containsExactly("A", "B")
    }

    @Test
    fun aTypeCreatedWithoutADefinitionIsCompletedByTheNextCreation() {
        val snapshot = snapshot("defs.sql" to "create type kv_t;\n/\ncreate type kv_t as object (a number);\n/\n")

        assertThat(attributes(snapshot)).containsExactly("A")
        assertThat(snapshot.findDeclarations(n("kv_t")).declarations).hasSize(1)
    }

    @Test
    fun aRepeatedPackageSpecificationFollowsTheSameRules() {
        val replaced = snapshot(
            "defs.sql" to "create or replace package pk as procedure a; end;\n/\ncreate or replace package pk as procedure b; end;\n/\n"
        )
        assertThat(replaced.resolveCall(ProjectCallTarget.packageMember(n("pk"), ProjectIdentifier.fromSource("a")), ProjectCallKind.PROCEDURE, ProjectCallArguments.none()).status)
            .isEqualTo(ProjectCallResolution.Status.NOT_FOUND_IN_PROJECT)
        assertThat(replaced.resolveCall(ProjectCallTarget.packageMember(n("pk"), ProjectIdentifier.fromSource("b")), ProjectCallKind.PROCEDURE, ProjectCallArguments.none()).status)
            .isEqualTo(ProjectCallResolution.Status.RESOLVED)

        val plain = snapshot("defs.sql" to "create package pk as procedure a; end;\n/\ncreate package pk as procedure b; end;\n/\n")
        assertThat(plain.findDeclarations(n("pk")).declarations).hasSize(1)
        assertThat(plain.findPackageSubprograms(n("pk"), ProjectIdentifier.fromSource("a")).declarations).hasSize(1)
        assertThat(plain.findPackageSubprograms(n("pk"), ProjectIdentifier.fromSource("b")).declarations).isEmpty()
    }

    @Test
    fun aPackageBodyIsKeptByItsOwnRules() {
        val spec = "create or replace package pk as procedure run; end;\n/\n"
        val body = "create or replace package body pk as procedure run is begin null; end; end;\n/\n"
        val run = ProjectIdentifier.fromSource("run")

        // The last replacement is the body, and the specification is not touched by it.
        val replaced = snapshot("defs.sql" to spec + body + body)
        val members = replaced.findPackageSubprograms(n("pk"), run).declarations
        assertThat(members.map { it.role }).containsExactly(ProjectDeclarationRole.SPECIFICATION, ProjectDeclarationRole.BODY)
        assertThat(members.last().sourceRange.startLine).isEqualTo(5)

        // A plain create of a body that exists fails.
        val plain = snapshot("defs.sql" to spec + body.replace("or replace ", "") + body.replace("or replace ", ""))
        assertThat(plain.findPackageSubprograms(n("pk"), run).declarations.last().sourceRange.startLine).isEqualTo(3)

        // DROP PACKAGE removes the specification and the body.
        val dropped = snapshot("defs.sql" to spec + body + "drop package pk;\n" + spec)
        assertThat(dropped.findDeclarations(n("pk")).declarations.map { it.role }).containsExactly(ProjectDeclarationRole.SPECIFICATION)
        assertThat(dropped.findPackageSubprograms(n("pk"), run).declarations.map { it.role }).containsExactly(ProjectDeclarationRole.SPECIFICATION)

        // DROP PACKAGE BODY removes the body only.
        val bodyDropped = snapshot("defs.sql" to spec + body + "drop package body pk;\n")
        assertThat(bodyDropped.findPackageSubprograms(n("pk"), run).declarations.map { it.role }).containsExactly(ProjectDeclarationRole.SPECIFICATION)
    }

    @Test
    fun creationsInDifferentFilesStayAmbiguous() {
        val functions = snapshot("a.sql" to function("a"), "b.sql" to function("b"))
        assertThat(functionCall(functions).status).isEqualTo(ProjectCallResolution.Status.AMBIGUOUS)

        val types = snapshot(
            "a.sql" to "create or replace type kv_t as object (a number);\n/\n",
            "b.sql" to "create or replace type kv_t as object (b number);\n/\n"
        )
        assertThat(types.resolveNamedType(n("kv_t")).status).isEqualTo(ProjectNamedTypeResolution.Status.AMBIGUOUS)

        // Only the creation a file keeps is a candidate of that file.
        val repeated = snapshot(
            "a.sql" to function("a") + function("c").replace("create ", "create or replace "),
            "b.sql" to function("b")
        )
        val resolution = functionCall(repeated)
        assertThat(resolution.status).isEqualTo(ProjectCallResolution.Status.AMBIGUOUS)
        assertThat(resolution.candidates.map { it.declaration.parameters.single().name.toString().uppercase() }).containsExactly("C", "B")
    }
}
