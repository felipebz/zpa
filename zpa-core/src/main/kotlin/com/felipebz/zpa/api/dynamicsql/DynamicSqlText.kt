//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.dynamicsql

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.Token
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlTokenType
import com.felipebz.zpa.api.PlSqlVisitorContext
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.checks.IssueLocation
import java.util.*

/** A part of a dynamic statement whose text is not known statically, written into the built text as [placeholder]. */
@ZpaExperimentalApi
public class DynamicSqlHole internal constructor(
    /** The identifier that stands for the hole in [DynamicSqlText.text], such as `ZPA$1`. */
    public val placeholder: String,
    /** The expression of the scanned file that gives the hole its value. */
    public val expression: AstNode
) {
    override fun toString(): String = "$placeholder <- ${expression.type}"
}

/**
 * The SQL text a dynamic statement builds (`EXECUTE IMMEDIATE`, `OPEN … FOR`, `DBMS_SQL.PARSE`), parsed as one statement.
 *
 * - Every token and trivia of [root] carries the line and column of its first character in the scanned file: a
 *   character of a literal is at its place inside that literal, a placeholder at the start of its hole's expression, and
 *   a character produced by `CHR(n)` at the start of that call.
 * - Token values are the built text. A literal nested in the built SQL, written `'',.''` in the file, has the value
 *   `',.'`; an end position computed from a value (such as `Token.endColumn`) therefore falls short by the number of
 *   escapes the file needed, and spans lines differently when the value does.
 * - The tree is analyzed on its own: Oracle compiles dynamic SQL on its own, so names in it never bind to the locals,
 *   parameters or private members of the code that runs it. Placeholders bind to nothing. Declarations inside the text
 *   never become project declarations.
 */
@ZpaExperimentalApi
public class DynamicSqlText internal constructor(
    /** The `FILE_INPUT` root of the parsed text; it holds exactly one statement. */
    public val root: AstNode,
    /** The expression the text was built from, when it was given as one expression. */
    public val expression: AstNode?,
    /** The parts the text was built from, in order: the operands of the expression, or the parts given. */
    parts: List<AstNode>,
    /** The text that was parsed: literal values in order, holes as placeholders (or left out, see [holesDropped]). */
    public val text: String,
    /** The holes, in order. When [holesDropped], their placeholders do not occur in [text]. */
    holes: List<DynamicSqlHole>,
    /**
     * True when the text did not parse with placeholders and was parsed with every hole left out. The dropped holes
     * may have held more of the statement (a condition, a list of columns…), so the tree may be partial.
     */
    public val holesDropped: Boolean,
    private val holesByToken: Map<Token, List<DynamicSqlHole>>,
    private val exactByToken: Map<Token, DynamicSqlHole>,
    /** The visitor context the text was analyzed with: its local semantic facts. */
    @get:JvmSynthetic internal val context: PlSqlVisitorContext? = null,
    /** Whether a hole's expression of the scanned file is a number, as the scanned file's analysis tells. */
    private val isNumber: (AstNode) -> Boolean = { false },
    /** For each token of [root], the file position just after its last character, packed as line and column. */
    private val ends: Map<Token, Long> = emptyMap()
) {
    public val parts: List<AstNode> = Collections.unmodifiableList(ArrayList(parts))
    public val holes: List<DynamicSqlHole> = Collections.unmodifiableList(ArrayList(holes))

    /**
     * Whether [hole] writes only a value into the text: its placeholder lies inside string literals of the text, or
     * stands as an operand (a name of its own) whose expression the scanned file's analysis proves to be a number. Any
     * other hole may write a source, an alias, a column, a list or a declaration, so the tree may not be the statement
     * that runs. Always false when [holesDropped].
     */
    public fun writesOnlyValue(hole: DynamicSqlHole): Boolean = !holesDropped && writesOnlyValue(hole, isNumber)

    @JvmSynthetic
    internal fun writesOnlyValue(hole: DynamicSqlHole, isNumber: (AstNode) -> Boolean): Boolean {
        val tokens = holesByToken.filterValues { hole in it }.keys
        if (tokens.isNotEmpty() && tokens.all { it.type === PlSqlTokenType.STRING_LITERAL }) return true
        val operand = root.getDescendants(PlSqlGrammar.VARIABLE_NAME)
            .any { holeOf(it) === hole && it.parent.type !== PlSqlGrammar.MEMBER_EXPRESSION && it.parent.type !== PlSqlGrammar.METHOD_CALL }
        return operand && isNumber(hole.expression)
    }

    /** Whether [token] of [root] holds a placeholder, in whole or in part. */
    @JvmSynthetic
    internal fun holdsHole(token: Token): Boolean = holesByToken.containsKey(token)

    /**
     * The file position, packed as line and column, just after the last character of [token] of [root]: unlike
     * `Token.endLine` and `Token.endColumn`, which are computed from the token's value, it is a position of the scanned
     * file. Null for a token of another tree.
     */
    @JvmSynthetic
    internal fun endOf(token: Token): Long? = ends[token]

    /** The range of the scanned file that writes [node] of [root], or null when its end is not known there. */
    @JvmSynthetic
    internal fun location(node: AstNode, message: String): IssueLocation? {
        val first = node.tokenOrNull ?: return null
        val end = endOf(node.lastToken) ?: return null
        return IssueLocation.range(message, first.line, first.column, (end ushr 32).toInt(), end.toInt())
    }

    /**
     * The hole [node] stands for when the node is a placeholder: its tokens are exactly one token whose text is a whole
     * placeholder (an `IDENTIFIER` token, or a name node wrapping it). Null otherwise.
     */
    public fun holeOf(node: AstNode): DynamicSqlHole? {
        val token = node.tokenOrNull ?: return null
        if (node.hasChildren() && node.lastTokenOrNull !== token) return null
        return exactByToken[token]
    }

    public fun isPlaceholder(node: AstNode): Boolean = holeOf(node) != null

    /**
     * Every hole whose placeholder is written in a token of [node], in order, including placeholders glued to other
     * characters (`tab_ZPA$1`, where the name is only partly known).
     */
    public fun holesIn(node: AstNode): List<DynamicSqlHole> {
        val found = Collections.newSetFromMap(IdentityHashMap<DynamicSqlHole, Boolean>())
        node.tokens.forEach { token -> holesByToken[token]?.let(found::addAll) }
        return holes.filter { it in found }
    }

    override fun toString(): String = "DynamicSqlText(${if (holesDropped) "holes dropped, " else ""}$text)"
}
