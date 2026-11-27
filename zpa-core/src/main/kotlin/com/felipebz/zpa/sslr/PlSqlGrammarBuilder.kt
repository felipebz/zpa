//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.sslr

import com.felipebz.flr.api.Grammar
import com.felipebz.flr.api.TokenType
import com.felipebz.flr.grammar.ContextKey
import com.felipebz.flr.grammar.GrammarRuleBuilder
import com.felipebz.flr.grammar.GrammarRuleKey
import com.felipebz.flr.grammar.LexerfulGrammarBuilder
import com.felipebz.flr.internal.vm.lexerful.TokenTypeDispatchExpression

public class PlSqlGrammarBuilder(private val builder: LexerfulGrammarBuilder) {

    public fun build(): Grammar = builder.build()

    public fun rule(ruleKey: GrammarRuleKey): GrammarRuleBuilder = builder.rule(ruleKey)

    public fun setRootRule(ruleKey: GrammarRuleKey) {
        builder.setRootRule(ruleKey)
    }

    public fun sequence(e1: Any, e2: Any): Any = builder.sequence(e1, e2)

    public fun sequence(e1: Any, e2: Any, vararg rest: Any): Any = builder.sequence(e1, e2, *rest)

    public fun firstOf(e1: Any, e2: Any): Any = builder.firstOf(e1, e2)

    public fun firstOf(e1: Any, e2: Any, vararg rest: Any): Any = builder.firstOf(e1, e2, *rest)

    public fun firstOf(rules: List<GrammarRuleKey>): Any {
        require(rules.size >= 2) { "firstOf requires at least 2 rules" }
        val rest = Array<Any>(rules.size - 2) { i -> rules[i + 2] }
        return builder.firstOf(rules[0], rules[1], *rest)
    }

    public fun <T> withContext(key: ContextKey<T>, value: T, e: Any): Any = builder.withContext(key, value, e)

    public fun <T> withContext(key: ContextKey<T>, value: T, e1: Any, vararg rest: Any): Any =
        builder.withContext(key, value, e1, *rest)

    public fun <T> withoutContext(key: ContextKey<T>, e: Any): Any = builder.withoutContext(key, e)

    public fun <T> withoutContext(key: ContextKey<T>, e1: Any, vararg rest: Any): Any =
        builder.withoutContext(key, e1, *rest)

    public fun <T> requireContext(key: ContextKey<T>, value: T): Any = builder.requireContext(key, value)

    public fun <T> requireContext(key: ContextKey<T>): Any = builder.requireContext(key)

    public fun optional(e: Any): Any = builder.optional(e)

    public fun optional(e1: Any, vararg rest: Any): Any = builder.optional(e1, *rest)

    public fun oneOrMore(e: Any): Any = builder.oneOrMore(e)

    public fun oneOrMore(e1: Any, vararg rest: Any): Any = builder.oneOrMore(e1, *rest)

    public fun zeroOrMore(e: Any): Any = builder.zeroOrMore(e)

    public fun zeroOrMore(e1: Any, vararg rest: Any): Any = builder.zeroOrMore(e1, *rest)

    public fun next(e: Any): Any = builder.next(e)

    public fun next(e1: Any, vararg rest: Any): Any = builder.next(e1, *rest)

    public fun nextNot(e: Any): Any = builder.nextNot(e)

    public fun nextNot(e1: Any, vararg rest: Any): Any = builder.nextNot(e1, *rest)

    /**
     * Matches each expression at most once, in any order. Every branch consumes the expression it starts
     * with, so the ordered choice always takes whichever expression comes next in the input.
     *
     * The expression tree grows factorially (n! paths), so this is only for small, closed sets; larger or
     * open-ended sets must use a repetition with an explicit alternative list instead.
     */
    public fun anyOrder(e1: Any, vararg rest: Any): Any {
        require(rest.size <= 2) { "anyOrder is limited to three expressions; got ${rest.size + 1}" }
        return anyOrder(listOf(e1, *rest))
    }

    private fun anyOrder(expressions: List<Any>): Any {
        if (expressions.size == 1) return builder.optional(expressions.first())
        val branches = expressions.map { e -> builder.sequence(e, anyOrder(expressions - e)) }
        return builder.optional(builder.firstOf(branches[0], branches[1], *branches.drop(2).toTypedArray()))
    }

    public fun nothing(): Any = builder.nothing()

    public fun buildWithMemoizationOfMatchesForAllRules(): Grammar = builder.buildWithMemoizationOfMatchesForAllRules()

    public fun adjacent(e: Any): Any = builder.adjacent(e)

    public fun anyTokenButNot(e: Any): Any = builder.anyTokenButNot(e)

    public fun isOneOfThem(t1: TokenType, vararg rest: TokenType): Any = builder.isOneOfThem(t1, *rest)

    public fun isOneOfThem(tokens: Array<TokenType>): Any {
        require(tokens.isNotEmpty())
        return builder.isOneOfThem(tokens[0], *tokens.copyOfRange(1, tokens.size))
    }

    public fun tokenTypeDispatch(vararg branches: Pair<TokenType, Any>): Any {
        return TokenTypeDispatchExpression(
            branches.associate { (tokenType, ruleKey) ->
                tokenType to builder.convertToExpression(ruleKey)
            }
        )
    }

    public fun bridge(from: TokenType, to: TokenType): Any = builder.bridge(from, to)

    public fun anyToken(): Any = builder.anyToken()

    public fun tillNewLine(): Any = builder.tillNewLine()

    public fun till(e: Any): Any = builder.till(e)

    public fun exclusiveTill(e: Any): Any = builder.exclusiveTill(e)

    public fun exclusiveTill(e1: Any, vararg rest: Any): Any = builder.exclusiveTill(e1, *rest)

}
