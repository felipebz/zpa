//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.AstNodeType
import com.felipebz.zpa.api.squid.SemanticAstNode


public fun AstNode?.typeIs(type: AstNodeType): Boolean = this?.type == type

public fun AstNode?.typeIs(types: Array<out AstNodeType>): Boolean  =
    types.any { it == this?.type }

public fun AstNode.asSemantic(): SemanticAstNode = (this as SemanticAstNode)

public fun List<AstNode>.asSemantic(): List<SemanticAstNode> =
    this.map { it.asSemantic() }
