//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:Suppress("DEPRECATION")

package com.felipebz.zpa.api.symbols

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.symbols.datatype.PlSqlDatatype
import com.felipebz.zpa.api.symbols.datatype.UnknownDatatype
import java.util.*

/**
 * Deprecated: part of the legacy symbol model, removed in the next major version. Use the read queries of
 * PlSqlVisitorContext instead: nameBinding, usageEvidence, hidingEvidence, exceptionBinding, regionUncertainty,
 * valueCategory and declaredType.
 */
@Deprecated(
    "Part of the legacy symbol model. It will be removed in the next major version. Use the read queries of " +
    "PlSqlVisitorContext instead: nameBinding, usageEvidence, hidingEvidence, exceptionBinding, " +
    "regionUncertainty, valueCategory and declaredType."
)
public open class Symbol(public val node: AstNode?,
                  public val kind: Kind,
                  public val scope: Scope,
                  datatype: PlSqlDatatype?,
                  name: String = "") {
    private val internalUsages = mutableListOf<AstNode>()
    private var internalModifiers = mutableListOf<AstNode>()

    public enum class Kind(public val value: String) {
        VARIABLE("variable"),
        PARAMETER("parameter"),
        CURSOR("cursor"),
        TYPE("type"),
        PACKAGE("package"),
        PROCEDURE("procedure"),
        FUNCTION("function"),
        TRIGGER("trigger"),
    }

    public val declaration: AstNode by lazy { node ?: throw IllegalStateException("Symbol must have a declaration") }

    public val name: String = node?.tokenValue ?: name

    public val type: PlSqlType = datatype?.type ?: PlSqlType.UNKNOWN

    public val datatype: PlSqlDatatype = datatype ?: UnknownDatatype

    public val modifiers: List<AstNode>
        get() = Collections.unmodifiableList(internalModifiers)

    public val usages: List<AstNode>
        get() = Collections.unmodifiableList(internalUsages)

    public val isGlobal: Boolean = if (kind in arrayOf(Kind.VARIABLE, Kind.CURSOR, Kind.TYPE)) {
        scope.isGlobal && scope.type == PlSqlGrammar.CREATE_PACKAGE
    } else {
        scope.isGlobal
    }

    public var innerScope: Scope? = null

    public fun hasModifier(modifier: String): Boolean {
        for (syntaxToken in modifiers) {
            if (syntaxToken.tokenValue.equals(modifier, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    public fun addModifiers(modifiers: List<AstNode>) {
        internalModifiers.addAll(modifiers)
    }

    public fun addUsage(usage: AstNode) {
        internalUsages.add(usage)
    }

    public fun `is`(kind: Kind): Boolean = kind == this.kind

    public fun called(name: String): Boolean = if (name.startsWith('"')) {
        name == this.name
    } else {
        name.equals(this.name, ignoreCase = true)
    }

    override fun toString(): String = "Symbol name=$name kind=$kind datatype=$datatype"
}
