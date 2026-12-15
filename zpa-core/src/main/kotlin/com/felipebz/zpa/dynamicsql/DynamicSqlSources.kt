//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.dynamicsql

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.*
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.dynamicsql.DynamicSqlText
import com.felipebz.zpa.api.project.ProjectParameterMode
import com.felipebz.zpa.api.project.ProjectTypedCallResolution
import com.felipebz.zpa.api.semantics.*
import java.util.*

/**
 * Which expression gives the text that each dynamic statement of the file [root] runs: the expression written in the
 * statement, or the one value of the local variable written there; and which statements run each such value.
 */
@OptIn(ZpaExperimentalApi::class)
internal class DynamicSqlSources(private val context: PlSqlVisitorContext, private val root: AstNode) {

    private val sources = IdentityHashMap<AstNode, AstNode>()

    /** The variable and parameter declarations of the file by the position of their name, built on first use. */
    private var declarations: Map<Long, AstNode>? = null

    /** The subprograms of the file by the position of their name, built the first time a local call needs one. */
    private var subprograms: Map<Long, AstNode>? = null

    private var runs: Runs? = null

    /** The values run by the dynamic statements of the file, once each, and the statements that run each one. */
    private class Runs(val values: List<AstNode>, val statements: IdentityHashMap<AstNode, List<AstNode>>)

    private class Group(val statements: MutableList<AstNode> = ArrayList(), var value: AstNode? = null)

    /** See [PlSqlVisitorContext.dynamicSqlSource]. */
    fun source(statement: AstNode): AstNode? {
        sources[statement]?.let { return it.takeIf { it !== statement } }
        val source = DynamicSqlStatements.textExpression(statement)?.let { followed(it, statement) }
        sources[statement] = source ?: statement
        return source
    }

    /** See [PlSqlVisitorContext.dynamicSqlSource] with a call. */
    fun source(expression: AstNode, call: AstNode): AstNode? = followed(expression, call)

    /** Every value some dynamic statement of the file runs, once, in the order of its first statement. */
    fun values(): List<AstNode> = runs().values

    /** See [PlSqlVisitorContext.dynamicSqlStatements]. */
    fun statements(text: DynamicSqlText): List<AstNode> = text.expression?.let { runs().statements[it] }.orEmpty()

    private fun runs(): Runs = runs ?: collect().also { runs = it }

    private fun collect(): Runs {
        val groups = ArrayList<Group>()
        val byKey = IdentityHashMap<AstNode, Group>()
        for (statement in root.getDescendants(PlSqlGrammar.EXECUTE_IMMEDIATE_STATEMENT, PlSqlGrammar.OPEN_FOR_STATEMENT, PlSqlGrammar.METHOD_CALL)) {
            val written = DynamicSqlStatements.textExpression(statement) ?: continue
            // Statements that write the same local variable run its value, even those whose own reading does not follow it.
            val key = variableDeclaration(written) ?: written
            val group = byKey.getOrPut(key) { Group().also(groups::add) }
            group.statements += statement
            if (group.value == null) group.value = source(statement)
        }
        val values = ArrayList<AstNode>()
        val statements = IdentityHashMap<AstNode, List<AstNode>>()
        for (group in groups) {
            val value = group.value ?: continue
            values += value
            statements[value] = group.statements
        }
        return Runs(values, statements)
    }

    /** The declaration of the local variable that [text] is, when it is a plain name of one; null otherwise. */
    private fun variableDeclaration(text: AstNode): AstNode? {
        val name = plainName(text) ?: return null
        val declaration = (context.nameBinding(name) as? NameBinding.Local)?.declaration ?: return null
        if (declaration.kind != NameDeclarationKind.VARIABLE) return null
        return declarationNode(declaration)?.takeIf { it.type === PlSqlGrammar.VARIABLE_DECLARATION }
    }

    /** [text] itself, or the one value a local variable written as [text] holds; null when the variable is not followed. */
    private fun followed(text: AstNode, statement: AstNode): AstNode? {
        val name = plainName(text) ?: return text
        val declaration = (context.nameBinding(name) as? NameBinding.Local)?.declaration ?: return text
        if (declaration.kind != NameDeclarationKind.VARIABLE) return text
        val node = declarationNode(declaration)?.takeIf { it.type === PlSqlGrammar.VARIABLE_DECLARATION } ?: return null
        val region = node.parentOrNull?.takeIf { it.type === PlSqlGrammar.DECLARE_SECTION }?.parentOrNull ?: return null
        if (region.type !in LOCAL_REGIONS || context.regionUncertainty(region)?.isEmpty() != true) return null
        return singleWrite(node, region, statement, text)
    }

    /**
     * The one value the variable declared by [declaration] receives in [region]: its default value or one `:=` of the
     * whole variable, which does not read the variable. Null for any other write (a second one, a part of the variable,
     * an `INTO`, an actual of a call that may write it), or an inner declaration of the same name.
     */
    private fun singleWrite(declaration: AstNode, region: AstNode, statement: AstNode, text: AstNode): AstNode? {
        val variable = declaration.getFirstChild(PlSqlGrammar.IDENTIFIER_NAME).tokenValue
        if (declaredAgain(declaration, region, variable)) return null
        val values = ArrayList<AstNode>()
        declaration.getFirstChildOrNull(PlSqlGrammar.DEFAULT_VALUE_ASSIGNMENT)?.let { values += it.lastChild }
        for (name in region.getDescendants(PlSqlGrammar.VARIABLE_NAME)) {
            if (name.tokenValue != variable) continue
            when (val write = writeAt(name, statement, text)) {
                is Write.Value -> values += write.value
                Write.Unseen -> return null
                null -> Unit
            }
        }
        val value = values.singleOrNull() ?: return null
        if ((listOf(value) + value.getDescendants(PlSqlGrammar.VARIABLE_NAME)).any { it.type === PlSqlGrammar.VARIABLE_NAME && it.tokenValue == variable }) return null
        return value
    }

    /** Whether a variable or parameter of [region] other than [declaration] has the name [variable]. */
    private fun declaredAgain(declaration: AstNode, region: AstNode, variable: String): Boolean =
        region.getDescendants(PlSqlGrammar.VARIABLE_DECLARATION, PlSqlGrammar.PARAMETER_DECLARATION).any {
            it !== declaration && it.getFirstChildOrNull(PlSqlGrammar.IDENTIFIER_NAME)?.tokenValue == variable
        }

    private sealed interface Write {
        /** The whole variable receives [value]. */
        class Value(val value: AstNode) : Write

        /** A write whose value is not in the code, or that writes a part of the variable. */
        data object Unseen : Write
    }

    /**
     * What the occurrence [name] of the variable does to it: a `:=` of the whole variable, a write that is not followed
     * (a part of it, an `INTO`, an actual of a call other than [statement] that runs the [text]), or null when it only
     * reads it.
     */
    private fun writeAt(name: AstNode, statement: AstNode, text: AstNode): Write? {
        var target = name
        while (target.parentOrNull?.let { it.firstChild === target && it.type in COMPOSITES } == true) target = target.parent
        val parent = target.parent
        return when (parent.type) {
            PlSqlGrammar.ASSIGNMENT_STATEMENT -> {
                val operator = parent.children.indexOfFirst { it.type === PlSqlPunctuator.ASSIGNMENT }
                when {
                    parent.children.indexOf(target) > operator -> null
                    target !== name -> Write.Unseen
                    else -> Write.Value(parent.children[operator + 1])
                }
            }
            DmlGrammar.INTO_CLAUSE -> Write.Unseen
            PlSqlGrammar.ARGUMENT, PlSqlGrammar.UNNAMED_ACTUAL_PAMETER -> {
                val runsText = target === text || statement.type === PlSqlGrammar.METHOD_CALL && statement.isAncestorOf(target)
                // An IN formal cannot be assigned (PLS-00363): the call leaves the variable as it is.
                Write.Unseen.takeIf { parent.lastChild === target && !runsText && !(target === name && bindsToInFormal(parent)) }
            }
            else -> null
        }
    }

    /** Whether the call answer proves that the actual [argument] binds to an `IN` formal of the one subprogram called. */
    private fun bindsToInFormal(argument: AstNode): Boolean {
        if (argument.type !== PlSqlGrammar.ARGUMENT) return false
        val call = argument.parent.takeIf { it.type === PlSqlGrammar.ARGUMENTS }?.parent?.takeIf { it.type === PlSqlGrammar.METHOD_CALL } ?: return false
        val arguments = argument.parent.getChildren(PlSqlGrammar.ARGUMENT)
        val label = argument.tokens.takeIf { it.size > 2 && it[1].value == "=>" }?.first()?.value
        return when (val binding = context.callBinding(call.firstChild)) {
            is CallBinding.Project -> {
                val resolution = binding.resolution
                val selected = resolution.selected.orElse(null)?.takeIf { resolution.status == ProjectTypedCallResolution.Status.RESOLVED } ?: return false
                val ordinal = arguments.indexOf(argument) + 1
                selected.bindings.singleOrNull { it.argumentOrdinal == ordinal }?.parameter?.mode == ProjectParameterMode.IN
            }
            is CallBinding.Local -> {
                val selected = binding.selected?.takeIf { binding.status == LocalCallStatus.RESOLVED && it.fileId == null } ?: return false
                val formal = localFormal(selected, label, arguments.indexOf(argument)) ?: return false
                !formal.hasDirectChildren(PlSqlKeyword.OUT)
            }
            else -> false
        }
    }

    /** The formal of the subprogram [selected] declares that the actual named [label], else at [position], binds to. */
    private fun localFormal(selected: NameDeclaration, label: String?, position: Int): AstNode? {
        val byPosition = subprograms ?: HashMap<Long, AstNode>().also { map ->
            for (node in root.getDescendants(*SUBPROGRAMS)) {
                val name = node.getFirstChildOrNull(PlSqlGrammar.UNIT_NAME)?.lastChild ?: node.getFirstChildOrNull(PlSqlGrammar.IDENTIFIER_NAME)
                val token = name?.token ?: continue
                map.putIfAbsent(position(token.line, token.column), node)
            }
            subprograms = map
        }
        val subprogram = byPosition[position(selected.line, selected.column)] ?: return null
        val formals = subprogram.getFirstChildOrNull(PlSqlGrammar.PARAMETER_DECLARATIONS)?.getChildren(PlSqlGrammar.PARAMETER_DECLARATION).orEmpty()
        return if (label != null) formals.singleOrNull { it.getFirstChild(PlSqlGrammar.IDENTIFIER_NAME).tokenValue.equals(label, ignoreCase = true) }
        else formals.getOrNull(position)
    }

    private fun AstNode.isAncestorOf(node: AstNode) = generateSequence(node.parentOrNull) { it.parentOrNull }.any { it === this }

    private fun declarationNode(declaration: NameDeclaration): AstNode? {
        val byPosition = declarations ?: HashMap<Long, AstNode>().also { map ->
            for (node in root.getDescendants(PlSqlGrammar.VARIABLE_DECLARATION, PlSqlGrammar.PARAMETER_DECLARATION)) {
                val token = node.getFirstChildOrNull(PlSqlGrammar.IDENTIFIER_NAME)?.token ?: continue
                map.putIfAbsent(position(token.line, token.column), node)
            }
            declarations = map
        }
        return byPosition[position(declaration.line, declaration.column)]
    }

    private fun position(line: Int, column: Int) = line.toLong() shl 32 or column.toLong()

    private companion object {
        val LOCAL_REGIONS = setOf(
            PlSqlGrammar.BLOCK_STATEMENT, PlSqlGrammar.PROCEDURE_DECLARATION, PlSqlGrammar.FUNCTION_DECLARATION,
            PlSqlGrammar.CREATE_PROCEDURE, PlSqlGrammar.CREATE_FUNCTION
        )
        val COMPOSITES = setOf(PlSqlGrammar.MEMBER_EXPRESSION, PlSqlGrammar.METHOD_CALL, PlSqlGrammar.OBJECT_REFERENCE)
        val SUBPROGRAMS = arrayOf(
            PlSqlGrammar.PROCEDURE_DECLARATION, PlSqlGrammar.FUNCTION_DECLARATION, PlSqlGrammar.CREATE_PROCEDURE, PlSqlGrammar.CREATE_FUNCTION
        )

        /** The plain name [node] is, through wrappers of one child. */
        fun plainName(node: AstNode): AstNode? {
            var current = node
            while (current.numberOfChildren == 1 && current.type !== PlSqlGrammar.VARIABLE_NAME) current = current.firstChild
            return current.takeIf { it.type === PlSqlGrammar.VARIABLE_NAME }
        }
    }
}
