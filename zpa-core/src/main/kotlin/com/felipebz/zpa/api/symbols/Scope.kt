//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:Suppress("DEPRECATION")

package com.felipebz.zpa.api.symbols

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.AstNodeType
import com.felipebz.flr.api.Token
import com.felipebz.zpa.api.PlSqlFile
import java.util.*

/**
 * Deprecated: part of the legacy symbol model, removed in the next major version. For names use the read queries of
 * PlSqlVisitorContext: nameBinding, usageEvidence, hidingEvidence, exceptionBinding, regionUncertainty, valueCategory
 * and declaredType. For properties of a unit (autonomous transaction, overriding member and the others) read the unit's
 * AST.
 */
@Deprecated(
    "Part of the legacy symbol model. It will be removed in the next major version. For names use the read " +
    "queries of PlSqlVisitorContext: nameBinding, usageEvidence, hidingEvidence, exceptionBinding, " +
    "regionUncertainty, valueCategory and declaredType. For properties of a unit (autonomous transaction, " +
    "overriding member and the others) read the unit's AST."
)
public interface Scope {
    public val isAutonomousTransaction: Boolean
    public val isOverridingMember: Boolean
    public val symbols: List<Symbol>
    public val tree: AstNode?
    public val outer: Scope?
    public val identifier: String?
    public val hasExceptionHandler: Boolean
    public val path: List<String>
    public val innerScopes: List<Scope>
    public val type: AstNodeType?
    public val isGlobal: Boolean
    public val plSqlFile: PlSqlFile?
    public val firstToken: Token?
    public val lastToken: Token?

    /**
     * @param kind of the symbols to look for
     * @return the symbols corresponding to the given kind
     */
    public fun getSymbols(kind: Symbol.Kind): List<Symbol>

    public fun getSymbolsAcessibleInScope(name: String, vararg kinds: Symbol.Kind): Deque<Symbol>
    public fun addSymbol(symbol: Symbol)
    public fun getSymbol(name: String, vararg kinds: Symbol.Kind): Symbol?
    public fun getSymbol(name: String, path: List<String>, vararg kinds: Symbol.Kind): Symbol?
    public fun addInnerScope(scope: Scope)
}
