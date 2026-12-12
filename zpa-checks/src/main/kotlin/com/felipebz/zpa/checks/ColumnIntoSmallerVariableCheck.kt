//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.DmlGrammar
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlKeyword
import com.felipebz.zpa.api.annotations.*
import com.felipebz.zpa.api.project.ProjectExternalDatatype
import com.felipebz.zpa.api.project.ProjectExternalTypeDescription
import com.felipebz.zpa.api.semantics.*

@Rule(priority = Priority.MAJOR, tags = [Tags.BUG], category = RuleCategory.LOGIC_ERROR)
@ConstantRemediation("5min")
@RuleInfo(scope = RuleInfo.Scope.ALL)
@ActivatedByDefault
@OptIn(ZpaExperimentalApi::class)
public class ColumnIntoSmallerVariableCheck : AbstractBaseCheck() {

    private enum class Unit(val key: String) { CHARACTERS("charactersMessage"), BYTES("bytesMessage"), DIGITS("digitsMessage") }

    /** A size: a length, or the digits before the point for a number. [raw] tells `RAW` apart from text. */
    private class Size(val value: Int, val unit: Unit, val raw: Boolean = false) {
        val numeric get() = unit == Unit.DIGITS
    }

    /** What one select item lands in through [target]: the [name] the message gives it, and its size when proven. */
    private class Slot(val target: AstNode, val name: String, val size: Size?)

    override fun init() {
        subscribeTo(DmlGrammar.INTO_CLAUSE)
    }

    /** The declarations of the file by the position of their name, built the first time a target or cursor needs one. */
    private var declarations: Map<Long, AstNode>? = null

    override fun visitFile(node: AstNode) {
        declarations = null
    }

    override fun visitNode(node: AstNode) {
        val items = items(node) ?: return
        val bulk = node.hasDirectChildren(PlSqlKeyword.BULK)
        val targets = node.children.filter { it.type !is PlSqlKeyword && it.tokenValue != "," }
        val slots = targets.singleOrNull()?.let { slots(it, bulk) } ?: targets.map { slot(it, bulk) }
        if (items.size != slots.size) return
        for ((item, slot) in items.zip(slots)) check(item, slot)
    }

    /** The values the targets of [into] receive, in order; null when they cannot be paired by position. */
    private fun items(into: AstNode): List<AstNode?>? {
        val parent = into.parent
        return when (parent.type) {
            DmlGrammar.QUERY_BLOCK -> selectItems(parent)
            DmlGrammar.RETURNING_INTO_CLAUSE -> parent.children.filter { it.type !is PlSqlKeyword && it.type !== into.type && it.tokenValue != "," }
            PlSqlGrammar.FETCH_STATEMENT -> cursorQuery(parent.getFirstChild(PlSqlGrammar.MEMBER_EXPRESSION, PlSqlGrammar.VARIABLE_NAME))
            else -> null
        }
    }

    private fun selectItems(block: AstNode): List<AstNode?>? = block.getChildren(DmlGrammar.SELECT_COLUMN).map { column ->
        if (column.tokens.lastOrNull()?.value == "*") return null
        column.firstChild
    }

    /** The select items of the query of the explicit cursor [name] declares in this file, when it is one query block. */
    private fun cursorQuery(name: AstNode): List<AstNode?>? {
        val declaration = (context.nameBinding(name) as? NameBinding.Local)?.declaration ?: return null
        if (declaration.kind != NameDeclarationKind.CURSOR || declaration.fileId != null) return null
        val cursor = declarationNode(name, declaration.line, declaration.column)?.takeIf { it.type === PlSqlGrammar.CURSOR_DECLARATION } ?: return null
        val query = cursor.getFirstChildOrNull(DmlGrammar.SELECT_EXPRESSION) ?: return null
        val block = query.getChildren(DmlGrammar.QUERY_BLOCK).singleOrNull()?.takeIf { query.children.none { it.type === PlSqlKeyword.UNION } } ?: return null
        return selectItems(block)
    }

    private fun check(item: AstNode?, slot: Slot) {
        if (item == null || (item.type !== PlSqlGrammar.VARIABLE_NAME && item.type !== PlSqlGrammar.MEMBER_EXPRESSION)) return
        val own = slot.size ?: return
        val binding = context.columnBinding(item) as? ColumnBinding.Column ?: return
        if (binding.exists != true) return
        val column = binding.column?.datatype?.orElse(null)?.let(::columnSize) ?: return
        if (own.numeric != column.numeric || own.raw != column.raw || own.value >= column.value) return
        addIssue(slot.target, getLocalizedMessage(column.unit.key), binding.name, column.value, slot.name, own.value)
    }

    /**
     * What the items land in through [target], the only target: one per field when it is a record, else itself. With
     * BULK COLLECT, [target] is a collection and its element is what takes them. Null when [target] is not known.
     */
    private fun slots(target: AstNode, bulk: Boolean): List<Slot>? {
        val type = targetType(target, bulk) ?: return null
        val name = text(target)
        if (type !is DeclaredType.Record) return listOf(Slot(target, name, size(type)))
        return type.fields.map { field ->
            val fieldType = fieldNode(target, field.declaration)?.getFirstChildOrNull(PlSqlGrammar.DATATYPE)?.let(context::declaredType)
            Slot(target, "$name.${field.name.uppercase()}", fieldType?.let(::size))
        }
    }

    /** One of several targets, each taking one item: Oracle takes a record only as the only target. */
    private fun slot(target: AstNode, bulk: Boolean) = Slot(target, text(target), targetType(target, bulk)?.let(::size))

    /** The declared type of [target], or of its collection's element with BULK COLLECT. */
    private fun targetType(target: AstNode, bulk: Boolean): DeclaredType? {
        val type = context.declaredType(targetDatatype(target) ?: return null)
        if (!bulk) return type
        return context.declaredType((type as? DeclaredType.Collection)?.element ?: return null)
    }

    /** The written type of the variable, constant, parameter or record field of this file [target] names. */
    private fun targetDatatype(target: AstNode): AstNode? {
        val node = when (target.type) {
            PlSqlGrammar.VARIABLE_NAME -> {
                val declaration = (context.nameBinding(target) as? NameBinding.Local)?.declaration ?: return null
                if (declaration.fileId != null) return null
                if (declaration.kind != NameDeclarationKind.VARIABLE && declaration.kind != NameDeclarationKind.PARAMETER) return null
                declarationNode(target, declaration.line, declaration.column)
                    ?.takeIf { it.type === PlSqlGrammar.VARIABLE_DECLARATION || it.type === PlSqlGrammar.PARAMETER_DECLARATION }
            }
            PlSqlGrammar.MEMBER_EXPRESSION ->
                fieldNode(target, (context.fieldBinding(target.lastChild) as? FieldBinding.Field)?.declaration ?: return null)
            else -> null
        }
        return node?.getFirstChildOrNull(PlSqlGrammar.DATATYPE)
    }

    private fun fieldNode(from: AstNode, field: FieldDeclaration): AstNode? {
        if (field.kind != FieldDeclarationKind.RECORD_FIELD || field.fileId != null) return null
        return declarationNode(from, field.line, field.column)?.takeIf { it.type === PlSqlGrammar.RECORD_FIELD_DECLARATION }
    }

    private fun size(type: DeclaredType): Size? = when (type) {
        is DeclaredType.BuiltIn -> builtInSize(type.name, type.constraints)
        is DeclaredType.Anchored -> type.description.takeIf { it.status == ProjectExternalTypeDescription.Status.RESOLVED }
            ?.lookup?.flatMap { it.column }?.flatMap { it.datatype }?.orElse(null)?.let(::columnSize)
        else -> null
    }

    private fun text(node: AstNode) = node.tokens.joinToString("") { it.value }

    /** The variable, parameter, cursor or record field declaration whose name is at [line] and [column]. */
    private fun declarationNode(from: AstNode, line: Int, column: Int): AstNode? {
        val byPosition = declarations ?: HashMap<Long, AstNode>().also { map ->
            val root = generateSequence(from) { it.parentOrNull }.last()
            for (node in root.getDescendants(
                PlSqlGrammar.VARIABLE_DECLARATION, PlSqlGrammar.PARAMETER_DECLARATION, PlSqlGrammar.CURSOR_DECLARATION,
                PlSqlGrammar.RECORD_FIELD_DECLARATION
            )) {
                val token = node.getFirstChildOrNull(PlSqlGrammar.IDENTIFIER_NAME)?.token ?: continue
                map.putIfAbsent(position(token.line, token.column), node)
            }
            declarations = map
        }
        return byPosition[position(line, column)]
    }

    private fun position(line: Int, column: Int) = line.toLong() shl 32 or column.toLong()

    private fun builtInSize(name: String, constraints: WrittenTypeConstraints): Size? {
        val length = (constraints.length as? WrittenTypeConstraint.Value)?.value
        return when (name) {
            "VARCHAR2", "VARCHAR" -> length?.let { Size(it, if (constraints.lengthSemantics == LengthSemantics.BYTE) Unit.BYTES else Unit.CHARACTERS) }
            "CHAR", "CHARACTER" -> if (constraints.length == null) Size(1, Unit.CHARACTERS) else length?.let { Size(it, Unit.CHARACTERS) }
            "NCHAR" -> if (constraints.length == null) Size(1, Unit.CHARACTERS) else length?.let { Size(it, Unit.CHARACTERS) }
            "NVARCHAR2" -> length?.let { Size(it, Unit.CHARACTERS) }
            "RAW" -> length?.let { Size(it, Unit.BYTES, raw = true) }
            "NUMBER", "NUMERIC", "DECIMAL", "DEC" -> numberSize(name, constraints)
            "INTEGER", "INT", "SMALLINT" -> Size(38, Unit.DIGITS)
            else -> null
        }
    }

    /** Digits before the point: precision minus scale; `*` is 38; NUMERIC, DECIMAL and DEC alone are 38. */
    private fun numberSize(name: String, constraints: WrittenTypeConstraints): Size? {
        val scale = when (val written = constraints.scale) {
            null -> 0
            is WrittenTypeConstraint.Value -> written.value
            else -> return null
        }
        val precision = when (val written = constraints.precision) {
            null -> if (name == "NUMBER") return null else 38
            is WrittenTypeConstraint.Value -> written.value
            WrittenTypeConstraint.Maximum -> 38
            WrittenTypeConstraint.Unknown -> return null
        }
        return Size((precision - scale).coerceAtLeast(0), Unit.DIGITS)
    }

    /** The size the dictionary gives a column of [datatype]; null without a length or precision. */
    private fun columnSize(datatype: ProjectExternalDatatype): Size? {
        if (datatype.typeOwner.isPresent) return null
        val length = datatype.length.takeIf { it.isPresent }?.asInt
        val chars = datatype.lengthSemantics.orElse(null) == com.felipebz.zpa.api.project.ProjectExternalDatatype.LengthSemantics.CHAR
        return when (datatype.name.uppercase()) {
            "VARCHAR2", "VARCHAR", "CHAR" -> length?.let { Size(it, if (chars) Unit.CHARACTERS else Unit.BYTES) }
            "NVARCHAR2", "NCHAR" -> length?.let { Size(it, Unit.CHARACTERS) }
            "RAW" -> length?.let { Size(it, Unit.BYTES, raw = true) }
            "NUMBER" -> datatype.precision.takeIf { it.isPresent }?.asInt?.let { precision ->
                Size((precision - datatype.scale.orElse(0)).coerceAtLeast(0), Unit.DIGITS)
            }
            else -> null
        }
    }
}
