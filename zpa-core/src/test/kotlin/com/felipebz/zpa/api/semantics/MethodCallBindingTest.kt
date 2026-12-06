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

/**
 * A method called through a value, `SELF` or the type name binds the methods of the receiver's declared type and its
 * supertypes, held by the project in other files, with the actuals typed as for package calls.
 */
class MethodCallBindingTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val crate = """
        create or replace type crate_t as object (n number,
          member procedure tag(p varchar2),
          member procedure init(p char),
          member procedure num(p number),
          member procedure only_base(p number),
          member procedure note(p number),
          member procedure only_date(p date),
          member function when_f(p date) return number,
          static procedure st_date(p date),
          member function size_of return number,
          static procedure make(p number)
        ) not final;
        /
    """.trimIndent()

    private val box = """
        create or replace type box_t under crate_t (
          overriding member function size_of return number,
          member procedure tag(p number),
          member procedure init(p varchar2),
          member procedure num(p pls_integer)
        );
        /
        create or replace type body box_t as
          overriding member function size_of return number is begin return 1; end;
          member procedure tag(p number) is begin self.tag('x'); tag('y'); end;
          member procedure init(p varchar2) is begin self.num(1); end;
          member procedure num(p pls_integer) is begin null; end;
        end;
        /
    """.trimIndent()

    private val wing = """
        create or replace type wing_t under crate_t (
          member procedure tag(p number),
          member procedure note(p date),
          member procedure run
        );
        /
        create or replace type body wing_t as
          member procedure tag(p number) is begin null; end;
          member procedure note(p date) is begin null; end;
          member procedure run is
          begin
            tag('7');
            only_base(1);
            note(1);
            self.tag('7');
            self.only_base(1);
            self.only_date(1);
          end;
        end;
        /
    """.trimIndent()

    private val paneSpec = """
        create or replace type pane_t under crate_t (
          member procedure tag(p number),
          member procedure note(p date),
          member procedure run
        );
        /
    """.trimIndent()

    private val paneBody = """
        create or replace type body pane_t as
          member procedure tag(p number) is begin null; end;
          member procedure note(p date) is begin null; end;
          member procedure run is
          begin
            tag('7');
            only_base(1);
            note(1);
            self.tag('7');
            self.only_base(1);
            self.only_date(1);
          end;
        end;
        /
    """.trimIndent()

    private val shared = """
        create table depot (code varchar2(6), qty number);
        create or replace type st_t as object (n number, static procedure s(p number), member procedure s(p varchar2));
        /
        create or replace package pk1 is procedure only_date(p date); end;
        /
        create or replace package pk_hold is g_box box_t; end;
        /
        create or replace type box_tab as table of box_t;
        /
        create or replace type job_t as object (reporter box_t, items box_tab, member procedure go);
        /
        create or replace type body job_t as
          member procedure go is begin self.reporter.tag(1); reporter.init('x'); self.items(1).tag('x'); end;
        end;
        /
        create or replace type orphan_t under missing_t (member procedure tag(p number));
        /
        create or replace package ov is procedure p(a varchar2); procedure p(a number); end;
        /
        create or replace package fr2 is procedure run(p_box box_t); end;
        /
    """.trimIndent()
    private val typeNameTypes = """
        create type method_base_t as object (n number,
          member procedure tag(p number),
          member procedure tag(p varchar2, q number),
          member procedure only_base(p number),
          member function who return varchar2,
          member function opt(a number default null, b number default null) return number,
          member function size_of return number,
          member procedure setn(p number),
          static function make(p number) return method_base_t
        ) not final;
        /
        create type method_sub_t under method_base_t (
          member procedure tag(p varchar2),
          overriding member function who return varchar2
        );
        /
        create type group_base_t as object (n number, member procedure measure(p number)) not final;
        /
        create type group_sub_t under group_base_t (member procedure measure(p pls_integer));
        /
        create type lvl_base_t as object (
          n number, member function m(p number, q varchar2) return varchar2
        ) not final;
        /
        create type lvl_sub_t under lvl_base_t (
          member function m(p pls_integer, q date) return varchar2
        );
        /
        create type method_other_t as object (n number);
        /
        create type mix_t as object (
          n number,
          static procedure s(p number),
          member procedure s(p varchar2),
          static procedure k(o mix_t, q number),
          member procedure k(q number),
          member function e(self in mix_t, p number) return number
        );
        /
    """.trimIndent()

    private val typeNameCaller = """
        create procedure type_name_calls is
          l_base method_base_t;
          l_sub method_sub_t;
          l_other method_other_t;
          l_mix mix_t;
          l_group group_sub_t;
          l_level lvl_sub_t;
          l_v varchar2(30);
          l_s varchar2(30);
          n number;
        begin
          method_base_t.tag(l_base,1);
          method_base_t.tag(l_base,'x',1);
          method_base_t.tag(self=>l_base,p=>1);
          method_base_t.tag(p=>1,self=>l_base);
          method_base_t.tag(l_base,p=>1);
          method_base_t.tag(l_sub,1);
          n:=method_sub_t.who(l_base);
          method_sub_t.only_base(l_base,1);
          method_sub_t.tag(l_sub,1);
          method_sub_t.tag(l_sub,'7');
          method_base_t.tag(l_sub,'7');
          n:=method_base_t.who(l_sub);
          method_base_t.tag(l_other,1);
          method_base_t.tag(1,2);
          method_base_t.tag(null,1);
          n:=method_base_t.who();
          n:=method_base_t.size_of(l_base);
          n:=method_base_t.opt(method_base_t.make(1));
          method_base_t.setn(l_base,5);
          method_base_t.setn(method_base_t(1),5);
          mix_t.s(1);
          mix_t.s(l_mix,'x');
          mix_t.s('x');
          mix_t.k(l_mix,1);
          l_mix.k(l_mix,1);
          n:=mix_t.e(l_mix,1);
          n:=mix_t.e(1,l_mix);
          group_sub_t.measure(l_group,n);
          l_s:=l_level.m(1,l_v);
          l_s:=l_level.m(n,l_v);
          l_s:=l_level.m(1,sysdate);
          l_s:=l_level.m(1,outside_pkg.f);
          l_s:=lvl_sub_t.m(l_level,1,outside_pkg.f);
          for r in (select code from outside_table) loop
            l_s:=l_level.m(1,r.code);
          end loop;
        end;
        /
    """.trimIndent()


    private val caller = """
        create or replace package body fr2 is
          cursor c_depot is select code, qty from depot;
          type run_r is record (item box_t);
          type box_list_t is table of box_t;
          procedure run(p_box box_t) is
            l_box box_t; l_crate crate_t; l_orphan orphan_t; l_json json_object_t;
            n number; l_row depot%rowtype; l_run run_r; l_list box_list_t;
          begin
            for r in (select code, qty from depot) loop
              ov.p(r.code);
              l_box.tag(r.code);
              l_box.tag(r.qty + 1);
              l_box.tag(r.code || 'x');
              l_box.tag(to_char(n));
            end loop;
            l_box.tag(to_char(outside_pkg.f));
            for outside_row in (select code from outside_table) loop
              l_box.tag(to_char(outside_row.code));
            end loop;
            for d in c_depot loop
              l_box.tag(d.code);
            end loop;
            l_box.tag(l_row.code);
            p_box.tag(1);
            pk_hold.g_box.tag('x');
            l_run.item.tag(n);
            l_box.num(n);
            l_box.init('x');
            n := l_box.size_of;
            n := l_crate.size_of();
            l_crate.tag(1);
            l_box.make(1);
            box_t.make(1);
            pk1.only_date(1);
            l_box.only_date(1);
            l_box.only_date(sysdate);
            l_box.only_date(null);
            crate_t.st_date(1);
            l_list(1).only_date(1);
            n := l_box.when_f(1);
            n := l_box.when_f(sysdate);
            st_t.s('x');
            box_t.tag(1);
            l_box.tag(null);
            l_orphan.tag(1);
            l_json.put('a', 1);
            l_list(1).tag('x');
            n := l_list(1).size_of;
          end;
        end;
        /
    """.trimIndent()

    /** `call -> binding` for each call statement and assignment source of [file], read with all project sources prepared together. */
    private fun bindings(file: String): List<String> = callBindings(file).map { (call, binding) -> "$call -> ${describe(binding)}" }

    private fun methodResolutions(file: String): Map<String, ProjectMethodCallResolution> =
        callBindings(file).associate { (call, binding) -> call to (binding as CallBinding.Method).resolution }

    private fun sources() = mapOf(
        "crate.sql" to crate, "box.sql" to box, "shared.sql" to shared, "caller.sql" to caller,
        "wing.sql" to wing, "pane_spec.sql" to paneSpec, "pane_body.sql" to paneBody,
        "type_name_types.sql" to typeNameTypes, "type_name_caller.sql" to typeNameCaller
    )

    private fun prepared(files: Map<String, String>): ProjectAnalysisContext {
        val external = ProjectExternalContext.of(ProjectExternalMetadata.none(), ProjectIdentifier.fromSource("APP"), ProjectSchemaPaths.none())
        return ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(files.map { (name, text) -> ProjectSource(FileId(name)) { text } }, concurrent = false)
        )
    }

    private fun callBindings(file: String): List<Pair<String, CallBinding>> {
        val files = sources()
        val context = prepared(files)
        val rows = ArrayList<Pair<String, CallBinding>>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                val written = node.getDescendants(PlSqlGrammar.CALL_STATEMENT).map { it.firstChild } +
                    node.getDescendants(PlSqlGrammar.ASSIGNMENT_STATEMENT).map { it.lastChild.previousSibling }
                for (expression in written.sortedBy { it.token.line }) {
                    val last = if (expression.type === PlSqlGrammar.OBJECT_REFERENCE) expression.lastChild else expression
                    val name = if (last.type === PlSqlGrammar.METHOD_CALL) last.firstChild else last
                    rows += expression.tokens.joinToString("") { it.originalValue } to this.context.callBinding(name)
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, context).scanFile(Source(file, files.getValue(file)), listOf(check), FileId(file))
        return rows
    }

    private fun describe(binding: CallBinding): String {
        val method = (binding as? CallBinding.Method)?.resolution ?: return binding.toString()
        val selected = method.selected.orElse(null)?.let { " ${candidate(it)}" }.orEmpty()
        val candidates = if (method.selected.isPresent) "" else " " + method.candidates.joinToString(prefix = "[", postfix = "]", transform = ::candidate)
        return "${method.receiver} ${method.status} on ${method.declaredType.qualifiedName}$selected$candidates"
    }

    private fun candidate(candidate: ProjectMethodCallResolution.Candidate): String {
        val method = candidate.method
        assertThat(candidate.type.methods[method.ordinal]).isEqualTo(method)
        assertThat(method.declaringType).isEqualTo(candidate.type.id)
        val kind = if (method.isFunction) "function" else "procedure"
        return "${method.methodKind} $kind ${candidate.type.qualifiedName}.${method.name}(${method.parameters.joinToString { it.typeRef.toString() }})"
    }

    private val callerRows by lazy { bindings("caller.sql").associate { it.substringBefore(" -> ") to it.substringAfter(" -> ") } }

    private fun categories(vararg assignments: String): List<String> {
        val files = sources()
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.ASSIGNMENT_STATEMENT)) {
                    val text = statement.tokens.dropLast(1).joinToString("") { it.originalValue }
                    val expected = assignments.firstOrNull { it.replace(" ", "") == text } ?: continue
                    val source = statement.lastChild.previousSibling
                    rows += "$expected -> ${this.context.valueCategory(source)}"
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, prepared(files)).scanFile(Source("caller.sql", files.getValue("caller.sql")), listOf(check), FileId("caller.sql"))
        return rows
    }

    private fun caller(vararg calls: String) = calls.map { "$it -> ${callerRows[it]}" }

    @Test
    fun aFieldOfAQueryLoopRecordBindsTheMethodItsTypeGroupSelectsAcrossLevels() {
        // Oracle: VARCHAR2 actuals run crate_t's tag(varchar2), a NUMBER one box_t's tag(number); the package call alike.
        assertThat(caller("ov.p(r.code)", "l_box.tag(r.code)", "l_box.tag(r.qty+1)", "l_box.tag(r.code||'x')", "l_box.tag(to_char(n))")).containsExactly(
            "ov.p(r.code) -> Project(RESOLVED)",
            "l_box.tag(r.code) -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)",
            "l_box.tag(r.qty+1) -> VALUE RESOLVED on box_t MEMBER procedure box_t.tag(NAMED number)",
            "l_box.tag(r.code||'x') -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)",
            "l_box.tag(to_char(n)) -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)"
        )
    }

    @Test
    fun conversionResultSelectsTheMethodEvenWhenTheOperandIsUnknown() {
        val calls = listOf("l_box.tag(to_char(n))", "l_box.tag(to_char(outside_pkg.f))", "l_box.tag(to_char(outside_row.code))")
        assertThat(caller(*calls.toTypedArray())).containsExactlyElementsOf(
            calls.map { "$it -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)" }
        )
    }

    @Test
    fun aFieldOfANamedCursorLoopOrOfARowtypeIsTypedByItsColumn() {
        assertThat(caller("l_box.tag(d.code)", "l_box.tag(l_row.code)")).containsExactly(
            "l_box.tag(d.code) -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)",
            "l_box.tag(l_row.code) -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)"
        )
    }

    @Test
    fun aParameterAPackageValueOfAnotherFileAndARecordFieldAreValuesOfTheirTypes() {
        assertThat(caller("p_box.tag(1)", "pk_hold.g_box.tag('x')", "l_run.item.tag(n)")).containsExactly(
            "p_box.tag(1) -> VALUE RESOLVED on box_t MEMBER procedure box_t.tag(NAMED number)",
            "pk_hold.g_box.tag('x') -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)",
            "l_run.item.tag(n) -> VALUE RESOLVED on box_t MEMBER procedure box_t.tag(NAMED number)"
        )
    }

    @Test
    fun formalsOfOneTypeGroupAcrossLevelsBindTheNearestType() {
        // Oracle runs box_t's num(pls_integer) for a NUMBER and its init(varchar2) for a CHAR literal.
        assertThat(caller("l_box.num(n)", "l_box.init('x')")).containsExactly(
            "l_box.num(n) -> VALUE RESOLVED on box_t MEMBER procedure box_t.num(NAMED pls_integer)",
            "l_box.init('x') -> VALUE RESOLVED on box_t MEMBER procedure box_t.init(NAMED varchar2)"
        )
    }

    @Test
    fun anOverrideReplacesItsSupertypesMethodAndTheDeclaredTypeDecides() {
        // A crate_t variable binds crate_t's methods, whatever subtype it holds; a function named without parentheses too.
        assertThat(caller("l_box.size_of", "l_crate.size_of()", "l_crate.tag(1)")).containsExactly(
            "l_box.size_of -> VALUE RESOLVED on box_t MEMBER function box_t.size_of()",
            "l_crate.size_of() -> VALUE RESOLVED on crate_t MEMBER function crate_t.size_of()",
            "l_crate.tag(1) -> VALUE RESOLVED on crate_t MEMBER procedure crate_t.tag(NAMED varchar2)"
        )
    }

    @Test
    fun aStaticMethodOnAnInstanceIsRejectedAndATypeNameCallNeedsItsSelfActual() {
        assertThat(caller("l_box.make(1)", "box_t.make(1)", "box_t.tag(1)")).containsExactly(
            "l_box.make(1) -> VALUE STATIC_ON_INSTANCE on box_t STATIC procedure crate_t.make(NAMED number)",
            "box_t.make(1) -> TYPE_NAME RESOLVED on box_t STATIC procedure crate_t.make(NAMED number)",
            "box_t.tag(1) -> TYPE_NAME NO_APPLICABLE_CANDIDATE on box_t [MEMBER procedure box_t.tag(NAMED number), MEMBER procedure crate_t.tag(NAMED varchar2)]"
        )
    }

    @Test
    fun typeNameCallsBindSelfAndOnlyTheNamedTypesMethodChain() {
        val resolutions = methodResolutions("type_name_caller.sql")
        fun resolution(call: String) = resolutions.getValue(call)
        fun selected(call: String, expected: String) {
            val result = resolution(call)
            assertThat(result.status).describedAs(call).isEqualTo(ProjectMethodCallResolution.Status.RESOLVED)
            assertThat(candidate(result.selected.orElseThrow())).describedAs(call).isEqualTo(expected)
        }
        fun status(call: String, expected: ProjectMethodCallResolution.Status) {
            assertThat(resolution(call).status).describedAs(call).isEqualTo(expected)
            assertThat(resolution(call).selected).describedAs(call).isEmpty
        }

        selected("method_base_t.tag(l_base,1)", "MEMBER procedure method_base_t.tag(NAMED number)")
        selected("method_base_t.tag(l_base,'x',1)", "MEMBER procedure method_base_t.tag(NAMED varchar2, NAMED number)")
        selected("method_base_t.tag(self=>l_base,p=>1)", "MEMBER procedure method_base_t.tag(NAMED number)")
        selected("method_base_t.tag(p=>1,self=>l_base)", "MEMBER procedure method_base_t.tag(NAMED number)")
        selected("method_base_t.tag(l_base,p=>1)", "MEMBER procedure method_base_t.tag(NAMED number)")
        selected("method_base_t.tag(l_sub,1)", "MEMBER procedure method_base_t.tag(NAMED number)")
        status("method_sub_t.who(l_base)", ProjectMethodCallResolution.Status.NO_COMPATIBLE_CANDIDATE)
        selected("method_sub_t.only_base(l_base,1)", "MEMBER procedure method_base_t.only_base(NAMED number)")
        selected("method_sub_t.tag(l_sub,1)", "MEMBER procedure method_base_t.tag(NAMED number)")
        selected("method_sub_t.tag(l_sub,'7')", "MEMBER procedure method_sub_t.tag(NAMED varchar2)")
        selected("method_base_t.tag(l_sub,'7')", "MEMBER procedure method_base_t.tag(NAMED number)")
        selected("method_base_t.who(l_sub)", "MEMBER function method_base_t.who()")
        status("method_base_t.tag(l_other,1)", ProjectMethodCallResolution.Status.NO_COMPATIBLE_CANDIDATE)
        status("method_base_t.tag(1,2)", ProjectMethodCallResolution.Status.NO_COMPATIBLE_CANDIDATE)
        selected("method_base_t.tag(null,1)", "MEMBER procedure method_base_t.tag(NAMED number)")
        status("method_base_t.who()", ProjectMethodCallResolution.Status.NO_APPLICABLE_CANDIDATE)
        selected("method_base_t.size_of(l_base)", "MEMBER function method_base_t.size_of()")
        selected("method_base_t.opt(method_base_t.make(1))", "MEMBER function method_base_t.opt(NAMED number, NAMED number)")
        selected("method_base_t.setn(l_base,5)", "MEMBER procedure method_base_t.setn(NAMED number)")
        selected("method_base_t.setn(method_base_t(1),5)", "MEMBER procedure method_base_t.setn(NAMED number)")
        selected("group_sub_t.measure(l_group,n)", "MEMBER procedure group_sub_t.measure(NAMED pls_integer)")
    }

    @Test
    fun onlyKnownActualsCanDecideBetweenInheritanceLevels() {
        val resolutions = methodResolutions("type_name_caller.sql")
        val base = "MEMBER function lvl_base_t.m(NAMED number, NAMED varchar2)"
        val sub = "MEMBER function lvl_sub_t.m(NAMED pls_integer, NAMED date)"
        for ((call, target) in mapOf("l_level.m(1,l_v)" to base, "l_level.m(n,l_v)" to base, "l_level.m(1,sysdate)" to sub)) {
            val result = resolutions.getValue(call)
            assertThat(result.status).describedAs(call).isEqualTo(ProjectMethodCallResolution.Status.RESOLVED)
            assertThat(candidate(result.selected.orElseThrow())).describedAs(call).isEqualTo(target)
        }
        for (call in listOf("l_level.m(1,outside_pkg.f)", "lvl_sub_t.m(l_level,1,outside_pkg.f)", "l_level.m(1,r.code)")) {
            val result = resolutions.getValue(call)
            assertThat(result.status).describedAs(call).isEqualTo(ProjectMethodCallResolution.Status.SEVERAL_APPLICABLE)
            assertThat(result.selected).describedAs(call).isEmpty
            assertThat(result.candidates.map(::candidate)).containsExactlyInAnyOrder(base, sub)
        }
    }

    @Test
    fun staticAndMemberMethodsCompeteThroughATypeNameButNotThroughAValue() {
        val resolutions = methodResolutions("type_name_caller.sql")
        fun resolution(call: String) = resolutions.getValue(call)
        fun selected(call: String, expected: String) {
            val result = resolution(call)
            assertThat(result.status).describedAs(call).isEqualTo(ProjectMethodCallResolution.Status.RESOLVED)
            assertThat(candidate(result.selected.orElseThrow())).describedAs(call).isEqualTo(expected)
        }

        selected("mix_t.s(1)", "STATIC procedure mix_t.s(NAMED number)")
        selected("mix_t.s(l_mix,'x')", "MEMBER procedure mix_t.s(NAMED varchar2)")
        selected("mix_t.s('x')", "STATIC procedure mix_t.s(NAMED number)")
        val ambiguous = resolution("mix_t.k(l_mix,1)")
        assertThat(ambiguous.status).isEqualTo(ProjectMethodCallResolution.Status.AMBIGUOUS)
        assertThat(ambiguous.selected).isEmpty
        assertThat(ambiguous.candidates.map(::candidate)).containsExactly(
            "STATIC procedure mix_t.k(NAMED mix_t, NAMED number)",
            "MEMBER procedure mix_t.k(NAMED number)"
        )
        val valueCall = resolution("l_mix.k(l_mix,1)")
        assertThat(valueCall.status).isEqualTo(ProjectMethodCallResolution.Status.STATIC_ON_INSTANCE)
        assertThat(candidate(valueCall.selected.orElseThrow())).isEqualTo("STATIC procedure mix_t.k(NAMED mix_t, NAMED number)")
        selected("mix_t.e(l_mix,1)", "MEMBER function mix_t.e(NAMED number)")
        val incompatible = resolution("mix_t.e(1,l_mix)")
        assertThat(incompatible.status).isEqualTo(ProjectMethodCallResolution.Status.NO_COMPATIBLE_CANDIDATE)
        assertThat(incompatible.selected).isEmpty
    }


    @Test
    fun actualsThatDoNotTellAndAnIncompleteSetLeaveTheCallUndecided() {
        // A type the project does not hold, Oracle-supplied included, keeps the call local.
        assertThat(caller("l_box.tag(null)", "l_orphan.tag(1)", "l_json.put('a',1)")).containsExactly(
            "l_box.tag(null) -> VALUE SEVERAL_APPLICABLE on box_t [MEMBER procedure box_t.tag(NAMED number), MEMBER procedure crate_t.tag(NAMED varchar2)]",
            "l_orphan.tag(1) -> VALUE UNDECIDED on orphan_t [MEMBER procedure orphan_t.tag(NAMED number)]",
            "l_json.put('a',1) -> KeptLocal(LOCAL_CAPTURE)"
        )
    }

    @Test
    fun aMethodAfterAnElementIsOneOfTheElementsType() {
        assertThat(caller("l_list(1).tag('x')", "l_list(1).size_of")).containsExactly(
            "l_list(1).tag('x') -> VALUE RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)",
            "l_list(1).size_of -> VALUE RESOLVED on box_t MEMBER function box_t.size_of()"
        )
    }

    @Test
    fun theCandidatesAreTheMethodsOfEveryLevelWithoutTheOverriddenOnes() {
        val calls = callBindings("caller.sql").toMap()
        val tag = (calls.getValue("l_box.tag(r.code)") as CallBinding.Method).resolution
        assertThat(tag.candidates.map { "${candidate(it)} ${it.applicability}" }).containsExactly(
            "MEMBER procedure box_t.tag(NAMED number) APPLICABLE",
            "MEMBER procedure crate_t.tag(NAMED varchar2) APPLICABLE"
        )
        assertThat(tag.selected).contains(tag.candidates[1])
        assertThat(tag.isComplete).isTrue()
        val size = (calls.getValue("l_box.size_of") as CallBinding.Method).resolution
        assertThat(size.candidates.map(::candidate)).containsExactly("MEMBER function box_t.size_of()")
    }

    @Test
    fun selfWrittenBindsTheTypeAndItsSupertypeInAnotherFile() {
        val rows = bindings("box.sql")
        assertThat(rows[0]).isEqualTo("self.tag('x') -> SELF RESOLVED on box_t MEMBER procedure crate_t.tag(NAMED varchar2)")
        assertThat(rows[2]).isEqualTo("self.num(1) -> SELF RESOLVED on box_t MEMBER procedure box_t.num(NAMED pls_integer)")
    }

    @Test
    fun aNameWrittenAloneBindsTheBodysOwnTypeOnlyWhereTheSpecificationIsInTheSameFile() {
        // Oracle runs box_t's tag(number) for tag('y'), converting the actual; the file's own answer stays.
        assertThat(bindings("box.sql")[1]).startsWith("tag('y') -> Local(RESOLVED")
        assertThat(bindings("wing.sql").map { it.substringBefore(" PROCEDURE@") }).containsExactly(
            "tag('7') -> Local(RESOLVED",
            "only_base(1) -> KeptLocal(UNSUPPORTED)",
            "note(1) -> Local(NO_COMPATIBLE_CANDIDATE)",
            "self.tag('7') -> SELF RESOLVED on wing_t MEMBER procedure crate_t.tag(NAMED varchar2)",
            "self.only_base(1) -> SELF RESOLVED on wing_t MEMBER procedure crate_t.only_base(NAMED number)",
            "self.only_date(1) -> SELF NO_COMPATIBLE_CANDIDATE on wing_t [MEMBER procedure crate_t.only_date(NAMED date)]"
        )
    }

    @Test
    fun aNameWrittenAloneBindsTheBodysOwnTypeOnlyWhereTheSpecificationIsInAnotherFile() {
        // Oracle: tag('7') runs pane_t's tag(number); only_base(1) is PLS-00201, so it binds nothing; note(1) is
        // PLS-00306, never the supertype's note(number): the binding stops at pane_t's note(date), which a number
        // cannot be passed to. self.m reaches the supertype.
        assertThat(bindings("pane_body.sql")).containsExactly(
            "tag('7') -> ALONE RESOLVED on pane_t MEMBER procedure pane_t.tag(NAMED number)",
            "only_base(1) -> KeptLocal(UNSUPPORTED)",
            "note(1) -> ALONE NO_COMPATIBLE_CANDIDATE on pane_t [MEMBER procedure pane_t.note(NAMED date)]",
            "self.tag('7') -> SELF RESOLVED on pane_t MEMBER procedure crate_t.tag(NAMED varchar2)",
            "self.only_base(1) -> SELF RESOLVED on pane_t MEMBER procedure crate_t.only_base(NAMED number)",
            "self.only_date(1) -> SELF NO_COMPATIBLE_CANDIDATE on pane_t [MEMBER procedure crate_t.only_date(NAMED date)]"
        )
    }

    @Test
    fun actualsProvenIncompatibleWithTheFittingMethodsBindNone() {
        // Oracle: PLS-00306 for a number passed to a date formal, through a value, an element and the type name; a
        // package call is decided the same way. A date, or a NULL, is passed.
        assertThat(caller("pk1.only_date(1)", "l_box.only_date(1)", "l_list(1).only_date(1)", "crate_t.st_date(1)", "l_box.only_date(sysdate)", "l_box.only_date(null)"))
            .containsExactly(
                "pk1.only_date(1) -> Project(NO_COMPATIBLE_CANDIDATE)",
                "l_box.only_date(1) -> VALUE NO_COMPATIBLE_CANDIDATE on box_t [MEMBER procedure crate_t.only_date(NAMED date)]",
                "l_list(1).only_date(1) -> VALUE NO_COMPATIBLE_CANDIDATE on box_t [MEMBER procedure crate_t.only_date(NAMED date)]",
                "crate_t.st_date(1) -> TYPE_NAME NO_COMPATIBLE_CANDIDATE on crate_t [STATIC procedure crate_t.st_date(NAMED date)]",
                "l_box.only_date(sysdate) -> VALUE RESOLVED on box_t MEMBER procedure crate_t.only_date(NAMED date)",
                "l_box.only_date(null) -> VALUE RESOLVED on box_t MEMBER procedure crate_t.only_date(NAMED date)"
            )
    }

    @Test
    fun theResultOfAMethodItsActualsCannotBePassedToHasNoCategory() {
        assertThat(categories("n := l_box.when_f(1)", "n := l_box.when_f(sysdate)")).containsExactly(
            "n := l_box.when_f(1) -> Unknown[UNSUPPORTED_REFERENCE]", "n := l_box.when_f(sysdate) -> Scalar(NUMERIC)"
        )
    }

    @Test
    fun aStaticMethodCanWinWhenAMemberMethodNeedsItsSelfActual() {
        // Oracle binds the static s(number) for st_t.s('x'); the member s(varchar2) also needs its SELF actual.
        assertThat(caller("st_t.s('x')")).containsExactly(
            "st_t.s('x') -> TYPE_NAME RESOLVED on st_t STATIC procedure st_t.s(NAMED number)"
        )
    }

    @Test
    fun anAttributeOfSelfIsAValueOfItsType() {
        // An element of an attribute through SELF has no type for valueCategory, so its method binds nothing.
        assertThat(bindings("shared.sql")).containsExactly(
            "self.reporter.tag(1) -> VALUE RESOLVED on box_t MEMBER procedure box_t.tag(NAMED number)",
            "reporter.init('x') -> VALUE RESOLVED on box_t MEMBER procedure box_t.init(NAMED varchar2)",
            "self.items(1).tag('x') -> Unavailable(NOT_A_COVERED_NAME)"
        )
    }
}
