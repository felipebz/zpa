//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.dynamicsql

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.GenericTokenType
import com.felipebz.flr.api.Token
import com.felipebz.flr.api.Trivia
import com.felipebz.zpa.api.*
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.dynamicsql.DynamicSqlHole
import com.felipebz.zpa.api.dynamicsql.DynamicSqlText
import com.felipebz.zpa.lexer.PlSqlLexer
import com.felipebz.zpa.lexer.StringLiteralSyntax
import com.felipebz.zpa.parser.PlSqlParser
import com.felipebz.zpa.project.FileId
import com.felipebz.zpa.project.ProjectAnalysisContext
import com.felipebz.zpa.squid.*
import java.nio.charset.StandardCharsets
import java.util.*

/** A lexer and a parser for built texts, with the configuration of the scanned files; created on first use. */
internal class DynamicSqlTools(configuration: PlSqlConfiguration) {
    val lexer by lazy { PlSqlLexer.create(configuration) }
    val parser by lazy { PlSqlParser.create(configuration) }
}

/**
 * Builds and parses the SQL text of dynamic statements for one scanned file. Nothing is done until a text is asked
 * for, and each expression (or list of parts) is built at most once: results, including null, are cached.
 *
 * The text is lexed as a file of its own with the file's configuration; each token's line and column is then rewritten
 * from a map of the text's characters to their place in the scanned file, and the rewritten tokens are parsed. The
 * tree is decorated by a fresh run of the semantic pipeline (symbols, then the project resolution visitors) under a
 * file id of its own, so no declaration of the text can match a project declaration of the scanned file.
 */
@OptIn(ZpaExperimentalApi::class)
internal class DynamicSqlSupport(
    /** The file's lexer and parser; created lazily and shared by the scans of one scanner. */
    private val tools: DynamicSqlTools,
    private val pipeline: SemanticAnalysisPipeline,
    private val fileId: FileId,
    private val capabilities: SemanticScanCapabilities
) {
    private val lexer get() = tools.lexer
    private val parser get() = tools.parser
    private val byExpression = IdentityHashMap<AstNode, Cached>()
    private val byParts = HashMap<PartsKey, Cached>()
    private val byCondition = IdentityHashMap<AstNode, Cached>()

    private class Cached(val text: DynamicSqlText?)

    /** Identity of a list of part nodes. */
    private class PartsKey(val parts: List<AstNode>) {
        override fun equals(other: Any?) =
            other is PartsKey && other.parts.size == parts.size && parts.indices.all { parts[it] === other.parts[it] }

        override fun hashCode() = parts.fold(1) { hash, node -> 31 * hash + System.identityHashCode(node) }
    }

    /** The text [expression] builds; [isNumber] tells whether a hole's expression of the scanned file is a number. */
    fun fromExpression(expression: AstNode, isNumber: (AstNode) -> Boolean = { false }): DynamicSqlText? =
        byExpression.getOrPut(expression) { Cached(build(expression, operands(expression), isNumber)) }.text

    /** The condition [expression] builds, read as the `WHERE` clause of [CONDITION_QUERY]; see [PlSqlVisitorContext.dynamicSqlCondition]. */
    fun fromCondition(expression: AstNode, isNumber: (AstNode) -> Boolean = { false }): DynamicSqlText? =
        byCondition.getOrPut(expression) { Cached(build(expression, operands(expression), isNumber, condition = true)) }.text

    /** The text this support built whose root is [root], or null. */
    fun textOf(root: AstNode): DynamicSqlText? =
        sequenceOf(byExpression.values, byParts.values, byCondition.values)
            .firstNotNullOfOrNull { cached -> cached.firstNotNullOfOrNull { it.text?.takeIf { text -> text.root === root } } }

    fun fromParts(parts: List<AstNode>, isNumber: (AstNode) -> Boolean = { false }): DynamicSqlText? {
        val copy = parts.toList()
        return byParts.getOrPut(PartsKey(copy)) { Cached(build(null, copy, isNumber)) }.text
    }

    /** How many expressions and lists of parts were asked for, whether or not they gave a text. */
    fun requests(): Int = byExpression.size + byParts.size + byCondition.size

    // Parts.

    private sealed interface Piece {
        val node: AstNode
    }

    /** Known text; [positions] holds the file position of each character, [ends] the position just after its encoding. */
    private class Known(override val node: AstNode, val value: String, val positions: LongArray, val ends: LongArray) : Piece

    private class Unknown(override val node: AstNode) : Piece {
        val position = pack(node.token.line, node.token.column)
        val end = node.lastToken.let { pack(it.endLine, it.endColumn) }
        lateinit var hole: DynamicSqlHole
    }

    /**
     * The operands of a concatenation, with parenthesized expressions unwrapped and nested concatenations flattened. A
     * concatenation that also adds or subtracts is one operand: `a || b + c` is the number `(a || b) + c`.
     */
    private fun operands(node: AstNode): List<AstNode> = when {
        node.type === PlSqlGrammar.CONCATENATION_EXPRESSION && node.children.all { it.type !== PlSqlPunctuator.PLUS && it.type !== PlSqlPunctuator.MINUS } ->
            node.children.filter { it.type !== PlSqlGrammar.CONCATENATION_OPERATOR }.flatMap(::operands)
        node.type === PlSqlGrammar.BRACKED_EXPRESSION && node.children.size == 3 -> operands(node.children[1])
        else -> listOf(node)
    }

    private fun piece(node: AstNode): Piece = literal(node) ?: chr(node) ?: Unknown(node)

    private fun literalToken(node: AstNode): Token? {
        val literal = when {
            node.type === PlSqlGrammar.CHARACTER_LITERAL -> node
            node.type === PlSqlGrammar.LITERAL && node.children.size == 1 && node.firstChild.type === PlSqlGrammar.CHARACTER_LITERAL -> node.firstChild
            else -> return null
        }
        return literal.token.takeIf { it.type === PlSqlTokenType.STRING_LITERAL }
    }

    private fun literal(node: AstNode): Known? {
        val token = literalToken(node) ?: return null
        val original = token.originalValue
        val decoded = StringLiteralSyntax.decode(original) ?: return null
        val inLiteral = positionsOf(token)
        val offsets = decoded.offsets
        // The closing delimiter: the last quote, or the character before it in an alternative-quoted literal.
        val closing = if (original.startsWith("q'", if (original.startsWith("n", ignoreCase = true)) 1 else 0, ignoreCase = true)) original.length - 2 else original.length - 1
        val ends = LongArray(decoded.value.length) { inLiteral[if (it + 1 < offsets.size) offsets[it + 1] else closing] }
        return Known(node, decoded.value, LongArray(decoded.value.length) { inLiteral[offsets[it]] }, ends)
    }

    /** `CHR(n)` with an integer literal: that character, at the start of the call. */
    private fun chr(node: AstNode): Known? {
        if (node.type !== PlSqlGrammar.METHOD_CALL || node.children.size != 2) return null
        val (name, arguments) = node.children
        if (name.type !== PlSqlGrammar.VARIABLE_NAME || name.tokens.size != 1 || !name.tokenValue.equals("CHR", ignoreCase = true)) return null
        if (arguments.type !== PlSqlGrammar.ARGUMENTS) return null
        val argument = arguments.getChildren(PlSqlGrammar.ARGUMENT).singleOrNull() ?: return null
        val tokens = argument.tokens
        if (tokens.size != 1 || tokens[0].type !== PlSqlTokenType.INTEGER_LITERAL) return null
        val code = tokens[0].originalValue.toIntOrNull() ?: return null
        if (code !in 0..0xFFFF || code.toChar().isSurrogate()) return null
        val last = node.lastToken
        return Known(node, code.toChar().toString(), longArrayOf(pack(node.token.line, node.token.column)), longArrayOf(pack(last.endLine, last.endColumn)))
    }

    /** The file position of every character of a token's original text (lines break like the lexer's). */
    private fun positionsOf(token: Token): LongArray {
        val text = token.originalValue
        val result = LongArray(text.length)
        var line = token.line
        var column = token.column
        for (index in text.indices) {
            result[index] = pack(line, column)
            val c = text[index]
            if (c == '\n' || c == '\r' && text.getOrNull(index + 1) != '\n') {
                line++
                column = 0
            } else {
                column++
            }
        }
        return result
    }

    // Text.

    private fun build(expression: AstNode?, parts: List<AstNode>, isNumber: (AstNode) -> Boolean, condition: Boolean = false): DynamicSqlText? {
        if (parts.isEmpty()) return null
        val pieces = parts.map(::piece)
        if (pieces.none { it is Known && literalToken(it.node) != null }) return null
        val known = pieces.filterIsInstance<Known>().joinToString("") { it.value }.uppercase()
        // The placeholder prefix never occurs in the known text, so no name written there can equal or contain it.
        var prefix = PLACEHOLDER_PREFIX
        while (known.contains(prefix)) prefix += "$"
        pieces.filterIsInstance<Unknown>().forEachIndexed { index, unknown -> unknown.hole = DynamicSqlHole("$prefix${index + 1}", unknown.node) }
        val holes = pieces.filterIsInstance<Unknown>().map { it.hole }
        val first = pieces.first().node.token
        val treeFileId = FileId("${fileId.value}#dynamic${if (condition) "-condition" else ""}@${first.line}:${first.column}")
        val parsed = attempt(expression, parts, pieces, holes, dropHoles = false, treeFileId, isNumber, condition)
            ?: if (holes.isNotEmpty()) attempt(expression, parts, pieces, holes, dropHoles = true, treeFileId, isNumber, condition) else null
        return parsed
    }

    private class Built(val text: String, val positions: LongArray, val ends: LongArray, val placeholders: List<Triple<Int, Int, DynamicSqlHole>>)

    private fun assemble(pieces: List<Piece>, dropHoles: Boolean): Built {
        val text = StringBuilder()
        val positions = ArrayList<Long>()
        val ends = ArrayList<Long>()
        val placeholders = ArrayList<Triple<Int, Int, DynamicSqlHole>>()
        var inString = false
        var afterPlaceholder: Long? = null
        fun append(c: Char, position: Long, end: Long = position) {
            text.append(c)
            positions += position
            ends += end
            if (c == '\'') inString = !inString
        }
        for (piece in pieces) {
            when (piece) {
                is Known -> piece.value.forEachIndexed { index, c ->
                    val padding = afterPlaceholder
                    if (index == 0 && padding != null) {
                        if (!touches(c) && !c.isWhitespace()) append(' ', padding)
                        afterPlaceholder = null
                    }
                    append(c, piece.positions[index], piece.ends[index])
                }
                is Unknown -> {
                    if (dropHoles) continue
                    val last = text.lastOrNull()
                    // Pad unless the placeholder is inside a string of the built SQL or glued to a name or a dot.
                    if (!inString && last != null && (afterPlaceholder != null || !touches(last) && !last.isWhitespace())) append(' ', piece.position)
                    val start = text.length
                    piece.hole.placeholder.forEach { append(it, piece.position, piece.end) }
                    placeholders += Triple(start, text.length, piece.hole)
                    afterPlaceholder = if (inString) null else piece.position
                }
            }
        }
        return Built(text.toString(), positions.toLongArray(), ends.toLongArray(), placeholders)
    }

    /** A placeholder glues to a name character or a dot; next to anything else but a blank it gets a blank. */
    private fun touches(c: Char) = c == '.' || c == '_' || c == '$' || c == '#' || c.isLetterOrDigit()

    /**
     * [built] after the query that reads a condition: [CONDITION_QUERY], then `WHERE` unless the condition starts with
     * it. The added characters stand at the place of the condition's first character.
     */
    private fun asCondition(built: Built): Built {
        val head = CONDITION_QUERY + if (LEADING_WHERE.containsMatchIn(built.text)) " " else " WHERE "
        val at = built.positions.firstOrNull() ?: return built
        return Built(
            head + built.text,
            LongArray(head.length) { at } + built.positions,
            LongArray(head.length) { at } + built.ends,
            built.placeholders.map { (start, stop, hole) -> Triple(start + head.length, stop + head.length, hole) }
        )
    }

    // Parse.

    private fun attempt(
        expression: AstNode?,
        parts: List<AstNode>,
        pieces: List<Piece>,
        holes: List<DynamicSqlHole>,
        dropHoles: Boolean,
        treeFileId: FileId,
        isNumber: (AstNode) -> Boolean,
        condition: Boolean
    ): DynamicSqlText? {
        val built = assemble(pieces, dropHoles).let { if (condition) asCondition(it) else it }
        if (built.text.isBlank()) return null
        val lexed = try {
            lexer.lex(built.text)
        } catch (e: Exception) {
            return null
        }
        val lineStarts = lineStarts(built.text)
        val holesByToken = IdentityHashMap<Token, List<DynamicSqlHole>>()
        val exactByToken = IdentityHashMap<Token, DynamicSqlHole>()
        val ends = IdentityHashMap<Token, Long>()
        val tokens = lexed.map { token ->
            val offset = offset(token, lineStarts)
            val mapped = relocate(token, lineStarts, built)
            val end = offset + token.originalValue.length
            if (end > offset) built.ends.getOrNull(end - 1)?.let { ends[mapped] = it }
            val inside = built.placeholders.filter { (start, stop) -> start < end && offset < stop }
            if (inside.isNotEmpty()) holesByToken[mapped] = inside.map { it.third }
            inside.singleOrNull { (start, stop) -> start == offset && stop == end }?.let { exactByToken[mapped] = it.third }
            mapped
        }
        val root = try {
            parser.parse(tokens)
        } catch (e: Exception) {
            return null
        }
        if (root.children.count { it.type !== GenericTokenType.EOF } != 1 || root.hasDescendant(PlSqlGrammar.RECOVERY)) return null

        val context = PlSqlVisitorContext(root, null as PlSqlFile?, null)
        val text = DynamicSqlText(root, expression, parts, built.text, holes, dropHoles, holesByToken, exactByToken, context, isNumber, ends)
        // A value written into the text adds no declaration, source or statement: the text is then all its tokens.
        context.tokensAreWholeText = !dropHoles && holes.all { text.writesOnlyValue(it, isNumber) }
        PlSqlAstWalker(pipeline.create(treeFileId).all).walk(context, capabilities)
        return text
    }

    /** Offsets where each line of [text] starts, breaking lines like the lexer (LF, or CR not followed by LF). */
    private fun lineStarts(text: String): IntArray {
        val starts = arrayListOf(0)
        for (index in text.indices) {
            val c = text[index]
            if (c == '\n' || c == '\r' && text.getOrNull(index + 1) != '\n') starts += index + 1
        }
        return starts.toIntArray()
    }

    private fun offset(token: Token, lineStarts: IntArray): Int = lineStarts[token.line - 1] + token.column

    /** The token, with its trivia, at the file position of its first character. */
    private fun relocate(token: Token, lineStarts: IntArray, built: Built): Token {
        val position = built.positions.getOrElse(offset(token, lineStarts)) { built.positions.last() }
        val trivia = token.trivia.map { trivia ->
            val pieces = trivia.tokens.map { relocate(it, lineStarts, built) }
            if (trivia.isComment) Trivia.createComment(pieces.single()) else Trivia.createSkippedText(pieces)
        }
        return Token.builder(token).setLine(line(position)).setColumn(column(position)).setTrivia(trivia).build()
    }

    companion object {
        /** Placeholder spelling: `ZPA$` and the hole's number, extended with `$` while the known text contains it. */
        const val PLACEHOLDER_PREFIX = "ZPA$"

        /** The query whose `WHERE` clause a condition text is read as. */
        const val CONDITION_QUERY = "SELECT NULL FROM DUAL"

        private val LEADING_WHERE = Regex("^\\s*WHERE(?![A-Za-z0-9_$#])", RegexOption.IGNORE_CASE)

        private fun pack(line: Int, column: Int) = (line.toLong() shl 32) or column.toLong()
        private fun line(position: Long) = (position ushr 32).toInt()
        private fun column(position: Long) = position.toInt()

        /** Support for a context not created by the scanner: default configuration, no project. */
        fun standalone(file: PlSqlFile?): DynamicSqlSupport = DynamicSqlSupport(
            DynamicSqlTools(PlSqlConfiguration(StandardCharsets.UTF_8, true)),
            SemanticAnalysisPipeline(ProjectAnalysisContext.NOT_PREPARED),
            FileId(file?.path()?.toString() ?: "dynamic.sql"),
            SemanticScanCapabilities(createNotPreparedProjectAnalysis())
        )
    }
}
