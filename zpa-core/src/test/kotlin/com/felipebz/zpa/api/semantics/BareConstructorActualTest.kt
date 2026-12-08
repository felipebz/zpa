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
 * An object type name written without parentheses is a call of the type's constructor without parameters when the type
 * declares one, and so a value of the type, as `kv_t()` is. A type that declares none has no value of that name, and a
 * local declaration of the name takes it first.
 */
class BareConstructorActualTest {
    private class Source(private val name: String, private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }

    private val types = """
        create type kv_t as object (n number, constructor function kv_t return self as result);
        /
        create type body kv_t as
          constructor function kv_t return self as result is begin self.n := 0; return; end;
        end;
        /
        create type kv_n_t as object (n number, constructor function kv_n_t(p number) return self as result);
        /
        create type kv_d_t as object (n number);
        /
        create type kv_box as object (
          id number,
          member procedure put(k varchar2, v varchar2),
          member procedure put(k varchar2, v number),
          member procedure put(k varchar2, v kv_t)
        );
        /
        create type kv_box_n as object (
          id number,
          member procedure put(k varchar2, v varchar2),
          member procedure put(k varchar2, v number),
          member procedure put(k varchar2, v kv_n_t)
        );
        /
        create type kv_box_d as object (
          id number,
          member procedure put(k varchar2, v varchar2),
          member procedure put(k varchar2, v number),
          member procedure put(k varchar2, v kv_d_t)
        );
        /
        create package g_api as
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v kv_t);
        end;
        /
        create package g_api_n as
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v kv_n_t);
        end;
        /
        create package g_api_d as
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v kv_d_t);
        end;
        /
        create package g_api_m as
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v app.kv_m);
        end;
        /
        create package g_api_mp as
          procedure put(k varchar2, v varchar2);
          procedure put(k varchar2, v number);
          procedure put(k varchar2, v app.kv_mp);
        end;
        /
    """.trimIndent()

    private val metadata = ProjectExternalMetadata.builder("fixture")
        .completeSchema("APP")
        .completePublicSynonyms()
        .objectType(ProjectExternalObjectType.of(
            "APP", "KV_M", ProjectExternalObjectType.Kind.OBJECT, null, null, emptyList(),
            listOf(ProjectExternalTypeMethod.function("KV_M", true, emptyList(), datatype("KV_M", "APP")))
        ))
        .objectType(ProjectExternalObjectType.of(
            "APP", "KV_MP", ProjectExternalObjectType.Kind.OBJECT, null, null, emptyList(),
            listOf(ProjectExternalTypeMethod.function(
                "KV_MP", true,
                listOf(ProjectExternalMethodParameter.of("P", ProjectExternalMethodParameter.Mode.IN, datatype("NUMBER"))),
                datatype("KV_MP", "APP")
            ))
        ))
        .build()

    private fun datatype(name: String, owner: String? = null) = ProjectExternalDatatype.of(name, owner, null, null, null, null)

    private fun prepared(files: Map<String, String>): ProjectAnalysisContext {
        val external = ProjectExternalContext.of(metadata, ProjectIdentifier.fromSource("APP"), ProjectSchemaPaths.none())
        return ProjectAnalysisContext.prepared(
            ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(), external)
                .prepare(files.map { (name, text) -> ProjectSource(FileId(name)) { text } }, concurrent = false)
        )
    }

    private fun describe(binding: CallBinding, text: String): String = when (binding) {
        is CallBinding.Project -> {
            val resolution = binding.resolution
            "${resolution.status}" + resolution.selected.map { s -> " (" + s.declaration.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
        }
        is CallBinding.Method -> {
            val resolution = binding.resolution
            "${resolution.status}" + resolution.selected.map { s -> " (" + s.method.parameters.joinToString { p -> p.typeRef.name.toString().lowercase() } + ")" }.orElse("")
        }
        is CallBinding.Local -> "${binding.status}" + binding.selected?.let { " line ${it.line}: " + text.lines()[it.line - 1].trim() }.orEmpty()
        else -> binding.toString()
    }

    /** `call -> binding` for each call statement of [file], read with every file prepared together. */
    private fun bindings(file: String, user: String): List<String> {
        val files = mapOf("types.sql" to types, file to user)
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.CALL_STATEMENT)) {
                    val expression = statement.firstChild
                    val last = if (expression.type === PlSqlGrammar.OBJECT_REFERENCE) expression.lastChild else expression
                    val name = if (last.type === PlSqlGrammar.METHOD_CALL) last.firstChild else last
                    rows += expression.tokens.joinToString("") { it.originalValue } + " -> " + describe(this.context.callBinding(name), user)
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, prepared(files)).scanFile(Source(file, user), listOf(check), FileId(file))
        return rows
    }

    private fun categories(user: String): List<String> {
        val files = mapOf("types.sql" to types, "user.sql" to user)
        val rows = ArrayList<String>()
        val check = object : PlSqlCheck() {
            override fun leaveFile(node: AstNode) {
                for (statement in node.getDescendants(PlSqlGrammar.ASSIGNMENT_STATEMENT)) {
                    val text = statement.tokens.dropLast(1).joinToString("") { it.originalValue }
                    rows += "$text -> ${this.context.valueCategory(statement.lastChild.previousSibling)}"
                }
            }
        }
        AstScanner(emptyList(), null, false, StandardCharsets.UTF_8, prepared(files)).scanFile(Source("user.sql", user), listOf(check), FileId("user.sql"))
        return rows
    }

    @Test
    fun aMethodOnAValueBindsTheOverloadOfTheTypeTheBareNameIs() {
        val user = """
            create procedure run_test is
              b kv_box;
            begin
              b.put('k', kv_t);
              b.put('k', kv_t());
            end;
            /
        """.trimIndent()
        assertThat(bindings("user.sql", user)).containsExactly(
            "b.put('k',kv_t) -> RESOLVED (varchar2, kv_t)",
            "b.put('k',kv_t()) -> RESOLVED (varchar2, kv_t)"
        )
    }

    @Test
    fun aPackageProcedureBindsTheOverloadOfTheTypeTheBareNameIs() {
        val user = """
            create procedure run_test is
            begin
              g_api.put('k', kv_t);
              g_api.put('k', kv_t());
            end;
            /
        """.trimIndent()
        assertThat(bindings("user.sql", user)).containsExactly(
            "g_api.put('k',kv_t) -> RESOLVED (varchar2, kv_t)",
            "g_api.put('k',kv_t()) -> RESOLVED (varchar2, kv_t)"
        )
    }

    @Test
    fun aCallInsideTheBodyOfThePackageBindsTheSameOverload() {
        val user = """
            create package pk_loc as
              procedure put(k varchar2, v varchar2);
              procedure put(k varchar2, v number);
              procedure put(k varchar2, v kv_t);
              procedure run;
            end;
            /
            create package body pk_loc as
              procedure put(k varchar2, v varchar2) is begin null; end;
              procedure put(k varchar2, v number) is begin null; end;
              procedure put(k varchar2, v kv_t) is begin null; end;
              procedure run is
              begin
                put('k', kv_t);
                put('k', kv_t());
              end;
            end;
            /
        """.trimIndent()
        val line = user.lines().indexOfFirst { it.contains("v kv_t) is begin") } + 1
        val expected = "RESOLVED line $line: procedure put(k varchar2, v kv_t) is begin null; end;"
        assertThat(bindings("user.sql", user)).containsExactly("put('k',kv_t) -> $expected", "put('k',kv_t()) -> $expected")
    }

    @Test
    fun aTypeWithoutAParameterlessConstructorIsNoValueAndTheCallStaysAmbiguous() {
        val user = """
            create procedure run_test is
              bn kv_box_n;
              bd kv_box_d;
            begin
              bn.put('k', kv_n_t);
              g_api_n.put('k', kv_n_t);
              bd.put('k', kv_d_t);
              g_api_d.put('k', kv_d_t);
            end;
            /
        """.trimIndent()
        assertThat(bindings("user.sql", user)).containsExactly(
            "bn.put('k',kv_n_t) -> SEVERAL_APPLICABLE",
            "g_api_n.put('k',kv_n_t) -> AMBIGUOUS",
            "bd.put('k',kv_d_t) -> SEVERAL_APPLICABLE",
            "g_api_d.put('k',kv_d_t) -> AMBIGUOUS"
        )
    }

    @Test
    fun aLocalDeclarationOfTheNameTakesItBeforeTheType() {
        val user = """
            create procedure run_test is
              kv_t varchar2(10);
            begin
              g_api.put('k', kv_t);
            end;
            /
        """.trimIndent()
        assertThat(bindings("user.sql", user)).containsExactly("g_api.put('k',kv_t) -> RESOLVED (varchar2, varchar2)")
    }

    @Test
    fun aTypeOfTheMetadataIsAValueWhenItsConstructorWithoutParametersIsListed() {
        val user = """
            create procedure run_test is
            begin
              g_api_m.put('k', kv_m);
              g_api_mp.put('k', kv_mp);
            end;
            /
        """.trimIndent()
        assertThat(bindings("user.sql", user)).containsExactly(
            "g_api_m.put('k',kv_m) -> RESOLVED (varchar2, app.kv_m)",
            "g_api_mp.put('k',kv_mp) -> AMBIGUOUS"
        )
    }

    @Test
    fun theBareNameAssignedIsAnObjectInstanceOnlyWhenTheConstructorWithoutParametersIsDeclared() {
        val user = """
            create procedure run_test is
              x kv_t; y kv_n_t; z kv_d_t;
            begin
              x := kv_t;
              x := kv_t();
              y := kv_n_t;
              z := kv_d_t;
            end;
            /
        """.trimIndent()
        val rows = categories(user)
        assertThat(rows).hasSize(4)
        assertThat(rows[0]).isEqualTo("x:=kv_t -> ObjectInstance")
        assertThat(rows[1]).isEqualTo("x:=kv_t() -> ObjectInstance")
        assertThat(rows[2]).doesNotContain("ObjectInstance")
        assertThat(rows[3]).doesNotContain("ObjectInstance")
    }
}
