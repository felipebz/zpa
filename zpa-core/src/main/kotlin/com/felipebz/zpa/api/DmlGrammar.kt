//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api

import com.felipebz.flr.grammar.ContextKey
import com.felipebz.flr.grammar.GrammarRuleKey
import com.felipebz.zpa.api.PlSqlGrammar.*
import com.felipebz.zpa.api.PlSqlKeyword.*
import com.felipebz.zpa.api.PlSqlPunctuator.*
import com.felipebz.zpa.api.PlSqlTokenType.INTEGER_LITERAL
import com.felipebz.zpa.api.RowPatternGrammar.ROW_PATTERN_CLAUSE
import com.felipebz.zpa.api.SingleRowSqlFunctionsGrammar.*
import com.felipebz.zpa.sslr.PlSqlGrammarBuilder

/** The kind of row source being parsed; DELETE and UPDATE targets have none. */
internal enum class RowSource { QUERY, MERGE }

/**
 * Set while parsing a row source: query FROM/JOIN items (QUERY) and MERGE USING (MERGE). Oracle 26 accepts
 * GRAPH_TABLE in both but rejects it as a DELETE/UPDATE target at parse time (ORA-40968 is raised before a
 * malformed body or trailing garbage is diagnosed). SAMPLE is only valid in a query (ORA-30560).
 */
internal val ROW_SOURCE_CONTEXT: ContextKey<RowSource> = ContextKey()

public enum class DmlGrammar : GrammarRuleKey {

    TABLE_REFERENCE,
    FLASHBACK_QUERY_CLAUSE,
    SAMPLE_CLAUSE,
    PARTITION_EXTENSION_CLAUSE,
    DML_TABLE_EXPRESSION_CLAUSE,
    SUBQUERY_RESTRICTION_CLAUSE,
    DML_SUBQUERY_TARGET,
    VECTOR_CHUNKS_TABLE,
    ALIAS,
    VALUES_EXPRESSION_CLAUSE,
    CTE_VALUES_CLAUSE,
    PARTITION_BY_CLAUSE,
    WINDOWING_LIMIT,
    WINDOWING_CLAUSE,
    KEEP_CLAUSE,
    NULL_TREATMENT_CLAUSE,
    ANALYTIC_CLAUSE,
    WINDOW_CLAUSE,
    QUALIFY_CLAUSE,
    ON_OR_USING_EXPRESSION,
    INNER_CROSS_JOIN_CLAUSE,
    CROSS_OUTER_APPLY_CLAUSE,
    OUTER_JOIN_TYPE,
    QUERY_PARTITION_CLAUSE,
    OUTER_JOIN_CLAUSE,
    JOIN_TO_ONE_CLAUSE,
    JOIN_TO_ONE_ITEM,
    NESTED_CLAUSE,
    JOIN_CLAUSE,
    SELECT_COLUMN,
    FROM_CLAUSE,
    FROM_USING_CLAUSE,
    WHERE_CLAUSE,
    INTO_CLAUSE,
    GROUP_BY_CLAUSE,
    HAVING_CLAUSE,
    ORDER_BY_ITEM,
    ORDER_BY_CLAUSE,
    OFFSET_CLAUSE,
    FETCH_ROW_CLAUSE,
    ROW_LIMITING_PARTITION,
    ROW_LIMITING_ACCURACY_CLAUSE,
    ROW_LIMITING_CLAUSE,
    FOR_UPDATE_CLAUSE,
    CONNECT_BY_CLAUSE,
    START_WITH_CLAUSE,
    HIERARCHICAL_QUERY_CLAUSE,
    WITH_CLAUSE,
    SUBQUERY_FACTORING_CLAUSE,
    SEARCH_CLAUSE,
    CYCLE_CLAUSE,
    RETURNING_INTO_CLAUSE,
    QUERY_BLOCK,
    SELECT_EXPRESSION,
    DELETE_EXPRESSION,
    UPDATE_COLUMN,
    UPDATE_EXPRESSION,
    INSERT_COLUMNS,
    INSERT_EXPRESSION,
    SINGLE_TABLE_INSERT,
    INSERT_INTO_CLAUSE,
    VALUES_CLAUSE,
    INSERT_SET_CLAUSE,
    MULTI_TABLE_INSERT,
    CONDITIONAL_INSERT_CLAUSE,
    MERGE_EXPRESSION,
    MERGE_UPDATE_CLAUSE,
    MERGE_INSERT_CLAUSE,
    ERROR_LOGGING_CLAUSE,
    DML_COMMAND,
    EXPLAIN_PLAN,
    GROUPING_EXPRESSION_LIST,
    ROLLUP_CUBE_CLAUSE,
    GROUPING_SETS_CLAUSE,

    MODEL_CLAUSE,
    CELL_REFERENCE_OPTIONS,
    RETURN_ROWS_CLAUSE,
    REFERENCE_MODEL,
    MAIN_MODEL,
    MODEL_COLUMN_CLAUSES,
    REFERENCE_MODEL_COLUMN_CLAUSES,
    MODEL_PARTITION_BY_CLAUSE,
    MODEL_DIMENSION_BY_CLAUSE,
    MODEL_MEASURES_CLAUSE,
    MODEL_COLUMN,
    MODEL_RULES_CLAUSE,
    MODEL_RULE,
    MODEL_ITERATE_CLAUSE,
    CELL_ASSIGNMENT,
    MODEL_CELL_REFERENCE,
    MODEL_CELL_REFERENCE_SUFFIX,
    MODEL_CELL_REFERENCE_ITEM,
    MODEL_ORDER_BY_CLAUSE,
    MODEL_ORDER_BY_ITEM,
    MODEL_PRESENT_CONDITION,
    SINGLE_COLUMN_FOR_LOOP,
    MULTI_COLUMN_FOR_LOOP,

    BACKED_LIST,
    PIVOT_CLAUSE,
    UNPIVOT_CLAUSE,
    PIVOT_FOR_CLAUSE,
    PIVOT_IN_CLAUSE,
    UNPIVOT_IN_CLAUSE;

    public companion object {
        public fun buildOn(b: PlSqlGrammarBuilder) {
            createSelectExpression(b)
            createDeleteExpression(b)
            createUpdateExpression(b)
            createInsertExpression(b)
            createMergeExpression(b)
            createExplainPlan(b)

            b.rule(DML_COMMAND).define(
                    b.firstOf(
                            SELECT_EXPRESSION,
                            DELETE_EXPRESSION,
                            UPDATE_EXPRESSION,
                            INSERT_EXPRESSION,
                            MERGE_EXPRESSION,
                            EXPLAIN_PLAN),
                    b.optional(SEMICOLON))
        }

        // https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/EXPLAIN-PLAN.html
        private fun createExplainPlan(b: PlSqlGrammarBuilder) {
            // DDL rules may consume their own semicolon. Do not let DML_COMMAND consume another one.
            fun explainedDdl(rule: Any) = b.sequence(rule, b.nextNot(SEMICOLON))
            // ALTER INDEX is explainable only with REBUILD; keep the existing ALTER_INDEX AST for that branch.
            val rebuildIndex = b.sequence(
                b.next(ALTER, INDEX, UNIT_NAME, REBUILD),
                explainedDdl(DdlGrammar.ALTER_INDEX))
            b.rule(EXPLAIN_PLAN).define(
                EXPLAIN, PLAN,
                b.optional(SET, STATEMENT_ID, EQUALS, CHARACTER_LITERAL),
                b.optional(INTO, TABLE_REFERENCE),
                FOR,
                b.firstOf(
                    SELECT_EXPRESSION,
                    INSERT_EXPRESSION,
                    UPDATE_EXPRESSION,
                    DELETE_EXPRESSION,
                    MERGE_EXPRESSION,
                    explainedDdl(DdlGrammar.CREATE_TABLE),
                    explainedDdl(DdlGrammar.CREATE_INDEX),
                    rebuildIndex))
        }

        private fun createSelectExpression(b: PlSqlGrammarBuilder) {

            b.rule(TABLE_REFERENCE).define(
                    b.optional(IDENTIFIER_NAME, DOT),
                    IDENTIFIER_NAME,
                    b.optional(REMOTE, IDENTIFIER_NAME, b.zeroOrMore(DOT, IDENTIFIER_NAME)))

            b.rule(PARTITION_EXTENSION_CLAUSE).define(
                b.firstOf(PARTITION, SUBPARTITION),
                b.firstOf(
                    b.sequence(
                        LPARENTHESIS,
                        IDENTIFIER_NAME,
                        RPARENTHESIS
                    ),
                    b.sequence(
                        FOR,
                        LPARENTHESIS,
                        EXPRESSION,
                        b.zeroOrMore(COMMA, EXPRESSION),
                        RPARENTHESIS
                    )
                )
            )

            b.rule(ALIAS).define(IDENTIFIER_NAME)

            b.rule(PARTITION_BY_CLAUSE).define(PARTITION, BY, EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION))

            b.rule(WINDOWING_LIMIT).define(b.firstOf(
                    b.sequence(UNBOUNDED, b.firstOf(PRECEDING, FOLLOWING)),
                    b.sequence(CURRENT, ROW),
                    b.sequence(EXPRESSION, b.firstOf(PRECEDING, FOLLOWING))))

            b.rule(WINDOWING_CLAUSE).define(
                    b.firstOf(ROWS, RANGE_KEYWORD),
                    b.firstOf(
                            b.sequence(BETWEEN, WINDOWING_LIMIT, AND, WINDOWING_LIMIT),
                            WINDOWING_LIMIT))

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/FIRST.html
            // Oracle 26 also parses an undocumented PARTITION BY list instead of ORDER BY, but not both.
            b.rule(KEEP_CLAUSE).define(
                    KEEP, LPARENTHESIS,
                    DENSE_RANK, b.firstOf(FIRST, LAST), b.firstOf(ORDER_BY_CLAUSE, PARTITION_BY_CLAUSE),
                    RPARENTHESIS)

            b.rule(NULL_TREATMENT_CLAUSE).define(b.firstOf(IGNORE, RESPECT), NULLS)

            // The parenthesized analytic body is Oracle's window_specification: an optional existing window name,
            // PARTITION BY, then ORDER BY with an optional windowing clause (ORA-00907 for ORDER BY first,
            // ORA-30485 for a windowing clause without ORDER BY). Named windows share it.
            val windowSpecification = b.sequence(
                    LPARENTHESIS,
                    b.optional(
                            b.firstOf(
                                    PARTITION_BY_CLAUSE,
                                    b.sequence(IDENTIFIER_NAME, b.optional(PARTITION_BY_CLAUSE))
                            )
                    ),
                    b.optional(ORDER_BY_CLAUSE, b.optional(WINDOWING_CLAUSE)),
                    RPARENTHESIS
            )

            b.rule(ANALYTIC_CLAUSE).define(
                    OVER,
                    b.firstOf(
                            IDENTIFIER_NAME,
                            windowSpecification
                    ))

            // A single WINDOW keyword with a comma list (ORA-03049 for a second WINDOW, ORA-02000 after a
            // trailing comma).
            b.rule(WINDOW_CLAUSE).define(
                    WINDOW, IDENTIFIER_NAME, AS, windowSpecification,
                    b.zeroOrMore(COMMA, IDENTIFIER_NAME, AS, windowSpecification))

            b.rule(QUALIFY_CLAUSE).define(QUALIFY, EXPRESSION)

            b.rule(ON_OR_USING_EXPRESSION).define(
                    b.firstOf(
                            b.sequence(ON, EXPRESSION),
                            b.sequence(USING, LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS)))

            b.rule(OUTER_JOIN_TYPE).define(b.firstOf(FULL, LEFT, RIGHT), b.optional(OUTER))

            b.rule(QUERY_PARTITION_CLAUSE).define(
                    PARTITION, BY,
                    b.firstOf(
                            b.sequence(EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION)),
                            b.sequence(LPARENTHESIS, EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION), RPARENTHESIS)))

            // `a left join b join c on … on …`: the nested joins are consumed before
            // the `on` that belongs to this one.
            val nestedJoins = b.zeroOrMore(b.firstOf(INNER_CROSS_JOIN_CLAUSE, OUTER_JOIN_CLAUSE))

            b.rule(INNER_CROSS_JOIN_CLAUSE).define(b.firstOf(
                    b.sequence(b.optional(INNER), JOIN, DML_TABLE_EXPRESSION_CLAUSE, nestedJoins, ON_OR_USING_EXPRESSION),
                    b.sequence(
                            b.firstOf(
                                    CROSS,
                                    b.sequence(NATURAL, b.optional(INNER))),
                            JOIN, DML_TABLE_EXPRESSION_CLAUSE),
                    CROSS_OUTER_APPLY_CLAUSE
            ))

            b.rule(CROSS_OUTER_APPLY_CLAUSE).define(
                    b.firstOf(CROSS, OUTER), APPLY, DML_TABLE_EXPRESSION_CLAUSE)

            b.rule(OUTER_JOIN_CLAUSE).define(
                    b.optional(QUERY_PARTITION_CLAUSE),
                    b.firstOf(
                            b.sequence(OUTER_JOIN_TYPE, JOIN),
                            b.sequence(NATURAL, b.optional(OUTER_JOIN_TYPE), JOIN)),
                    b.sequence(DML_TABLE_EXPRESSION_CLAUSE, b.optional(QUERY_PARTITION_CLAUSE),
                            nestedJoins,
                            b.optional(ON_OR_USING_EXPRESSION)))

            b.rule(NESTED_CLAUSE).define(
                NESTED, b.optional(PATH), IDENTIFIER_NAME,
                b.optional(b.firstOf(
                    b.sequence(DOT, JSON_RELATIVE_OBJECT_ACCESS),
                    b.sequence(COMMA, JSON_BASIC_PATH_EXPRESSION)
                )),
                b.optional(JSON_TABLE_ON_ERROR_CLAUSE),
                b.optional(JSON_TABLE_ON_EMPTY_CLAUSE),
                JSON_COLUMNS_CLAUSE
            )

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
            // An item without a join type is a left outer join. Oracle wants OUTER after LEFT (ORA-02000), rejects a
            // bare JOIN and USING (ORA-00907), and takes either a comma or a join type between two items, not both.
            val joinToOneType = b.sequence(b.firstOf(b.sequence(b.optional(LEFT), OUTER), INNER), JOIN)
            b.rule(JOIN_TO_ONE_ITEM).define(
                b.optional(joinToOneType), DML_TABLE_EXPRESSION_CLAUSE, b.optional(b.next(ON), ON_OR_USING_EXPRESSION))

            b.rule(JOIN_TO_ONE_CLAUSE).define(
                JOIN, TO, ONE, LPARENTHESIS,
                JOIN_TO_ONE_ITEM,
                b.zeroOrMore(b.firstOf(
                    b.sequence(COMMA, b.nextNot(joinToOneType), JOIN_TO_ONE_ITEM),
                    b.sequence(b.next(joinToOneType), JOIN_TO_ONE_ITEM))),
                RPARENTHESIS)

            b.rule(JOIN_CLAUSE).define(
                b.firstOf(
                    b.sequence(
                        b.firstOf(
                            b.sequence(LPARENTHESIS, JOIN_CLAUSE, RPARENTHESIS),
                            DML_TABLE_EXPRESSION_CLAUSE),
                        b.firstOf(
                            b.sequence(JOIN_TO_ONE_CLAUSE, nestedJoins),
                            b.oneOrMore(b.firstOf(INNER_CROSS_JOIN_CLAUSE, OUTER_JOIN_CLAUSE)))),
                    b.sequence(LPARENTHESIS, JOIN_CLAUSE, RPARENTHESIS)
                ))

            b.rule(SELECT_COLUMN).define(EXPRESSION, b.optional(b.firstOf(
                    b.sequence(b.optional(AS), IDENTIFIER_NAME, b.nextNot(COLLECT)),
                    // Reserved in PL/SQL, not in SQL, so legal aliases; the lookahead
                    // keeps the `end` of an enclosing `case` out.
                    b.sequence(b.optional(AS), b.firstOf(BEGIN, END), b.next(b.firstOf(FROM, COMMA))),
                    // Oracle tolerates `as` with the alias left out, but only before `from`.
                    b.sequence(AS, b.next(FROM)))))

            val tableAliasStart = b.nextNot(
                    b.firstOf(
                        HIERARCHIES,
                        PARTITION,
                        CROSS,
                        USING,
                        FULL,
                        NATURAL,
                        LEFT,
                        RIGHT,
                        // `inner` and `outer` alone are legal aliases; only `inner join`,
                        // `outer join` and `outer apply` must not be taken for one.
                        b.sequence(INNER, JOIN),
                        b.sequence(OUTER, b.firstOf(JOIN, APPLY)),
                        JOIN,
                        RETURN,
                        RETURNING,
                        b.sequence(LOG, ERRORS),
                        // The bare keyword is still a legal alias
                        // (`from some_table offset`); only a complete
                        // row-limiting clause must not be taken for one.
                        OFFSET_CLAUSE,
                        EXCEPT,
                        SET,
                        MODEL,
                        // `from emp window` keeps WINDOW as an alias; Oracle 26 reads a named window only when
                        // `name AS` follows. A bare QUALIFY stays an alias, as in Oracle (`from emp qualify ...`).
                        b.sequence(WINDOW, IDENTIFIER_NAME, AS),
                        b.sequence(MATCH_RECOGNIZE, LPARENTHESIS)
                    )
                )

            val tableAlias = b.sequence(tableAliasStart, b.optional(AS), ALIAS)

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/vector_chunks.html
            // A row source only: in an expression VECTOR_CHUNKS is an ordinary identifier (ORA-00904).
            // Options appear at most once and in this order (ORA-02000). Oracle 26 rejects the
            // documented CHUNKER mode while parsing (ORA-30583), as it does any other unknown mode,
            // split, normalization or a MAX/OVERLAP that is not an integer or bind (ORA-30583..30589).
            val chunkSize = b.firstOf(INTEGER_LITERAL, HOST_AND_INDICATOR_VARIABLE)
            val normalizationMode = b.firstOf(WHITESPACE, PUNCTUATION, WIDECHAR)
            b.rule(VECTOR_CHUNKS_TABLE).define(
                VECTOR_CHUNKS, LPARENTHESIS, EXPRESSION,
                b.optional(BY, b.firstOf(
                    WORDS, CHARS, CHARACTERS,
                    b.sequence(VOCABULARY, IDENTIFIER_NAME, b.optional(DOT, IDENTIFIER_NAME)))),
                b.optional(MAX, chunkSize),
                b.optional(OVERLAP, chunkSize),
                b.optional(SPLIT, b.optional(BY), b.firstOf(
                    NONE, BLANKLINE, NEWLINE, SPACE, RECURSIVELY, SENTENCE,
                    b.sequence(CUSTOM, LPARENTHESIS, CHARACTER_LITERAL, b.zeroOrMore(COMMA, CHARACTER_LITERAL), RPARENTHESIS))),
                b.optional(LANGUAGE, IDENTIFIER_NAME, b.optional(DOT, IDENTIFIER_NAME)),
                b.optional(NORMALIZE, b.firstOf(
                    NONE, ALL,
                    b.sequence(LPARENTHESIS, normalizationMode, b.zeroOrMore(COMMA, normalizationMode), RPARENTHESIS))),
                b.optional(EXTENDED),
                RPARENTHESIS)

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
            // Oracle 26 also takes a second value, a group size, inside the parentheses. Values are unsigned
            // numbers or binds whose range is checked later (ORA-30562, ORA-30577, ORA-22053). SAMPLE and SEED
            // stay legal aliases when no parenthesis follows.
            val sampleValue = b.firstOf(NUMERIC_LITERAL, HOST_AND_INDICATOR_VARIABLE)
            b.rule(SAMPLE_CLAUSE).define(
                SAMPLE, b.optional(BLOCK), LPARENTHESIS, sampleValue, b.optional(COMMA, sampleValue), RPARENTHESIS,
                b.optional(SEED, LPARENTHESIS, sampleValue, RPARENTHESIS))

            // Oracle parses VERSIONS and AS OF items together, in either order and repeated, and rejects repeats
            // only afterwards (ORA-08187).
            val flashbackKind = pointInTimeKind(b)
            val flashbackOperand = CONCATENATION_EXPRESSION
            b.rule(FLASHBACK_QUERY_CLAUSE).define(
                b.oneOrMore(b.firstOf(
                    b.sequence(
                        VERSIONS, BETWEEN, flashbackKind,
                        b.firstOf(MINVALUE, flashbackOperand), AND, b.firstOf(MAXVALUE, flashbackOperand)),
                    b.sequence(
                        VERSIONS, PERIOD, FOR, IDENTIFIER_NAME, BETWEEN,
                        b.firstOf(MINVALUE, flashbackOperand), AND, b.firstOf(MAXVALUE, flashbackOperand)),
                    // SNAPSHOT is undocumented but parsed by Oracle 26, and only after AS OF.
                    b.sequence(AS, OF, b.firstOf(flashbackKind, SNAPSHOT), flashbackOperand),
                    b.sequence(AS, OF, PERIOD, FOR, IDENTIFIER_NAME, flashbackOperand))),
                b.nextNot(AS))

            // The diagram allows CONSTRAINT after the restriction, but Oracle 26 rejects it (ORA-00907).
            b.rule(SUBQUERY_RESTRICTION_CLAUSE).define(WITH, b.firstOf(b.sequence(READ, ONLY), b.sequence(CHECK, OPTION))).skip()

            b.rule(DML_SUBQUERY_TARGET).define(
                LPARENTHESIS, SELECT_EXPRESSION, b.optional(SUBQUERY_RESTRICTION_CLAUSE), RPARENTHESIS).skip()

            // Unlike the documented [[AS] alias], Oracle 26 rejects AS before an inline analytic view alias (ORA-03048).
            b.rule(DML_TABLE_EXPRESSION_CLAUSE).define(
                b.firstOf(
                    b.sequence(AnalyticViewGrammar.INLINE_ANALYTIC_VIEW, b.optional(tableAliasStart, b.nextNot(AS), ALIAS)),
                    b.sequence(
                        b.firstOf(
                            b.sequence(b.optional(LATERAL), LPARENTHESIS, SELECT_EXPRESSION, b.optional(SUBQUERY_RESTRICTION_CLAUSE), b.optional(
                                b.firstOf(
                                    PIVOT_CLAUSE,
                                    UNPIVOT_CLAUSE
                                )
                            ), RPARENTHESIS,
                                // `lateral (…)(+) alias`
                                b.optional(LPARENTHESIS, PLUS, RPARENTHESIS)),
                            // `from ((select …) alias)`
                            b.sequence(LPARENTHESIS, b.firstOf(JOIN_CLAUSE, DML_TABLE_EXPRESSION_CLAUSE), RPARENTHESIS),
                            // Oracle always treats `graph_table(` here as the operator (ORA-03054 for
                            // `graph_table(1)` even with such a function; ORA-40968 as a DELETE/UPDATE
                            // target), so it never falls back to a function call.
                            b.sequence(b.requireContext(ROW_SOURCE_CONTEXT), GraphTableGrammar.GRAPH_TABLE),
                            // Also parsed as an UPDATE/INSERT target and MERGE source; Oracle never falls
                            // back to a function call for an unqualified `vector_chunks(` (ORA-02000).
                            VECTOR_CHUNKS_TABLE,
                            // A table function called without `table(…)`. It comes first:
                            // `apps.pkg.fn()` matches TABLE_REFERENCE on its first two parts.
                            b.sequence(b.nextNot(b.firstOf(GRAPH_TABLE, VECTOR_CHUNKS), LPARENTHESIS), METHOD_CALL),
                            b.sequence(
                                TABLE_REFERENCE, b.nextNot(LPARENTHESIS), b.optional(PARTITION_EXTENSION_CLAUSE),
                                // The alias that follows a sample clause has no AS (ORA-03048).
                                b.optional(b.firstOf(
                                    AnalyticViewGrammar.HIERARCHIES_CLAUSE,
                                    b.sequence(b.requireContext(ROW_SOURCE_CONTEXT, RowSource.QUERY), SAMPLE_CLAUSE, b.nextNot(AS, ALIAS))))),
                            b.sequence(b.nextNot(b.firstOf(GRAPH_TABLE, VECTOR_CHUNKS), LPARENTHESIS), OBJECT_REFERENCE)
                        ),
                        b.optional(FLASHBACK_QUERY_CLAUSE),
                        b.optional(NESTED_CLAUSE),
                        b.optional(
                            b.firstOf(
                                b.sequence(
                                    // `join t st unpivot (…) stt` — the guard keeps this
                                    // alias from eating the `pivot` keyword itself.
                                    b.optional(b.nextNot(b.firstOf(PIVOT, UNPIVOT)), tableAlias),
                                    b.oneOrMore(
                                        b.firstOf(
                                            PIVOT_CLAUSE,
                                            UNPIVOT_CLAUSE
                                        )
                                    )
                                ),
                                ROW_PATTERN_CLAUSE
                            )
                        ),
                        b.optional(tableAlias, b.optional(FLASHBACK_QUERY_CLAUSE)),
                        b.optional(b.requireContext(DUALITY_VIEW_CONTEXT, true), DdlGrammar.DUALITY_VIEW_TABLE_TAGS)
                    ),
                    VALUES_EXPRESSION_CLAUSE
                )
            )

            b.rule(VALUES_EXPRESSION_CLAUSE).define(
                LPARENTHESIS,
                VALUES,
                b.oneOrMore(LPARENTHESIS, EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION), RPARENTHESIS, b.optional(COMMA)),
                RPARENTHESIS,
                b.optional(AS),
                IDENTIFIER_NAME,
                b.optional(LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS)
            )

            val fromItems = b.withContext(
                ROW_SOURCE_CONTEXT, RowSource.QUERY,
                b.firstOf(JOIN_CLAUSE, DML_TABLE_EXPRESSION_CLAUSE),
                b.optional(b.firstOf(PIVOT_CLAUSE, UNPIVOT_CLAUSE)),
                b.zeroOrMore(COMMA,
                    b.firstOf(JOIN_CLAUSE, DML_TABLE_EXPRESSION_CLAUSE),
                    b.optional(b.firstOf(PIVOT_CLAUSE, UNPIVOT_CLAUSE))))

            b.rule(FROM_CLAUSE).define(FROM, fromItems)

            b.rule(FROM_USING_CLAUSE).define(b.firstOf(FROM, USING), fromItems)

            b.rule(WHERE_CLAUSE).define(WHERE, EXPRESSION)

            b.rule(INTO_CLAUSE).define(
                    b.optional(BULK, COLLECT), INTO,
                    OBJECT_REFERENCE, b.zeroOrMore(COMMA, OBJECT_REFERENCE))

            b.rule(GROUPING_EXPRESSION_LIST).define(
                b.firstOf(
                    b.sequence(LPARENTHESIS, b.optional(EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION)), RPARENTHESIS),
                    EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION))
                )

            b.rule(ROLLUP_CUBE_CLAUSE).define(
                b.firstOf(ROLLUP, CUBE), LPARENTHESIS, GROUPING_EXPRESSION_LIST, RPARENTHESIS)

            b.rule(GROUPING_SETS_CLAUSE).define(
                GROUPING, SETS, LPARENTHESIS,
                b.firstOf(ROLLUP_CUBE_CLAUSE, GROUPING_EXPRESSION_LIST),
                b.zeroOrMore(COMMA, b.firstOf(ROLLUP_CUBE_CLAUSE, GROUPING_EXPRESSION_LIST)),
                RPARENTHESIS)

            b.rule(GROUP_BY_CLAUSE).define(
                GROUP, BY,
                b.firstOf(
                    ALL,
                    b.sequence(
                        b.firstOf(ROLLUP_CUBE_CLAUSE, GROUPING_SETS_CLAUSE, EXPRESSION),
                        b.zeroOrMore(COMMA, b.firstOf(ROLLUP_CUBE_CLAUSE, GROUPING_SETS_CLAUSE, EXPRESSION)))))

            b.rule(HAVING_CLAUSE).define(HAVING, EXPRESSION)


            b.rule(BACKED_LIST).define(
                b.firstOf(
                    b.oneOrMore(EXPRESSION, b.optional(b.optional(AS), b.firstOf(ALIAS,LITERAL)), b.optional(COMMA)),
                    b.oneOrMore(
                        LPARENTHESIS,
                        b.oneOrMore(b.firstOf(LITERAL, IDENTIFIER_NAME), b.optional(COMMA)),
                        RPARENTHESIS,
                        b.optional(AS, b.oneOrMore(b.firstOf(LITERAL, IDENTIFIER_NAME), b.optional(COMMA))),
                        b.optional(COMMA)
                    ))
            )

            val pivotForColumns = b.firstOf(
                b.sequence(LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS),
                IDENTIFIER_NAME
            )

            val pivotInValue = b.firstOf(
                b.sequence(LPARENTHESIS, EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION), RPARENTHESIS),
                EXPRESSION
            )
            val pivotInItem = b.sequence(
                pivotInValue,
                b.optional(b.optional(AS), ALIAS)
            )
            val dynamicPivotInClauseStart = b.sequence(
                IN,
                LPARENTHESIS,
                b.firstOf(SELECT_EXPRESSION, ANY)
            )

            b.rule(PIVOT_FOR_CLAUSE).define(FOR, pivotForColumns)

            b.rule(PIVOT_IN_CLAUSE).define(
                IN,
                LPARENTHESIS,
                b.firstOf(
                    b.sequence(pivotInItem, b.zeroOrMore(COMMA, pivotInItem)),
                    SELECT_EXPRESSION,
                    b.sequence(ANY, b.zeroOrMore(COMMA, ANY))),
                RPARENTHESIS
            )

            val unpivotInputColumns = b.firstOf(
                b.sequence(LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS),
                IDENTIFIER_NAME
            )
            val unpivotDescriptor = b.firstOf(
                b.sequence(LPARENTHESIS, LITERAL, b.zeroOrMore(COMMA, LITERAL), RPARENTHESIS),
                LITERAL
            )
            val unpivotInItem = b.sequence(
                unpivotInputColumns,
                b.optional(b.optional(AS), unpivotDescriptor)
            )

            b.rule(UNPIVOT_IN_CLAUSE).define(
                IN,
                LPARENTHESIS,
                b.sequence(unpivotInItem, b.zeroOrMore(COMMA, unpivotInItem)),
                RPARENTHESIS
            )

            val pivotAggregate = b.sequence(
                b.nextNot(
                    b.sequence(
                        IDENTIFIER_NAME,
                        b.zeroOrMore(DOT, IDENTIFIER_NAME),
                        LPARENTHESIS,
                        RPARENTHESIS
                    )
                ),
                CALL_EXPRESSION,
                b.optional(b.optional(AS), ALIAS)
            )

            b.rule(PIVOT_CLAUSE).define(
                b.firstOf(
                    b.sequence(
                        PIVOT,
                        XML,
                        LPARENTHESIS,
                        b.sequence(pivotAggregate, b.zeroOrMore(COMMA, pivotAggregate)),
                        PIVOT_FOR_CLAUSE,
                        b.next(dynamicPivotInClauseStart),
                        PIVOT_IN_CLAUSE,
                        RPARENTHESIS
                    ),
                    b.sequence(
                        PIVOT,
                        LPARENTHESIS,
                        b.sequence(pivotAggregate, b.zeroOrMore(COMMA, pivotAggregate)),
                        PIVOT_FOR_CLAUSE,
                        b.nextNot(dynamicPivotInClauseStart),
                        PIVOT_IN_CLAUSE,
                        RPARENTHESIS
                    )
                )
            )

            b.rule(UNPIVOT_CLAUSE).define(
                b.sequence(
                    UNPIVOT,
                    b.optional(b.firstOf(INCLUDE, EXCLUDE), NULLS),
                    LPARENTHESIS,
                    pivotForColumns,
                    PIVOT_FOR_CLAUSE,
                    UNPIVOT_IN_CLAUSE,
                    RPARENTHESIS
                )
            )

            b.rule(ORDER_BY_ITEM).define(EXPRESSION, b.optional(b.firstOf(ASC, DESC)), b.optional(NULLS, b.firstOf(FIRST, LAST)))

            b.rule(ORDER_BY_CLAUSE).define(
                    ORDER, b.optional(SIBLINGS), BY, ORDER_BY_ITEM, b.zeroOrMore(COMMA, ORDER_BY_ITEM))

            b.rule(OFFSET_CLAUSE).define(OFFSET, EXPRESSION, b.firstOf(ROW, ROWS))

            b.rule(ROW_LIMITING_PARTITION).define(
                    EXPRESSION, b.optional(b.firstOf(PARTITION, PARTITIONS), BY), EXPRESSION, COMMA)

            b.rule(FETCH_ROW_CLAUSE).define(FETCH, b.optional(b.firstOf(EXACT, APPROX, APPROXIMATE)),
                    b.firstOf(FIRST, NEXT),
                    b.firstOf(
                            b.sequence(b.oneOrMore(ROW_LIMITING_PARTITION), EXPRESSION, b.optional(PERCENT)),
                            b.optional(b.nextNot(b.firstOf(ROW, ROWS)), EXPRESSION, b.optional(PERCENT))),
                    b.firstOf(ROW, ROWS), b.firstOf(ONLY, b.sequence(WITH, TIES)))

            // The documentation omits RESCORE FACTOR, which Oracle accepts here.
            val accuracyParameter = b.sequence(
                    b.firstOf(EFSEARCH, b.sequence(NEIGHBOR, PARTITION, PROBES), b.sequence(RESCORE, FACTOR)),
                    EXPRESSION)
            b.rule(ROW_LIMITING_ACCURACY_CLAUSE).define(
                    b.optional(WITH), b.optional(TARGET), ACCURACY,
                    b.firstOf(
                            b.sequence(PARAMETERS, LPARENTHESIS, accuracyParameter,
                                    b.zeroOrMore(COMMA, accuracyParameter), RPARENTHESIS),
                            b.sequence(b.nextNot(PARAMETERS), EXPRESSION, b.optional(PERCENT))))

            b.rule(ROW_LIMITING_CLAUSE).define(
                    b.firstOf(
                            b.sequence(OFFSET_CLAUSE, b.optional(FETCH_ROW_CLAUSE)),
                            FETCH_ROW_CLAUSE),
                    b.optional(ROW_LIMITING_ACCURACY_CLAUSE))

            b.rule(FOR_UPDATE_CLAUSE).define(
                    FOR, UPDATE,
                    b.optional(OF, OBJECT_REFERENCE, b.zeroOrMore(COMMA, OBJECT_REFERENCE)),
                    b.optional(b.firstOf(NOWAIT, b.sequence(WAIT, INTEGER_LITERAL), b.sequence(SKIP, LOCKED))))

            b.rule(CONNECT_BY_CLAUSE).define(CONNECT, BY, b.optional(NOCYCLE), EXPRESSION)

            b.rule(START_WITH_CLAUSE).define(START, WITH, EXPRESSION)

            b.rule(HIERARCHICAL_QUERY_CLAUSE).define(b.firstOf(
                    b.sequence(CONNECT_BY_CLAUSE, b.optional(START_WITH_CLAUSE)),
                    b.sequence(START_WITH_CLAUSE, CONNECT_BY_CLAUSE)))

            val factoringClause = b.firstOf(AnalyticViewGrammar.SUBAV_FACTORING_CLAUSE, SUBQUERY_FACTORING_CLAUSE)

            b.rule(WITH_CLAUSE).define(
                WITH,
                b.firstOf(
                    b.sequence(
                        b.oneOrMore(b.firstOf(FUNCTION_DECLARATION, PROCEDURE_DECLARATION)),
                        b.zeroOrMore(factoringClause, b.zeroOrMore(COMMA, factoringClause))
                    ),
                    b.oneOrMore(factoringClause, b.zeroOrMore(COMMA, factoringClause))
                )
            )

            val valuesRow = b.sequence(LPARENTHESIS, EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION), RPARENTHESIS)
            b.rule(CTE_VALUES_CLAUSE).define(LPARENTHESIS, VALUES, valuesRow, b.zeroOrMore(COMMA, valuesRow), RPARENTHESIS)

            b.rule(SUBQUERY_FACTORING_CLAUSE).define(
                IDENTIFIER_NAME,
                b.optional(LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS),
                AS,
                b.firstOf(
                    b.sequence(LPARENTHESIS, SELECT_EXPRESSION, RPARENTHESIS),
                    CTE_VALUES_CLAUSE),
                b.optional(SEARCH_CLAUSE),
                b.optional(CYCLE_CLAUSE)
            )

            b.rule(SEARCH_CLAUSE).define(
                SEARCH, b.firstOf(BREADTH, DEPTH),
                FIRST, BY, ORDER_BY_ITEM, b.zeroOrMore(COMMA, ORDER_BY_ITEM),
                SET, IDENTIFIER_NAME
            )

            b.rule(CYCLE_CLAUSE).define(
                CYCLE, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME),
                SET, IDENTIFIER_NAME, TO, EXPRESSION, DEFAULT, EXPRESSION
            )

            b.rule(CELL_REFERENCE_OPTIONS).define(
                b.optional(b.firstOf(IGNORE, KEEP), NAV),
                b.optional(UNIQUE, b.firstOf(DIMENSION, b.sequence(SINGLE, REFERENCE)))
            )

            b.rule(RETURN_ROWS_CLAUSE).define(
                RETURN, b.firstOf(UPDATED, ALL), ROWS
            )

            // Oracle accepts AS before the alias, although the diagram omits it.
            b.rule(MODEL_COLUMN).define(
                EXPRESSION,
                b.optional(b.optional(AS), IDENTIFIER_NAME)
            )

            b.rule(MODEL_PARTITION_BY_CLAUSE).define(
                PARTITION, BY,
                LPARENTHESIS,
                MODEL_COLUMN, b.zeroOrMore(COMMA, MODEL_COLUMN),
                RPARENTHESIS
            )

            b.rule(MODEL_DIMENSION_BY_CLAUSE).define(
                DIMENSION, BY,
                LPARENTHESIS,
                MODEL_COLUMN, b.zeroOrMore(COMMA, MODEL_COLUMN),
                RPARENTHESIS
            )

            b.rule(MODEL_MEASURES_CLAUSE).define(
                MEASURES,
                LPARENTHESIS,
                MODEL_COLUMN, b.zeroOrMore(COMMA, MODEL_COLUMN),
                RPARENTHESIS
            )

            b.rule(MODEL_COLUMN_CLAUSES).define(
                b.optional(MODEL_PARTITION_BY_CLAUSE),
                MODEL_DIMENSION_BY_CLAUSE,
                MODEL_MEASURES_CLAUSE
            )

            b.rule(REFERENCE_MODEL_COLUMN_CLAUSES).define(
                MODEL_DIMENSION_BY_CLAUSE,
                MODEL_MEASURES_CLAUSE
            )

            b.rule(REFERENCE_MODEL).define(
                REFERENCE, IDENTIFIER_NAME,
                ON, LPARENTHESIS,
                b.withoutContext(MODEL_EXPRESSION_CONTEXT, SELECT_EXPRESSION),
                RPARENTHESIS,
                REFERENCE_MODEL_COLUMN_CLAUSES,
                CELL_REFERENCE_OPTIONS
            )

            b.rule(MAIN_MODEL).define(
                b.optional(MAIN, IDENTIFIER_NAME),
                MODEL_COLUMN_CLAUSES,
                CELL_REFERENCE_OPTIONS,
                MODEL_RULES_CLAUSE
            )

            b.rule(MODEL_CLAUSE).define(
                MODEL,
                CELL_REFERENCE_OPTIONS,
                b.optional(RETURN_ROWS_CLAUSE),
                b.zeroOrMore(REFERENCE_MODEL),
                MAIN_MODEL
            )

            b.rule(MODEL_ITERATE_CLAUSE).define(
                b.withContext(
                    MODEL_EXPRESSION_CONTEXT, true,
                    ITERATE, LPARENTHESIS, EXPRESSION, RPARENTHESIS,
                    b.optional(UNTIL, LPARENTHESIS, EXPRESSION, RPARENTHESIS)
                )
            )

            b.rule(MODEL_ORDER_BY_ITEM).define(
                CONCATENATION_EXPRESSION,
                b.optional(b.firstOf(ASC, DESC)),
                b.optional(NULLS, b.firstOf(FIRST, LAST))
            )

            b.rule(MODEL_ORDER_BY_CLAUSE).define(
                ORDER, BY,
                MODEL_ORDER_BY_ITEM,
                b.zeroOrMore(COMMA, MODEL_ORDER_BY_ITEM)
            )

            // The diagrams show literals in FOR loops, but Oracle parses expressions here and only
            // rejects non-constant values afterwards (ORA-32625, ORA-32626).
            b.rule(SINGLE_COLUMN_FOR_LOOP).define(
                FOR, IDENTIFIER_NAME,
                b.firstOf(
                    b.sequence(
                        IN, LPARENTHESIS,
                        b.firstOf(
                            // Values first: when the subquery alternative matches a leading
                            // (SELECT ...) value and then fails at the comma, EXPRESSION no
                            // longer parses that value at the same position.
                            b.sequence(EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION), b.next(RPARENTHESIS)),
                            b.withoutContext(MODEL_EXPRESSION_CONTEXT, SELECT_EXPRESSION)
                        ),
                        RPARENTHESIS
                    ),
                    b.sequence(
                        b.optional(LIKE, EXPRESSION),
                        FROM, EXPRESSION,
                        TO, EXPRESSION,
                        b.firstOf(INCREMENT, DECREMENT), EXPRESSION
                    )
                )
            )

            val modelForLoopTuple = b.sequence(
                LPARENTHESIS,
                EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION),
                RPARENTHESIS
            )

            b.rule(MULTI_COLUMN_FOR_LOOP).define(
                FOR, LPARENTHESIS,
                IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME),
                RPARENTHESIS,
                IN, LPARENTHESIS,
                b.firstOf(
                    b.withoutContext(MODEL_EXPRESSION_CONTEXT, SELECT_EXPRESSION),
                    b.sequence(
                        modelForLoopTuple,
                        b.zeroOrMore(COMMA, modelForLoopTuple)
                    )
                ),
                RPARENTHESIS
            )

            b.rule(MODEL_CELL_REFERENCE_ITEM).define(
                b.firstOf(SINGLE_COLUMN_FOR_LOOP, ANY, EXPRESSION)
            )

            b.rule(MODEL_CELL_REFERENCE_SUFFIX).define(
                // Also used by shared expressions on the right-hand side;
                // the context predicate keeps that use inside an explicit
                // MODEL expression scope.
                b.requireContext(MODEL_EXPRESSION_CONTEXT, true),
                LBRACKET,
                b.firstOf(
                    MULTI_COLUMN_FOR_LOOP,
                    b.sequence(
                        MODEL_CELL_REFERENCE_ITEM,
                        b.zeroOrMore(COMMA, MODEL_CELL_REFERENCE_ITEM)
                    )
                ),
                RBRACKET
            )

            b.rule(MODEL_CELL_REFERENCE).define(
                IDENTIFIER_NAME, MODEL_CELL_REFERENCE_SUFFIX
            )

            b.rule(CELL_ASSIGNMENT).define(MODEL_CELL_REFERENCE)

            b.rule(MODEL_RULE).define(
                b.withContext(
                    MODEL_EXPRESSION_CONTEXT, true,
                    b.optional(b.firstOf(UPDATE, b.sequence(UPSERT, b.optional(ALL)))),
                    CELL_ASSIGNMENT,
                    b.optional(MODEL_ORDER_BY_CLAUSE),
                    EQUALS,
                    EXPRESSION
                )
            )

            b.rule(MODEL_RULES_CLAUSE).define(
                b.optional(
                    RULES,
                    b.optional(b.firstOf(UPDATE, b.sequence(UPSERT, b.optional(ALL)))),
                    b.optional(b.firstOf(
                        b.sequence(AUTOMATIC, ORDER),
                        b.sequence(SEQUENTIAL, ORDER)
                    )),
                    b.optional(MODEL_ITERATE_CLAUSE)
                ),
                LPARENTHESIS,
                MODEL_RULE,
                b.zeroOrMore(COMMA, MODEL_RULE),
                RPARENTHESIS
            )

            b.rule(MODEL_PRESENT_CONDITION).define(
                // This rule is referenced by the shared comparison precedence,
                // but Oracle permits it only while parsing a MODEL expression.
                b.requireContext(MODEL_EXPRESSION_CONTEXT, true),
                CONCATENATION_EXPRESSION,
                IS, b.optional(NOT), PRESENT
            )

            b.rule(QUERY_BLOCK).define(
                b.firstOf(
                    b.sequence(
                        SELECT, b.optional(b.firstOf(ALL, DISTINCT, UNIQUE)), SELECT_COLUMN, b.zeroOrMore(COMMA, SELECT_COLUMN),
                        b.optional(INTO_CLAUSE),
                        b.optional(FROM_CLAUSE),
                        b.optional(
                            WHERE_CLAUSE,
                            b.optional(b.requireContext(DUALITY_VIEW_CONTEXT, true), SUBQUERY_RESTRICTION_CLAUSE)),
                        b.optional(HIERARCHICAL_QUERY_CLAUSE),
                        b.optional(b.firstOf(
                            b.sequence(GROUP_BY_CLAUSE, b.optional(HAVING_CLAUSE)),
                            b.sequence(HAVING_CLAUSE, b.optional(GROUP_BY_CLAUSE)))),
                        b.optional(HAVING_CLAUSE),
                        b.optional(HIERARCHICAL_QUERY_CLAUSE),
                        // MODEL excludes both WINDOW and QUALIFY (ORA-03049/ORA-03035), and nothing but ORDER BY
                        // and row limiting may follow them (ORA-03048 for HAVING or CONNECT BY).
                        b.optional(b.firstOf(
                            MODEL_CLAUSE,
                            b.sequence(b.optional(WINDOW_CLAUSE), b.optional(QUALIFY_CLAUSE))))),
                    b.sequence(LPARENTHESIS, SELECT_EXPRESSION, RPARENTHESIS)))

            b.rule(SELECT_EXPRESSION).define(
                b.optional(WITH_CLAUSE),
                QUERY_BLOCK,
                b.zeroOrMore(b.firstOf(MINUS_KEYWORD, INTERSECT, UNION, EXCEPT), b.optional(ALL), QUERY_BLOCK),
                b.optional(b.firstOf(
                    b.sequence(ORDER_BY_CLAUSE, b.optional(ROW_LIMITING_CLAUSE), b.optional(FOR_UPDATE_CLAUSE)),
                    b.sequence(ROW_LIMITING_CLAUSE, b.optional(FOR_UPDATE_CLAUSE)),
                    b.sequence(FOR_UPDATE_CLAUSE, b.optional(ORDER_BY_CLAUSE)))))
        }

        private fun createDeleteExpression(b: PlSqlGrammarBuilder) {
            b.rule(RETURNING_INTO_CLAUSE).define(
                    b.firstOf(RETURNING, RETURN),
                    b.optional(EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION)),
                    INTO_CLAUSE)

            b.rule(DELETE_EXPRESSION).define(
                    DELETE, b.optional(FROM),
                    DML_TABLE_EXPRESSION_CLAUSE,
                    b.optional(FROM_USING_CLAUSE),
                    b.optional(b.firstOf(
                            b.sequence(WHERE, CURRENT, OF, IDENTIFIER_NAME),
                            WHERE_CLAUSE)),
                    b.optional(b.withContext(RETURNING_VALUE_CONTEXT, true, RETURNING_INTO_CLAUSE)),
                    b.optional(ERROR_LOGGING_CLAUSE))
        }

        private fun createUpdateExpression(b: PlSqlGrammarBuilder) {
            // `begin` is reserved in PL/SQL but not in SQL, so it is a legal column name.
            b.rule(UPDATE_COLUMN).define(b.firstOf(OBJECT_REFERENCE, BEGIN), EQUALS, b.firstOf(EXPRESSION, DEFAULT))

            b.rule(UPDATE_EXPRESSION).define(
                    UPDATE, DML_TABLE_EXPRESSION_CLAUSE, SET, UPDATE_COLUMN, b.zeroOrMore(COMMA, UPDATE_COLUMN),
                    b.optional(FROM_USING_CLAUSE),
                    b.optional(b.firstOf(
                            b.sequence(WHERE, CURRENT, OF, IDENTIFIER_NAME),
                            WHERE_CLAUSE)),
                    b.optional(b.withContext(RETURNING_VALUE_CONTEXT, true, RETURNING_INTO_CLAUSE)),
                    b.optional(ERROR_LOGGING_CLAUSE))
        }

        private fun createInsertExpression(b: PlSqlGrammarBuilder) {
            b.rule(INSERT_COLUMNS).define(LPARENTHESIS, MEMBER_EXPRESSION, b.zeroOrMore(COMMA, MEMBER_EXPRESSION), RPARENTHESIS)

            b.rule(INSERT_EXPRESSION).define(INSERT, b.firstOf(SINGLE_TABLE_INSERT, MULTI_TABLE_INSERT))

            val valuesRow = b.sequence(
                LPARENTHESIS, b.firstOf(EXPRESSION, DEFAULT), b.zeroOrMore(b.sequence(COMMA, b.firstOf(EXPRESSION, DEFAULT))),
                RPARENTHESIS)

            // Only a single-table insert takes further VALUES rows after the first (multi-table inserts fail with
            // ORA-00928), so they follow VALUES_CLAUSE here instead of widening the shared rule.
            // Oracle 26 rejects RETURNING after several VALUES or SET rows (ORA-63809/ORA-63853), but only with
            // dedicated messages, so it is not tracked. BY NAME/POSITION only modify a subquery (ORA-63878 before
            // VALUES), and a subquery takes no RETURNING clause (ORA-03049).
            b.rule(SINGLE_TABLE_INSERT).define(
                INSERT_INTO_CLAUSE,
                b.firstOf(
                    b.sequence(
                        b.firstOf(b.sequence(VALUES_CLAUSE, b.zeroOrMore(COMMA, valuesRow)), INSERT_SET_CLAUSE),
                        b.optional(b.withContext(RETURNING_VALUE_CONTEXT, true, RETURNING_INTO_CLAUSE))),
                    b.sequence(b.optional(BY, b.firstOf(NAME, POSITION)), SELECT_EXPRESSION)),
                b.optional(ERROR_LOGGING_CLAUSE))

            // SET always starts the SET clause: Oracle 26 never reads it as a table alias here (ORA-01747 for
            // `INTO t set VALUES`).
            b.rule(INSERT_INTO_CLAUSE).define(INTO,
                b.firstOf(DML_SUBQUERY_TARGET, b.firstOf(
                    TABLE_EXPRESSION, THE_EXPRESSION, TABLE_REFERENCE)),
                b.optional(PARTITION_EXTENSION_CLAUSE),
                b.optional(b.nextNot(SET), IDENTIFIER_NAME), b.optional(INSERT_COLUMNS))

            // Either one bare assignment list or one or more parenthesized rows; mixing them fails (ORA-63855), as
            // does a missing comma between rows (ORA-03048). Assignments are the UPDATE ones, DEFAULT included.
            val insertSetRow = b.sequence(LPARENTHESIS, UPDATE_COLUMN, b.zeroOrMore(COMMA, UPDATE_COLUMN), RPARENTHESIS)
            b.rule(INSERT_SET_CLAUSE).define(
                SET,
                b.firstOf(
                    b.sequence(insertSetRow, b.zeroOrMore(COMMA, insertSetRow)),
                    b.sequence(UPDATE_COLUMN, b.zeroOrMore(COMMA, UPDATE_COLUMN))))

            b.rule(VALUES_CLAUSE).define(VALUES, b.firstOf(valuesRow, EXPRESSION))

            b.rule(MULTI_TABLE_INSERT).define(
                b.firstOf(
                    b.sequence(ALL, b.oneOrMore(b.sequence(INSERT_INTO_CLAUSE, b.optional(VALUES_CLAUSE), b.optional(ERROR_LOGGING_CLAUSE)))),
                    CONDITIONAL_INSERT_CLAUSE),
                SELECT_EXPRESSION)

            b.rule(CONDITIONAL_INSERT_CLAUSE).define(
                b.optional(b.firstOf(ALL, FIRST)),
                WHEN, EXPRESSION, THEN, INSERT_INTO_CLAUSE,
                b.optional(VALUES_CLAUSE),
                b.optional(ERROR_LOGGING_CLAUSE),
                b.zeroOrMore(INSERT_INTO_CLAUSE, b.optional(VALUES_CLAUSE), b.optional(ERROR_LOGGING_CLAUSE)),
                b.zeroOrMore(WHEN, EXPRESSION, THEN, INSERT_INTO_CLAUSE,
                    b.optional(VALUES_CLAUSE),
                    b.optional(ERROR_LOGGING_CLAUSE),
                    b.zeroOrMore(INSERT_INTO_CLAUSE, b.optional(VALUES_CLAUSE), b.optional(ERROR_LOGGING_CLAUSE))),
                b.optional(ELSE, INSERT_INTO_CLAUSE,
                    b.optional(VALUES_CLAUSE),
                    b.optional(ERROR_LOGGING_CLAUSE),
                    b.zeroOrMore(INSERT_INTO_CLAUSE, b.optional(VALUES_CLAUSE), b.optional(ERROR_LOGGING_CLAUSE))))

        }

        private fun createMergeExpression(b: PlSqlGrammarBuilder) {

            b.rule(MERGE_UPDATE_CLAUSE).define(WHEN, MATCHED, THEN, UPDATE, SET, UPDATE_COLUMN, b.zeroOrMore(COMMA, UPDATE_COLUMN),
                    b.optional(WHERE_CLAUSE), b.optional(DELETE, WHERE_CLAUSE))

            b.rule(MERGE_INSERT_CLAUSE).define(WHEN, NOT, MATCHED, THEN, INSERT,
                    b.optional(LPARENTHESIS, OBJECT_REFERENCE, b.zeroOrMore(COMMA, OBJECT_REFERENCE), RPARENTHESIS),
                    VALUES, b.firstOf(
                    b.sequence(LPARENTHESIS, b.firstOf(EXPRESSION, DEFAULT), b.zeroOrMore(COMMA, b.firstOf(EXPRESSION, DEFAULT)), RPARENTHESIS),
                    EXPRESSION),
                    b.optional(WHERE_CLAUSE))

            b.rule(ERROR_LOGGING_CLAUSE).define(
                    LOG, ERRORS,
                    b.optional(INTO, TABLE_REFERENCE),
                    b.optional(LPARENTHESIS, EXPRESSION, RPARENTHESIS),
                    b.optional(REJECT, LIMIT, b.firstOf(EXPRESSION, UNLIMITED)))

            //https://docs.oracle.com/cd/E11882_01/server.112/e41084/statements_9016.htm#SQLRF01606
            val mergeBody = b.sequence(
                    ON, LPARENTHESIS, BOOLEAN_EXPRESSION, RPARENTHESIS,
                    b.firstOf(
                            b.sequence(MERGE_UPDATE_CLAUSE, b.optional(MERGE_INSERT_CLAUSE), b.optional(ERROR_LOGGING_CLAUSE)),
                            b.sequence(MERGE_INSERT_CLAUSE, b.optional(MERGE_UPDATE_CLAUSE), b.optional(ERROR_LOGGING_CLAUSE))))

            b.rule(MERGE_EXPRESSION).define(
                    MERGE, INTO,
                    b.firstOf(
                            b.sequence(
                                    b.firstOf(
                                            DML_SUBQUERY_TARGET,
                                            // Undocumented, but Oracle 26ai parses and executes MERGE INTO GRAPH_TABLE
                                            // (both branches change the vertex table); it rejects AS and PARTITION here.
                                            GraphTableGrammar.GRAPH_TABLE,
                                            b.sequence(TABLE_REFERENCE, b.optional(PARTITION_EXTENSION_CLAUSE))),
                                    b.optional(b.nextNot(USING), IDENTIFIER_NAME),
                                    USING, b.withContext(ROW_SOURCE_CONTEXT, RowSource.MERGE, DML_TABLE_EXPRESSION_CLAUSE),
                                    mergeBody),
                            b.sequence(
                                    TABLE_REFERENCE, b.optional(PARTITION_EXTENSION_CLAUSE),
                                    b.optional(b.nextNot(b.firstOf(USING, ON)), IDENTIFIER_NAME),
                                    mergeBody)))
        }
    }

}
