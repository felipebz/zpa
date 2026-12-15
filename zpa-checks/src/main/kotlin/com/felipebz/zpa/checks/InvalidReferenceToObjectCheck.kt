//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.FormsMetadataAwareCheck
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlPunctuator
import com.felipebz.zpa.api.annotations.*
import com.felipebz.zpa.api.matchers.MethodMatcher
import com.felipebz.zpa.metadata.FormsHostVariable
import com.felipebz.zpa.metadata.FormsHostVariableReference
import com.felipebz.zpa.project.OracleIdentifier
import com.felipebz.zpa.typeIs

@Rule(priority = Priority.MAJOR, tags = [Tags.BUG], category = RuleCategory.LOGIC_ERROR)
@ConstantRemediation("5min")
@RuleInfo(scope = RuleInfo.Scope.MAIN)
@ActivatedByDefault
public class InvalidReferenceToObjectCheck : AbstractBaseCheck(), FormsMetadataAwareCheck {

    private val verifiers = listOf(
            Verifier(MethodMatcher.create().name("find_alert").addParameter(), ObjectType.ALERT),
            Verifier(MethodMatcher.create().name("set_alert_button_property").addParameters(4), ObjectType.ALERT),
            Verifier(MethodMatcher.create().name("set_alert_property").addParameters(3), ObjectType.ALERT),
            Verifier(MethodMatcher.create().name("show_alert").addParameter(), ObjectType.ALERT),

            Verifier(MethodMatcher.create().name("find_lov").addParameter(), ObjectType.LOV),
            Verifier(MethodMatcher.create().name("get_lov_property").addParameters(2), ObjectType.LOV),
            Verifier(MethodMatcher.create().name("set_lov_column_property").addParameters(4), ObjectType.LOV),
            Verifier(MethodMatcher.create().name("set_lov_property").addParameters(3), ObjectType.LOV),
            Verifier(MethodMatcher.create().name("set_lov_property").addParameters(4), ObjectType.LOV),
            Verifier(MethodMatcher.create().name("show_lov").addParameter(), ObjectType.LOV),

            Verifier(MethodMatcher.create().name("find_block").addParameter(), ObjectType.BLOCK),
            Verifier(MethodMatcher.create().name("get_block_property").addParameters(2), ObjectType.BLOCK),
            Verifier(MethodMatcher.create().name("go_block").addParameter(), ObjectType.BLOCK),
            Verifier(MethodMatcher.create().name("set_block_property").addParameters(3), ObjectType.BLOCK),
            Verifier(MethodMatcher.create().name("set_block_property").addParameters(4), ObjectType.BLOCK),

            Verifier(MethodMatcher.create().name("checkbox_checked").addParameter(), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("convert_other_value").addParameter(), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("display_item").addParameters(2), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("find_item").addParameter(), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("get_item_instance_property").addParameters(3), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("get_item_property").addParameters(2), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("get_radio_button_property").addParameters(3), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("go_item").addParameter(), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("image_scroll").addParameters(3), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("image_zoom").addParameters(2), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("image_zoom").addParameters(3), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("play_sound").addParameter(), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("read_image_file").addParameters(3), 3, ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("read_sound_file").addParameters(3), 3, ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("recalculate").addParameter(), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("set_item_instance_property").addParameters(4), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("set_item_property").addParameters(3), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("set_item_property").addParameters(4), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("set_radio_button_property").addParameters(4), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("set_radio_button_property").addParameters(5), ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("write_image_file").addParameters(5), 3, ObjectType.ITEM),
            Verifier(MethodMatcher.create().name("write_sound_file").addParameters(5), 3, ObjectType.ITEM)
    )

    private val queryCalls = listOf(
        MethodMatcher.create().name("create_group_from_query").withNoParameterConstraint(),
        MethodMatcher.create().name("populate_group_with_query").withNoParameterConstraint()
    )
    private val blockProperty = MethodMatcher.create().name("set_block_property").addParameters(3)

    override fun init() {
        subscribeTo(PlSqlGrammar.METHOD_CALL, PlSqlGrammar.MEMBER_EXPRESSION)
    }

    override fun visitNode(node: AstNode) {
        if (node.type === PlSqlGrammar.MEMBER_EXPRESSION) {
            checkHostVariable(node)
            return
        }
        checkQueryText(node)
        val verifier = verifiers.firstOrNull { v -> v.matcher.matches(node) }

        if (verifier != null) {
            val argument = verifier.matcher.getArgumentsValues(node)[verifier.argumentToCheck]
            if (!isVarcharLiteral(argument)) {
                return
            }

            val value = argument.tokenOriginalValue.replace("'", "")

            val reportIssue = when (verifier.type) {
                ObjectType.ALERT -> validateAlert(value)
                ObjectType.BLOCK -> validateBlock(value)
                ObjectType.ITEM -> validateItem(value)
                ObjectType.LOV -> validateLov(value)
            }

            if (reportIssue) {
                addIssue(argument, getLocalizedMessage(), value,
                    verifier.matcher.methodName.uppercase()
                )

            }

        }
    }

    /**
     * `:block.item` or `:parameter.name` the form does not have. Forms compiles the PL/SQL of triggers and program units,
     * where such a reference fails ("bad bind variable"), but keeps the query of a record group as text and runs it only
     * when the group is populated. A form may not list its parameters: only a list with some is checked.
     */
    private fun checkHostVariable(node: AstNode) {
        val reference = FormsHostVariableReference.of(node) ?: return
        if (isTriggerCorrelationName(node, reference.qualifier)) return
        val (key, parameters) = missingHostVariable(node, reference) ?: return
        addIssue(node, getLocalizedMessage(key), *parameters)
    }

    /**
     * The `:qualifier.name` references written in the query or `WHERE` text that a built-in receives and runs later, as
     * text, when the group is populated or the block queried. Only the parts written as string literals are read; a
     * reference with a part whose value is unknown is skipped.
     */
    @OptIn(ZpaExperimentalApi::class)
    private fun checkQueryText(call: AstNode) {
        if (context.formsMetadata == null) return
        val arguments = call.getFirstChildOrNull(PlSqlGrammar.ARGUMENTS)?.getChildren(PlSqlGrammar.ARGUMENT) ?: return
        val condition = when {
            queryCalls.any { it.matches(call) } -> false
            blockProperty.matches(call) && positional(arguments[1])?.let(::isWhereProperty) == true -> true
            else -> return
        }
        val argument = arguments.getOrNull(if (condition) 2 else 1)?.let(::positional) ?: return
        val source = context.dynamicSqlSource(argument, call) ?: return
        val text = (if (condition) context.dynamicSqlCondition(source) else context.dynamicSql(source)) ?: return
        if (text.holesDropped) return
        for (node in text.root.getDescendants(PlSqlGrammar.MEMBER_EXPRESSION)) {
            if (text.holesIn(node).isNotEmpty()) continue
            val reference = FormsHostVariableReference.of(node) ?: continue
            val (key, parameters) = missingHostVariable(node, reference) ?: continue
            addIssue(text, node, getLocalizedMessage(key), *parameters)
        }
    }

    /** The expression of [argument] when it is written by position. */
    private fun positional(argument: AstNode): AstNode? =
        argument.takeIf { it.children.none { child -> child.type === PlSqlPunctuator.ASSOCIATION } }?.lastChild

    private fun isWhereProperty(property: AstNode): Boolean =
        property.type === PlSqlGrammar.VARIABLE_NAME && property.tokens.size == 1 && property.tokenValue.uppercase() in WHERE_PROPERTIES

    /** The message key and its parameters when the form does not have the host variable [reference] names. */
    private fun missingHostVariable(node: AstNode, reference: FormsHostVariableReference): Pair<String, Array<Any>>? {
        val metadata = context.formsMetadata ?: return null
        val qualifier = reference.qualifier.originalSpelling.removeSurrounding("\"")
        val name = reference.name.originalSpelling.removeSurrounding("\"")
        val parameters = arrayOf<Any>(qualifier, name, node.tokens.joinToString("") { it.originalValue })
        return when (val variable = metadata.hostVariable(reference)) {
            is FormsHostVariable.Item -> when {
                variable.blocks.isEmpty() -> "missingBlockMessage" to parameters
                variable.items.isEmpty() -> "missingItemMessage" to parameters
                else -> null
            }
            is FormsHostVariable.Parameter ->
                ("missingParameterMessage" to parameters).takeIf { variable.parameters.isEmpty() && metadata.parameters.isNotEmpty() }
            FormsHostVariable.Global, is FormsHostVariable.System -> null
        }
    }

    /** In a database trigger, `:new`, `:old`, `:parent` and the names its `REFERENCING` clause gives them. */
    private fun isTriggerCorrelationName(node: AstNode, qualifier: OracleIdentifier): Boolean {
        val trigger = node.getFirstAncestorOrNull(PlSqlGrammar.CREATE_TRIGGER) ?: return false
        if (qualifier.lookupName in CORRELATION_NAMES) return true
        return trigger.getDescendants(PlSqlGrammar.REFERENCING_CLAUSE).any { clause ->
            clause.getChildren(PlSqlGrammar.IDENTIFIER_NAME).any { OracleIdentifier.fromSource(it.tokenOriginalValue).lookupName == qualifier.lookupName }
        }
    }

    private fun validateAlert(value: String): Boolean {
        return context.formsMetadata?.alerts?.none { alert -> alert.equals(value, ignoreCase = true) } ?: false
    }

    private fun validateBlock(value: String): Boolean {
        return context.formsMetadata?.blocks?.none { block -> block.name.equals(value, ignoreCase = true) } ?: false
    }

    private fun validateItem(value: String): Boolean {
        val formsMetadata = context.formsMetadata ?: return false

        var reportIssue = true
        for (block in formsMetadata.blocks) {
            if (block.items.any { item ->
                        val fullName = "${block.name}.$item"
                        fullName.equals(value, ignoreCase = true)
                    }) {
                reportIssue = false
            }
        }
        return reportIssue
    }

    private fun validateLov(value: String): Boolean {
        return context.formsMetadata?.lovs?.none { lov -> lov.equals(value, ignoreCase = true) } ?: false
    }

    private enum class ObjectType {
        ALERT, BLOCK, ITEM, LOV
    }

    private inner class Verifier(val matcher: MethodMatcher, argumentToCheck: Int, val type: ObjectType) {
        val argumentToCheck: Int = argumentToCheck - 1

        constructor(matcher: MethodMatcher, type: ObjectType) : this(matcher, 1, type)
    }

    private fun isVarcharLiteral(argument: AstNode): Boolean {
        return if (argument.typeIs(PlSqlGrammar.LITERAL)) {
            argument.hasDirectChildren(PlSqlGrammar.CHARACTER_LITERAL)
        } else false
    }

    private companion object {
        val CORRELATION_NAMES = setOf("NEW", "OLD", "PARENT")
        val WHERE_PROPERTIES = setOf("DEFAULT_WHERE", "ONETIME_WHERE")
    }

}
