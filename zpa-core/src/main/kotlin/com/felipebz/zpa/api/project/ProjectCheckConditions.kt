//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/** The condition of a check constraint, as the dictionary keeps it or as a `CHECK (…)` writes it. */
@ZpaExperimentalApi
public object ProjectCheckConditions {

    /**
     * The columns [condition] keeps from null: a row is rejected unless the condition is true or unknown, so a part
     * `column IS NOT NULL` among the parts the condition joins with `AND` rejects every null in that column. Parentheses
     * around the condition or a part are allowed, and the column may be written unquoted in any case or quoted. Any
     * other shape proves nothing: `OR` at the top, `NOT (column IS NULL)`, `NVL`, a part of a `CASE`.
     */
    @JvmStatic
    public fun notNullColumns(condition: String): Set<ProjectIdentifier> {
        val tokens = tokens(condition) ?: return emptySet()
        val parts = conjuncts(tokens) ?: return emptySet()
        return parts.mapNotNullTo(LinkedHashSet()) { notNullColumn(unwrapped(it)) }
    }

    private class Token(val text: String, val quoted: Boolean) {
        val word: String get() = if (quoted) "" else text.uppercase()
    }

    /** The tokens of [text], comments left out; null when a quote or a comment is not closed. */
    private fun tokens(text: String): List<Token>? {
        val tokens = ArrayList<Token>()
        var index = 0
        while (index < text.length) {
            val char = text[index]
            when {
                char.isWhitespace() -> index++
                text.startsWith("--", index) -> index = text.indexOf('\n', index).let { if (it < 0) text.length else it + 1 }
                text.startsWith("/*", index) -> index = text.indexOf("*/", index + 2).takeIf { it >= 0 }?.plus(2) ?: return null
                char == '"' || char == '\'' -> {
                    val end = closing(text, index) ?: return null
                    tokens += Token(text.substring(index, end + 1), quoted = char == '"')
                    index = end + 1
                }
                char.isLetterOrDigit() || char == '_' -> {
                    val end = (index until text.length).firstOrNull { !text[it].isLetterOrDigit() && text[it] !in "_$#" } ?: text.length
                    tokens += Token(text.substring(index, end), quoted = false)
                    index = end
                }
                else -> {
                    tokens += Token(char.toString(), quoted = false)
                    index++
                }
            }
        }
        return tokens
    }

    /** The index of the quote that closes the one at [start]; a doubled quote stays inside. */
    private fun closing(text: String, start: Int): Int? {
        val quote = text[start]
        var index = start + 1
        while (index < text.length) {
            if (text[index] == quote) {
                if (text.getOrNull(index + 1) != quote) return index
                index++
            }
            index++
        }
        return null
    }

    /** The parts [tokens] joins with `AND` at its top level, or null when an `OR` joins them or the nesting is broken. */
    private fun conjuncts(tokens: List<Token>): List<List<Token>>? {
        val inner = unwrapped(tokens)
        val parts = ArrayList<List<Token>>()
        var depth = 0
        var start = 0
        for ((index, token) in inner.withIndex()) {
            when (token.word) {
                "(", "CASE" -> depth++
                ")", "END" -> if (--depth < 0) return null
                "OR" -> if (depth == 0) return null
                "AND" -> if (depth == 0) {
                    parts += inner.subList(start, index)
                    start = index + 1
                }
            }
        }
        if (depth != 0) return null
        parts += inner.subList(start, inner.size)
        return parts
    }

    /** [tokens] without the parentheses that enclose all of it. */
    private fun unwrapped(tokens: List<Token>): List<Token> {
        var current = tokens
        while (current.size >= 2 && current.first().word == "(" && closingParenthesis(current) == current.lastIndex) {
            current = current.subList(1, current.lastIndex)
        }
        return current
    }

    private fun closingParenthesis(tokens: List<Token>): Int? {
        var depth = 0
        for ((index, token) in tokens.withIndex()) {
            when (token.word) {
                "(" -> depth++
                ")" -> if (--depth == 0) return index
            }
        }
        return null
    }

    private fun notNullColumn(part: List<Token>): ProjectIdentifier? {
        if (part.size != 4 || part.drop(1).map { it.word } != listOf("IS", "NOT", "NULL")) return null
        val name = part.first()
        if (name.quoted) return name.text.takeIf { it.length > 2 }?.let(ProjectIdentifier::fromSource)
        return name.text.takeIf { it.first().isLetter() && it.uppercase() !in NOT_NAMES }?.let(ProjectIdentifier::fromSource)
    }

    private val NOT_NAMES = setOf("NULL", "NOT", "TRUE", "FALSE")
}
