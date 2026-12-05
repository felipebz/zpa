//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api

import com.felipebz.flr.api.GenericTokenType.EOF
import com.felipebz.flr.api.GenericTokenType.IDENTIFIER
import com.felipebz.flr.grammar.GrammarRuleKey
import com.felipebz.flr.grammar.LexerfulGrammarBuilder
import com.felipebz.zpa.api.DclGrammar.DCL_COMMAND
import com.felipebz.zpa.api.DdlGrammar.*
import com.felipebz.zpa.api.DmlGrammar.*
import com.felipebz.zpa.api.PlSqlKeyword.*
import com.felipebz.zpa.api.PlSqlPunctuator.*
import com.felipebz.zpa.api.PlSqlTokenType.*
import com.felipebz.zpa.api.RowPatternGrammar.ROW_PATTERN_INVALID_AGGREGATE_FUNCTION
import com.felipebz.zpa.api.RowPatternGrammar.ROW_PATTERN_RECOGNITION_FUNCTION
import com.felipebz.zpa.api.SessionControlGrammar.SESSION_CONTROL_COMMAND
import com.felipebz.zpa.api.SqlPlusGrammar.SQLPLUS_COMMAND
import com.felipebz.zpa.api.TclGrammar.*
import com.felipebz.zpa.grammar.ExecuteBufferExpression
import com.felipebz.zpa.grammar.JsonArrayStepAdmissionExpression
import com.felipebz.zpa.squid.PlSqlConfiguration
import com.felipebz.zpa.sslr.PlSqlGrammarBuilder

public enum class PlSqlGrammar : GrammarRuleKey {

    // Data types
    DATATYPE,
    DATATYPE_LENGTH,
    CHARACTER_SET_CLAUSE,
    NUMERIC_PRECISION,
    NUMERIC_SCALE,
    NUMERIC_DATATYPE_CONSTRAINT,
    NUMERIC_DATATYPE,
    LOB_DATATYPE,
    CHARACTER_DATATYPE_CONSTRAINT,
    CHARACTER_DATAYPE,
    BOOLEAN_DATATYPE,
    DATE_DATATYPE,
    CUSTOM_SUBTYPE,
    ANCHORED_DATATYPE,
    CUSTOM_DATATYPE,
    REF_DATATYPE,
    JSON_DATATYPE,
    JSON_VALIDATE_CLAUSE,
    DATATYPE_NULL_CONSTRAINT,

    // Literals
    LITERAL,
    BOOLEAN_LITERAL,
    NULL_LITERAL,
    NUMERIC_LITERAL,
    FLOATING_POINT_LITERAL,
    CHARACTER_LITERAL,
    INTERVAL_YEAR_TO_MONTH_LITERAL,
    INTERVAL_DAY_TO_SECOND_LITERAL,
    INTERVAL_LITERAL,
    INQUIRY_DIRECTIVE,

    // Operators
    CONCATENATION_OPERATOR,
    EQUALS_OPERATOR,
    NOTEQUALS_STANDARD_OPERATOR,
    NOTEQUALS_NONSTANDARD_OPERATOR,
    NOTEQUALS_OPERATOR,
    LESSTHAN_OPERATOR,
    LESSTHANOREQUALS_OPERATOR,
    GREATERTHAN_OPERATOR,
    GREATERTHANOREQUALS_OPERATOR,

    // Expressions
    EXPRESSION,
    AND_EXPRESSION,
    OR_EXPRESSION,
    NOT_EXPRESSION,
    BOOLEAN_EXPRESSION,
    PRIMARY_EXPRESSION,
    BRACKED_EXPRESSION,
    INTERVAL_QUALIFIER,
    SQL_MACRO_CLAUSE,
    PARALLEL_ENABLE_CLAUSE,
    STREAMING_CLAUSE,
    ACCESSIBLE_BY_CLAUSE,
    MULTIPLE_VALUE_EXPRESSION,
    MEMBER_EXPRESSION,
    OUTER_JOIN_PLUS_SIGN,
    OBJECT_REFERENCE,
    POSTFIX_EXPRESSION,
    IN_EXPRESSION,
    EXISTS_EXPRESSION,
    UNARY_EXPRESSION,
    PARENTHESIS_ADMISSION,
    COLLATE_EXPRESSION,
    SUFFIXED_UNARY_EXPRESSION,
    RETURNING_VALUE_EXPRESSION,
    MULTIPLICATIVE_EXPRESSION,
    ADDITIVE_EXPRESSION,
    CONCATENATION_EXPRESSION,
    VECTOR_DISTANCE_EXPRESSION,
    VECTOR_DISTANCE_OPERATOR,
    VECTOR_DATATYPE,
    COMPARISON_EXPRESSION,
    EXPONENTIATION_EXPRESSION,
    ARGUMENT,
    ARGUMENTS,
    METHOD_CALL,
    SEQUENCE_ITERATOR_CHOICE,
    POSITIONAL_CHOICE_OPTION,
    POSITIONAL_CHOICE_LIST,
    NAMED_CHOICE_LIST,
    INDEXED_CHOICE_LIST,
    BASIC_ITERATOR_CHOICE,
    INDEX_ITERATOR_CHOICE,
    EXPLICIT_CHOICE_OPTION,
    EXPLICIT_CHOICE_LIST,
    QUALIFIED_EXPRESSION,
    CALL_EXPRESSION,
    AGGREGATE_ALL_EXPRESSION,
    CASE_EXPRESSION,
    AT_TIME_ZONE_EXPRESSION,
    VARIABLE_NAME,
    NEW_OBJECT_EXPRESSION,
    MULTISET_EXPRESSION,

    // Statements
    LABEL,
    LABELS,
    WRAPPED_SOURCE_CLAUSE,
    STATEMENTS_SECTION,
    BLOCK_STATEMENT,
    NULL_STATEMENT,
    ASSIGNMENT_STATEMENT,
    ELSIF_CLAUSE,
    ELSE_CLAUSE,
    IF_STATEMENT,
    LOOP_STATEMENT,
    EXIT_STATEMENT,
    CONTINUE_STATEMENT,
    GOTO_STATEMENT,
    ITERATOR,
    ITERAND_DECLARATION,
    ITERATION_CTL_SEQ,
    QUAL_ITERATION_CTL,
    PRED_CLAUSE_SEQ,
    ITERATION_CONTROL,
    STEPPED_CONTROL,
    SINGLE_EXPRESSION_CONTROL,
    VALUES_OF_CONTROL,
    INDICES_OF_CONTROL,
    PAIRS_OF_CONTROL,
    DYNAMIC_SQL,
    FOR_STATEMENT,
    WHILE_STATEMENT,
    RETURN_STATEMENT,
    COMMIT_STATEMENT,
    ROLLBACK_STATEMENT,
    SAVEPOINT_STATEMENT,
    RAISE_STATEMENT,
    SELECT_STATEMENT,
    INSERT_STATEMENT,
    UPDATE_STATEMENT,
    DELETE_STATEMENT,
    CALL_STATEMENT,
    UNNAMED_ACTUAL_PAMETER,
    EXECUTE_IMMEDIATE_STATEMENT,
    OPEN_STATEMENT,
    OPEN_FOR_STATEMENT,
    FETCH_STATEMENT,
    CLOSE_STATEMENT,
    PIPE_ROW_STATEMENT,
    CASE_STATEMENT,
    STATEMENT,
    STATEMENTS,
    FORALL_STATEMENT,
    SET_TRANSACTION_STATEMENT,
    LOCK_TABLE_STATEMENT,
    MERGE_STATEMENT,
    INLINE_PRAGMA_STATEMENT,

    // Declarations
    DEFAULT_VALUE_ASSIGNMENT,
    VARIABLE_DECLARATION,
    EXCEPTION_DECLARATION,
    PARAMETER_DECLARATIONS,
    PARAMETER_DECLARATION,
    CURSOR_PARAMETER_DECLARATIONS,
    CURSOR_PARAMETER_DECLARATION,
    CURSOR_DECLARATION,
    RECORD_FIELD_DECLARATION,
    RECORD_DECLARATION,
    NESTED_TABLE_DEFINITION,
    TABLE_OF_DECLARATION,
    VARRAY_TYPE_DEFINITION,
    VARRAY_DECLARATION,
    REF_CURSOR_DECLARATION,
    AUTONOMOUS_TRANSACTION_PRAGMA,
    EXCEPTION_INIT_PRAGMA,
    SERIALLY_REUSABLE_PRAGMA,
    INTERFACE_PRAGMA,
    RESTRICT_REFERENCES_PRAGMA,
    UDF_PRAGMA,
    DEPRECATE_PRAGMA,
    SUPPRESSES_WARNING_6009_PRAGMA,
    COVERAGE_PRAGMA,
    PRAGMA_DECLARATION,
    HOST_AND_INDICATOR_VARIABLE,
    JAVA_DECLARATION,
    C_DECLARATION,
    EXTERNAL_PARAMETER_PROPERTY,
    EXTERNAL_PARAMETER,
    CALL_SPECIFICATION,
    MLE_DECLARATION,

    DECLARE_SECTION,
    EXCEPTION_HANDLERS,
    EXCEPTION_HANDLER,
    IDENTIFIER_NAME,
    NON_RESERVED_KEYWORD,
    EXECUTE_PLSQL_BUFFER,

    // Triggers
    SIMPLE_DML_TRIGGER,
    INSTEAD_OF_DML_TRIGGER,
    COMPOUND_DML_TRIGGER,
    SYSTEM_TRIGGER,
    DML_EVENT_CLAUSE,
    REFERENCING_CLAUSE,
    TRIGGER_CALL_BODY,
    TRIGGER_EDITION_CLAUSE,
    TRIGGER_ORDERING_CLAUSE,
    COMPOUND_TRIGGER_BLOCK,
    TIMING_POINT_SECTION,
    TIMING_POINT,
    TPS_BODY,
    DDL_EVENT,
    DATABASE_EVENT,

    // Program units
    COMPILATION_UNIT,
    UNIT_NAME,
    ANONYMOUS_BLOCK,
    PROCEDURE_DECLARATION,
    FUNCTION_DECLARATION,
    CREATE_PROCEDURE,
    CREATE_FUNCTION,
    CREATE_PACKAGE,
    CREATE_PACKAGE_BODY,
    VIEW_RESTRICTION_CLAUSE,
    CREATE_MATERIALIZED_VIEW,
    ALTER_MATERIALIZED_VIEW,
    CREATE_MATERIALIZED_VIEW_LOG,
    ALTER_MATERIALIZED_VIEW_LOG,
    MATERIALIZED_VIEW_LOG_ATTRIBUTE,
    MATERIALIZED_VIEW_LOG_WITH_CLAUSE,
    MATERIALIZED_VIEW_LOG_PURGE_CLAUSE,
    MATERIALIZED_VIEW_LOG_REFRESH_CLAUSE,
    MATERIALIZED_VIEW_ATTRIBUTE,
    MATERIALIZED_VIEW_COLUMN_DEFINITION,
    MATERIALIZED_VIEW_ENCRYPTION_SPEC,
    MATERIALIZED_VIEW_SCOPED_REF_CONSTRAINT,
    MATERIALIZED_VIEW_REFRESH,
    MATERIALIZED_VIEW_EVALUATION_EDITION_CLAUSE,
    MATERIALIZED_VIEW_QUERY_REWRITE_CLAUSE,
    MATERIALIZED_VIEW_UNUSABLE_EDITIONS_CLAUSE,
    CREATE_VIEW,
    VIEW_COLUMN_DEFINITION,
    OBJECT_VIEW_CLAUSE,
    XMLTYPE_VIEW_CLAUSE,
    XMLSCHEMA_SPEC,
    TYPE_ATTRIBUTE,
    INHERITANCE_CLAUSE,
    TYPE_SUBPROGRAM,
    TYPE_CONSTRUCTOR,
    MAP_ORDER_FUNCTION,
    TYPE_ELEMENT_SPEC,
    PERSISTABLE_CLAUSE,
    OBJECT_TYPE_DEFINITION,
    CREATE_TRIGGER,
    CREATE_TYPE,
    CREATE_TYPE_BODY,
    ALTER_TYPE,

    // Top-level components
    VALID_INPUT,
    RECOVERY,
    FILE_INPUT;

    public companion object {
        public fun create(conf: PlSqlConfiguration): PlSqlGrammarBuilder {
            val b = PlSqlGrammarBuilder(LexerfulGrammarBuilder.create())

            val keywords = PlSqlKeyword.nonReservedKeywords
            val rest = keywords.subList(2, keywords.size).toTypedArray()
            b.rule(NON_RESERVED_KEYWORD).define(b.isOneOfThem(keywords[0], keywords[1], *rest))

            val reservedKeywords = PlSqlKeyword.entries.filter { it.isReserved }
            b.rule(IDENTIFIER_NAME).define(b.firstOf(
                    IDENTIFIER,
                    NON_RESERVED_KEYWORD,
                    b.sequence(b.requireContext(BIND_NAME_CONTEXT, true),
                            b.isOneOfThem(reservedKeywords[0], reservedKeywords[1], *reservedKeywords.drop(2).toTypedArray()))))

            b.rule(VALID_INPUT).define(b.firstOf(
                    COMPILATION_UNIT,
                    DCL_COMMAND,
                    DDL_COMMAND,
                    b.withContext(TOP_LEVEL_SQL_CONTEXT, true, DML_COMMAND),
                    TCL_COMMAND,
                    SQLPLUS_COMMAND,
                    SESSION_CONTROL_COMMAND,
                    EXECUTE_PLSQL_BUFFER)).skip()

            if (conf.isErrorRecoveryEnabled) {
                b.rule(RECOVERY).define(b.oneOrMore(
                        b.nextNot(b.firstOf(VALID_INPUT, EOF)),
                        b.anyToken()))

                b.rule(FILE_INPUT).define(b.zeroOrMore(b.firstOf(
                        VALID_INPUT,
                        RECOVERY)), EOF)
            } else {
                b.rule(RECOVERY).define(b.nothing())
                b.rule(FILE_INPUT).define(b.zeroOrMore(VALID_INPUT), EOF)
            }

            createLiterals(b)
            createOperators(b)
            createDatatypes(b)
            createStatements(b)
            createExpressions(b)
            createDeclarations(b)
            createTrigger(b)
            createProgramUnits(b)
            DdlGrammar.buildOn(b)
            DmlGrammar.buildOn(b)
            RowPatternGrammar.buildOn(b)
            GraphTableGrammar.buildOn(b)
            AnalyticViewGrammar.buildOn(b)
            DclGrammar.buildOn(b)
            TclGrammar.buildOn(b)
            SqlPlusGrammar.buildOn(b)
            SessionControlGrammar.buildOn(b)
            SingleRowSqlFunctionsGrammar.buildOn(b)
            AggregateSqlFunctionsGrammar.buildOn(b)
            ConditionsGrammar.buildOn(b)

            b.setRootRule(FILE_INPUT)
            b.buildWithMemoizationOfMatchesForAllRules()

            return b
        }

        private fun createLiterals(b: PlSqlGrammarBuilder) {
            b.rule(INTERVAL_YEAR_TO_MONTH_LITERAL).define(
                    INTERVAL, CHARACTER_LITERAL,
                    b.firstOf(YEAR, MONTH), b.optional(LPARENTHESIS, INTEGER_LITERAL, RPARENTHESIS),
                    b.optional(TO, b.firstOf(YEAR, MONTH)))

            b.rule(INTERVAL_DAY_TO_SECOND_LITERAL).define(
                    INTERVAL, CHARACTER_LITERAL,
                    b.firstOf(
                            b.sequence(b.firstOf(DAY, HOUR, MINUTE), b.optional(LPARENTHESIS, INTEGER_LITERAL, RPARENTHESIS)),
                            b.sequence(SECOND, b.optional(LPARENTHESIS, INTEGER_LITERAL, b.optional(COMMA, INTEGER_LITERAL), RPARENTHESIS))
                    ),
                    b.optional(TO,
                            b.firstOf(
                                    DAY,
                                    HOUR,
                                    MINUTE,
                                    b.sequence(SECOND, b.optional(LPARENTHESIS, INTEGER_LITERAL, RPARENTHESIS))
                            )))

            b.rule(NULL_LITERAL).define(NULL)
            b.rule(BOOLEAN_LITERAL).define(b.firstOf(TRUE, FALSE))
            b.rule(NUMERIC_LITERAL).define(b.firstOf(INTEGER_LITERAL, NUMBER_LITERAL))
            b.rule(FLOATING_POINT_LITERAL).define(b.firstOf(BINARY_DOUBLE_INFINITY, BINARY_DOUBLE_NAN, BINARY_FLOAT_INFINITY, BINARY_FLOAT_NAN))
            b.rule(CHARACTER_LITERAL).define(STRING_LITERAL)
            b.rule(INTERVAL_LITERAL).define(b.firstOf(INTERVAL_YEAR_TO_MONTH_LITERAL, INTERVAL_DAY_TO_SECOND_LITERAL))
            b.rule(INQUIRY_DIRECTIVE).define(DOUBLEDOLLAR, IDENTIFIER_NAME)

            b.rule(LITERAL).define(
                b.tokenTypeDispatch(
                    NULL to NULL_LITERAL,
                    TRUE to BOOLEAN_LITERAL,
                    FALSE to BOOLEAN_LITERAL,
                    INTEGER_LITERAL to NUMERIC_LITERAL,
                    NUMBER_LITERAL to NUMERIC_LITERAL,
                    BINARY_DOUBLE_INFINITY to FLOATING_POINT_LITERAL,
                    BINARY_DOUBLE_NAN to FLOATING_POINT_LITERAL,
                    BINARY_FLOAT_INFINITY to FLOATING_POINT_LITERAL,
                    BINARY_FLOAT_NAN to FLOATING_POINT_LITERAL,
                    STRING_LITERAL to CHARACTER_LITERAL,
                    DATE_LITERAL to DATE_LITERAL,
                    TIMESTAMP_LITERAL to TIMESTAMP_LITERAL,
                    TIME_LITERAL to TIME_LITERAL,
                    INTERVAL to INTERVAL_LITERAL,
                    DOUBLEDOLLAR to INQUIRY_DIRECTIVE
                )
            )
        }

        private fun createOperators(b: PlSqlGrammarBuilder) {
            b.rule(CONCATENATION_OPERATOR).define(SINGLE_PIPE, SINGLE_PIPE)

            b.rule(EQUALS_OPERATOR).define(EQUALS)

            b.rule(NOTEQUALS_STANDARD_OPERATOR).define(LESSTHAN, GREATERTHAN)

            b.rule(NOTEQUALS_NONSTANDARD_OPERATOR).define(b.firstOf(EXCLAMATION, CARET, TILDE), EQUALS)

            b.rule(NOTEQUALS_OPERATOR).define(b.firstOf(NOTEQUALS_STANDARD_OPERATOR, NOTEQUALS_NONSTANDARD_OPERATOR))

            b.rule(LESSTHAN_OPERATOR).define(LESSTHAN)

            b.rule(LESSTHANOREQUALS_OPERATOR).define(LESSTHAN, EQUALS)

            b.rule(GREATERTHAN_OPERATOR).define(GREATERTHAN)

            b.rule(GREATERTHANOREQUALS_OPERATOR).define(GREATERTHAN, EQUALS)
        }

        // Dimension count, element format and storage format all accept `*`, an integer or a bare name;
        // Oracle validates the values after parsing (ORA-51801, ORA-51802, ORA-51813).
        internal fun vectorSpecificationArgument(b: PlSqlGrammarBuilder): Any =
            b.firstOf(MULTIPLICATION, PlSqlTokenType.INTEGER_LITERAL, IDENTIFIER_NAME)

        private fun createDatatypes(b: PlSqlGrammarBuilder) {
            b.rule(DATATYPE_LENGTH).define(b.firstOf(EXPRESSION, INQUIRY_DIRECTIVE)).skip()

            b.rule(NUMERIC_PRECISION).define(b.firstOf(MULTIPLICATION, DATATYPE_LENGTH))

            b.rule(NUMERIC_SCALE).define(DATATYPE_LENGTH)

            b.rule(NUMERIC_DATATYPE_CONSTRAINT).define(
                LPARENTHESIS, NUMERIC_PRECISION, b.optional(COMMA, NUMERIC_SCALE), RPARENTHESIS
            )

            b.rule(NUMERIC_DATATYPE).define(
                    b.firstOf(
                            BINARY_DOUBLE,
                            BINARY_FLOAT,
                            BINARY_INTEGER,
                            DEC,
                            DECIMAL,
                            b.sequence(DOUBLE, PRECISION),
                            FLOAT,
                            INT,
                            INTEGER,
                            NATURAL,
                            NATURALN,
                            NUMBER,
                            NUMERIC,
                            PLS_INTEGER,
                            POSITIVE,
                            POSITIVEN,
                            REAL,
                            SIGNTYPE,
                            SMALLINT),
                    b.optional(NUMERIC_DATATYPE_CONSTRAINT))

            b.rule(CHARACTER_SET_CLAUSE).define(CHARACTER, SET, b.firstOf(ANY_CS, b.sequence(IDENTIFIER_NAME, MOD, CHARSET)))

            b.rule(LOB_DATATYPE).define(b.firstOf(BFILE, BLOB, CLOB, NCLOB), b.optional(CHARACTER_SET_CLAUSE))

            b.rule(CHARACTER_DATATYPE_CONSTRAINT).define(
                b.firstOf(
                    b.sequence(LPARENTHESIS, DATATYPE_LENGTH, b.optional(b.firstOf(BYTE, CHAR)), RPARENTHESIS, b.optional(CHARACTER_SET_CLAUSE)),
                    CHARACTER_SET_CLAUSE))

            b.rule(CHARACTER_DATAYPE).define(
                    b.firstOf(
                            CHAR,
                            CHARACTER,
                            b.sequence(LONG, b.optional(RAW)),
                            NCHAR,
                            NVARCHAR2,
                            RAW,
                            ROWID,
                            STRING,
                            UROWID,
                            VARCHAR,
                            VARCHAR2),
                b.optional(CHARACTER_DATATYPE_CONSTRAINT))

            b.rule(BOOLEAN_DATATYPE).define(BOOLEAN)

            b.rule(DATE_DATATYPE).define(b.firstOf(
                    DATE,
                    b.sequence(TIMESTAMP, b.optional(LPARENTHESIS, DATATYPE_LENGTH, RPARENTHESIS), b.optional(WITH, b.optional(LOCAL), TIME, ZONE)),
                    b.sequence(INTERVAL, YEAR, b.optional(LPARENTHESIS, DATATYPE_LENGTH, RPARENTHESIS), TO, MONTH),
                    b.sequence(INTERVAL, DAY, b.optional(LPARENTHESIS, DATATYPE_LENGTH, RPARENTHESIS),
                            TO, SECOND, b.optional(LPARENTHESIS, DATATYPE_LENGTH, RPARENTHESIS))))

            b.rule(ANCHORED_DATATYPE).define(MEMBER_EXPRESSION, MOD, b.firstOf(TYPE, ROWTYPE))

            b.rule(CUSTOM_DATATYPE).define(
                MEMBER_EXPRESSION,
                b.optional(b.firstOf(NUMERIC_DATATYPE_CONSTRAINT, CHARACTER_DATATYPE_CONSTRAINT)))

            b.rule(REF_DATATYPE).define(REF, MEMBER_EXPRESSION)

            // Oracle 26 JSON_type_specification. Keep this separate from IS JSON:
            // datatype modifiers include typed arrays and LIMIT, but not VALUE or condition options.
            // https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/Data-Types.html
            val jsonScalarType = b.firstOf(
                NUMBER, STRING, BINARY_DOUBLE, BINARY_FLOAT, DATE,
                b.sequence(TIMESTAMP, b.optional(WITH, TIME, ZONE)),
                NULL, BOOLEAN, BINARY,
                b.sequence(INTERVAL, b.firstOf(b.sequence(YEAR, TO, MONTH), b.sequence(DAY, TO, SECOND)))
            )
            val jsonArrayType = b.sequence(
                ARRAY,
                b.optional(
                    LPARENTHESIS,
                    // Oracle 26 also accepts ARRAY(), omitted element types, and
                    // ALLOW NULL followed by DISALLOW NULL (but not the reverse).
                    b.optional(jsonScalarType),
                    b.optional(ALLOW, NULL),
                    b.optional(DISALLOW, NULL),
                    b.optional(
                        COMMA, b.firstOf(MULTIPLICATION, INTEGER_LITERAL),
                        // Unlike documented [, SORT], Oracle 26 accepts a trailing comma
                        // after the array size without SORT: ARRAY(NUMBER, *,).
                        b.optional(COMMA, b.optional(SORT))
                    ),
                    RPARENTHESIS
                )
            )
            val jsonTypeModifier = b.firstOf(
                jsonArrayType, OBJECT, b.sequence(SCALAR, b.optional(jsonScalarType))
            )
            val jsonLimit = b.sequence(LIMIT, INTEGER_LITERAL)
            b.rule(JSON_DATATYPE).define(
                JSON,
                b.optional(b.firstOf(
                    b.sequence(
                        LPARENTHESIS,
                        b.firstOf(
                            jsonLimit,
                            b.sequence(
                                jsonTypeModifier,
                                // Runtime accepts trailing/repeated commas after a modifier.
                                // The repeated sequence always consumes its comma.
                                b.zeroOrMore(COMMA, b.optional(jsonTypeModifier)),
                                b.optional(jsonLimit)
                            )
                        ),
                        RPARENTHESIS
                    ),
                    b.sequence(jsonTypeModifier, b.optional(jsonLimit))
                ))
            )

            b.rule(JSON_VALIDATE_CLAUSE).define(
                VALIDATE, b.optional(CAST), b.optional(USING), STRING_LITERAL).skip()

            b.rule(VECTOR_DATATYPE).define(
                    VECTOR,
                    b.optional(
                            LPARENTHESIS, vectorSpecificationArgument(b),
                            b.optional(COMMA, vectorSpecificationArgument(b),
                                    b.optional(COMMA, vectorSpecificationArgument(b))),
                            RPARENTHESIS))

            b.rule(DATATYPE).define(b.firstOf(
                    NUMERIC_DATATYPE,
                    LOB_DATATYPE,
                    CHARACTER_DATAYPE,
                    BOOLEAN_DATATYPE,
                    DATE_DATATYPE,
                    ANCHORED_DATATYPE,
                    REF_DATATYPE,
                    JSON_DATATYPE,
                    VECTOR_DATATYPE,
                    CUSTOM_DATATYPE,
                    // Polymorphic table function parameters and results. Oracle 26 parses a bare TABLE in every
                    // datatype position: PL/SQL reports PLS-00765 only on compile, and SQL columns, clusters,
                    // domains and CAST accept it (stored as RAW(16)). TABLE(n) and TABLE OF stay rejected.
                    TABLE))

            b.rule(DATATYPE_NULL_CONSTRAINT).define(
                b.firstOf(
                    b.sequence(NOT, NULL),
                    NULL
                )
            )
        }

        private fun createStatements(b: PlSqlGrammarBuilder) {
            b.rule(HOST_AND_INDICATOR_VARIABLE).define(
                b.firstOf(
                    b.sequence(
                        COLON, b.firstOf(
                            b.sequence(bindName(b), b.optional(INDICATOR), b.optional(COLON, bindName(b))),
                            INTEGER_LITERAL
                        )
                    ),
                    QUESTION_MARK
                )
            )

            b.rule(NULL_STATEMENT).define(b.optional(LABELS), NULL, SEMICOLON)

            b.rule(EXCEPTION_HANDLER).define(
                    WHEN,
                    b.firstOf(OTHERS, OBJECT_REFERENCE),
                    b.zeroOrMore(OR, b.firstOf(OTHERS, OBJECT_REFERENCE)),
                    THEN, STATEMENTS)

            b.rule(EXCEPTION_HANDLERS).define(EXCEPTION, b.oneOrMore(EXCEPTION_HANDLER))

            b.rule(LABEL).define(LLABEL, IDENTIFIER_NAME, RLABEL)

            b.rule(LABELS).define(b.oneOrMore(LABEL)).skip()

            b.rule(STATEMENTS_SECTION).define(
                    BEGIN,
                    STATEMENTS,
                    b.optional(EXCEPTION_HANDLERS),
                    END, b.optional(IDENTIFIER_NAME), SEMICOLON)

            b.rule(BLOCK_STATEMENT).define(
                    b.optional(LABELS),
                    b.optional(DECLARE, b.optional(DECLARE_SECTION)),
                    STATEMENTS_SECTION)

            b.rule(ASSIGNMENT_STATEMENT).define(b.optional(LABELS), OBJECT_REFERENCE, ASSIGNMENT, EXPRESSION, SEMICOLON)

            b.rule(ELSIF_CLAUSE).define(ELSIF, EXPRESSION, THEN, STATEMENTS)

            b.rule(ELSE_CLAUSE).define(ELSE, STATEMENTS)

            b.rule(IF_STATEMENT).define(
                    b.optional(LABELS),
                    IF, EXPRESSION, THEN,
                    STATEMENTS,
                    b.zeroOrMore(ELSIF_CLAUSE),
                    b.optional(ELSE_CLAUSE),
                    END, IF, b.optional(IDENTIFIER_NAME), SEMICOLON)

            b.rule(LOOP_STATEMENT).define(b.optional(LABELS), LOOP, STATEMENTS, END, LOOP, b.optional(IDENTIFIER_NAME), SEMICOLON)

            b.rule(EXIT_STATEMENT).define(b.optional(LABELS), EXIT, b.optional(IDENTIFIER_NAME), b.optional(WHEN, EXPRESSION), SEMICOLON)

            b.rule(CONTINUE_STATEMENT).define(b.optional(LABELS), CONTINUE, b.optional(IDENTIFIER_NAME), b.optional(WHEN, EXPRESSION), SEMICOLON)

            b.rule(GOTO_STATEMENT).define(b.optional(LABELS), GOTO, b.optional(IDENTIFIER_NAME), SEMICOLON)

            b.rule(ITERATOR).define(
                ITERAND_DECLARATION,
                b.optional(COMMA, ITERAND_DECLARATION),
                IN, ITERATION_CTL_SEQ)

            b.rule(ITERAND_DECLARATION).define(
                IDENTIFIER_NAME,
                b.optional(b.firstOf(MUTABLE, IMMUTABLE)),
                b.optional(DATATYPE),
                b.optional(DATATYPE_NULL_CONSTRAINT))

            b.rule(ITERATION_CTL_SEQ).define(QUAL_ITERATION_CTL, b.zeroOrMore(COMMA, QUAL_ITERATION_CTL)).skip()

            b.rule(QUAL_ITERATION_CTL).define(b.optional(REVERSE), ITERATION_CONTROL, PRED_CLAUSE_SEQ)

            b.rule(PRED_CLAUSE_SEQ).define(b.optional(WHILE, EXPRESSION), b.optional(WHEN, EXPRESSION)).skip()

            b.rule(ITERATION_CONTROL).define(b.firstOf(
                STEPPED_CONTROL,
                VALUES_OF_CONTROL,
                INDICES_OF_CONTROL,
                PAIRS_OF_CONTROL,
                SINGLE_EXPRESSION_CONTROL,
                DYNAMIC_SQL)).skip()

            b.rule(STEPPED_CONTROL).define(EXPRESSION, RANGE, EXPRESSION, b.optional(BY, OBJECT_REFERENCE))

            b.rule(SINGLE_EXPRESSION_CONTROL).define(b.optional(REPEAT), CONCATENATION_EXPRESSION)

            b.rule(VALUES_OF_CONTROL).define(VALUES, OF, b.firstOf(OBJECT_REFERENCE, DYNAMIC_SQL))

            b.rule(INDICES_OF_CONTROL).define(INDICES, OF, b.firstOf(OBJECT_REFERENCE, DYNAMIC_SQL))

            b.rule(PAIRS_OF_CONTROL).define(PAIRS, OF, b.firstOf(OBJECT_REFERENCE, DYNAMIC_SQL))

            b.rule(DYNAMIC_SQL).define(
                LPARENTHESIS,
                EXECUTE, IMMEDIATE, CONCATENATION_EXPRESSION,
                b.optional(USING, UNNAMED_ACTUAL_PAMETER, b.zeroOrMore(COMMA, UNNAMED_ACTUAL_PAMETER)),
                RPARENTHESIS)

            b.rule(FOR_STATEMENT).define(
                    b.optional(LABELS),
                    FOR, ITERATOR, LOOP,
                    STATEMENTS,
                    END, LOOP, b.optional(IDENTIFIER_NAME), SEMICOLON)

            b.rule(WHILE_STATEMENT).define(
                    b.optional(LABELS),
                    WHILE, EXPRESSION, LOOP,
                    STATEMENTS,
                    END, LOOP, b.optional(IDENTIFIER_NAME), SEMICOLON)

            b.rule(FORALL_STATEMENT).define(
                b.optional(LABELS),
                FORALL, IDENTIFIER_NAME, IN,
                b.firstOf(b.sequence(EXPRESSION, RANGE, EXPRESSION),
                    b.sequence(VALUES, OF, CONCATENATION_EXPRESSION),
                    b.sequence(INDICES, OF, CONCATENATION_EXPRESSION, b.optional(BETWEEN, AND_EXPRESSION))),
                b.optional(SAVE, EXCEPTIONS),
                b.firstOf(
                    INSERT_STATEMENT,
                    UPDATE_STATEMENT,
                    DELETE_STATEMENT,
                    MERGE_STATEMENT,
                    EXECUTE_IMMEDIATE_STATEMENT))

            b.rule(RETURN_STATEMENT).define(b.optional(LABELS), RETURN, b.optional(EXPRESSION), SEMICOLON)

            b.rule(COMMIT_STATEMENT).define(b.optional(LABELS), COMMIT_EXPRESSION, SEMICOLON)

            b.rule(ROLLBACK_STATEMENT).define(b.optional(LABELS), ROLLBACK_EXPRESSION, SEMICOLON)

            b.rule(SAVEPOINT_STATEMENT).define(b.optional(LABELS), SAVEPOINT_EXPRESSION, SEMICOLON)

            b.rule(RAISE_STATEMENT).define(b.optional(LABELS), RAISE, b.optional(MEMBER_EXPRESSION), SEMICOLON)

            b.rule(SELECT_STATEMENT).define(b.optional(LABELS), SELECT_EXPRESSION, SEMICOLON)

            b.rule(INSERT_STATEMENT).define(b.optional(LABELS), INSERT_EXPRESSION, SEMICOLON)

            b.rule(UPDATE_STATEMENT).define(b.optional(LABELS), UPDATE_EXPRESSION, SEMICOLON)

            b.rule(DELETE_STATEMENT).define(b.optional(LABELS), DELETE_EXPRESSION, SEMICOLON)

            b.rule(MERGE_STATEMENT).define(b.optional(LABELS), MERGE_EXPRESSION, SEMICOLON)

            b.rule(CALL_STATEMENT).define(b.optional(LABELS), OBJECT_REFERENCE, SEMICOLON)

            b.rule(UNNAMED_ACTUAL_PAMETER).define(
                    b.optional(b.firstOf(b.sequence(IN, b.optional(OUT)), OUT)),
                    EXPRESSION)

            b.rule(EXECUTE_IMMEDIATE_STATEMENT).define(
                    b.optional(LABELS),
                    b.optional(FORALL_STATEMENT),
                    EXECUTE, IMMEDIATE, CONCATENATION_EXPRESSION,
                    b.optional(INTO_CLAUSE),
                    b.optional(USING, UNNAMED_ACTUAL_PAMETER, b.zeroOrMore(COMMA, UNNAMED_ACTUAL_PAMETER)),
                    b.optional(RETURNING_INTO_CLAUSE),
                    SEMICOLON)

            b.rule(OPEN_STATEMENT).define(
                    b.optional(LABELS),
                    OPEN, MEMBER_EXPRESSION,
                    b.optional(ARGUMENTS),
                    SEMICOLON)

            b.rule(OPEN_FOR_STATEMENT).define(
                    b.optional(LABELS),
                    OPEN, MEMBER_EXPRESSION, FOR, b.firstOf(SELECT_EXPRESSION, EXPRESSION),
                    b.optional(USING, UNNAMED_ACTUAL_PAMETER, b.zeroOrMore(COMMA, UNNAMED_ACTUAL_PAMETER)),
                    SEMICOLON)

            b.rule(FETCH_STATEMENT).define(
                    b.optional(LABELS),
                    FETCH, MEMBER_EXPRESSION,
                    INTO_CLAUSE, b.optional(LIMIT, EXPRESSION),
                    SEMICOLON)

            b.rule(CLOSE_STATEMENT).define(b.optional(LABELS), CLOSE, MEMBER_EXPRESSION, SEMICOLON)

            b.rule(PIPE_ROW_STATEMENT).define(b.optional(LABELS), PIPE, ROW, LPARENTHESIS, EXPRESSION, RPARENTHESIS, SEMICOLON)

            b.rule(CASE_STATEMENT).define(
                    b.optional(LABELS),
                    CASE,
                    b.firstOf(
                        b.sequence(EXPRESSION, simpleCaseBranches(b, STATEMENTS)),
                        b.oneOrMore(WHEN, EXPRESSION, THEN, STATEMENTS)),
                    b.optional(ELSE, STATEMENTS),
                    END, CASE, b.optional(IDENTIFIER_NAME), SEMICOLON)

            //https://docs.oracle.com/cd/E11882_01/server.112/e41084/statements_10005.htm#SQLRF01705
            b.rule(SET_TRANSACTION_STATEMENT).define(b.optional(LABELS), SET_TRANSACTION_EXPRESSION, SEMICOLON)

            b.rule(LOCK_TABLE_STATEMENT).define(b.optional(LABELS), LOCK_TABLE_EXPRESSION, SEMICOLON)

            b.rule(INLINE_PRAGMA_STATEMENT).define(PRAGMA, INLINE,
                    LPARENTHESIS, MEMBER_EXPRESSION, COMMA, STRING_LITERAL, RPARENTHESIS, SEMICOLON)

            b.rule(STATEMENT).define(b.firstOf(NULL_STATEMENT,
                    BLOCK_STATEMENT,
                    ASSIGNMENT_STATEMENT,
                    IF_STATEMENT,
                    LOOP_STATEMENT,
                    EXIT_STATEMENT,
                    CONTINUE_STATEMENT,
                    GOTO_STATEMENT,
                    FOR_STATEMENT,
                    WHILE_STATEMENT,
                    RETURN_STATEMENT,
                    COMMIT_STATEMENT,
                    ROLLBACK_STATEMENT,
                    SAVEPOINT_STATEMENT,
                    RAISE_STATEMENT,
                    FORALL_STATEMENT,
                    SELECT_STATEMENT,
                    INSERT_STATEMENT,
                    UPDATE_STATEMENT,
                    DELETE_STATEMENT,
                    CALL_STATEMENT,
                    EXECUTE_IMMEDIATE_STATEMENT,
                    OPEN_STATEMENT,
                    OPEN_FOR_STATEMENT,
                    FETCH_STATEMENT,
                    CLOSE_STATEMENT,
                    PIPE_ROW_STATEMENT,
                    CASE_STATEMENT,
                    SET_TRANSACTION_STATEMENT,
                    LOCK_TABLE_STATEMENT,
                    MERGE_STATEMENT,
                    INLINE_PRAGMA_STATEMENT,
                    // Oracle compiles these pragmas in the executable section too.
                    AUTONOMOUS_TRANSACTION_PRAGMA,
                    b.sequence(DEPRECATE_PRAGMA, SEMICOLON),
                    b.sequence(SUPPRESSES_WARNING_6009_PRAGMA, SEMICOLON),
                    COVERAGE_PRAGMA))

            b.rule(STATEMENTS).define(b.oneOrMore(STATEMENT))
        }

        private fun createExpressions(b: PlSqlGrammarBuilder) {
            // Reference: http://docs.oracle.com/cd/B28359_01/appdev.111/b28370/expression.htm

            b.rule(VARIABLE_NAME).define(b.firstOf(IDENTIFIER_NAME, HOST_AND_INDICATOR_VARIABLE))

            b.rule(PRIMARY_EXPRESSION).define(
                    b.firstOf(
                        b.sequence(
                            b.requireContext(ROW_PATTERN_EXPRESSION_CONTEXT),
                            ROW_PATTERN_RECOGNITION_FUNCTION
                        ),
                        b.sequence(
                            b.nextNot(ROW_PATTERN_INVALID_AGGREGATE_FUNCTION),
                            b.firstOf(LITERAL, VARIABLE_NAME, SQL, MULTIPLICATION)
                        )
                    )).skip()

            b.rule(SQL_MACRO_CLAUSE).define(
                    SQL_MACRO,
                    b.optional(LPARENTHESIS, b.optional(TYPE, ASSOCIATION), b.firstOf(TABLE, SCALAR), RPARENTHESIS))

            // https://docs.oracle.com/en/database/oracle/oracle-database/21/lnpls/PARALLEL_ENABLE-clause.html
            // Also stands on its own, outside the parentheses of parallel_enable.
            b.rule(STREAMING_CLAUSE).define(
                    b.firstOf(ORDER, CLUSTER), IDENTIFIER_NAME, BY,
                    LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS)

            b.rule(PARALLEL_ENABLE_CLAUSE).define(
                    PARALLEL_ENABLE,
                    b.optional(
                            LPARENTHESIS,
                            PARTITION, IDENTIFIER_NAME, BY,
                            b.firstOf(
                                    ANY,
                                    b.sequence(
                                            b.firstOf(PlSqlKeyword.HASH, RANGE_KEYWORD, VALUE),
                                            LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS)),
                            b.optional(
                                    b.firstOf(ORDER, CLUSTER), IDENTIFIER_NAME, BY,
                                    LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS),
                            RPARENTHESIS))

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/ACCESSIBLE-BY-clause.html
            // The unit kind is optional; ACCESSIBLE BY (package) is rejected because PACKAGE is taken as the kind.
            b.rule(ACCESSIBLE_BY_CLAUSE).define(
                    ACCESSIBLE, BY, LPARENTHESIS,
                    accessor(b), b.zeroOrMore(COMMA, accessor(b)),
                    RPARENTHESIS)

            b.rule(BRACKED_EXPRESSION).define(b.firstOf(
                    PRIMARY_EXPRESSION,
                    b.sequence(LPARENTHESIS, EXPRESSION, RPARENTHESIS, b.optional(INTERVAL_QUALIFIER)))).skipIfOneChild()

            b.rule(INTERVAL_QUALIFIER).define(
                    b.firstOf(
                            b.sequence(YEAR, b.optional(LPARENTHESIS, INTEGER_LITERAL, RPARENTHESIS), TO, MONTH),
                            b.sequence(
                                    DAY, b.optional(LPARENTHESIS, INTEGER_LITERAL, RPARENTHESIS), TO, SECOND,
                                    b.optional(LPARENTHESIS, INTEGER_LITERAL, RPARENTHESIS))))

            b.rule(MULTIPLE_VALUE_EXPRESSION).define(b.firstOf(
                    BRACKED_EXPRESSION,
                    b.sequence(LPARENTHESIS, EXPRESSION, b.oneOrMore(COMMA, EXPRESSION), RPARENTHESIS))).skipIfOneChild()

            val memberExpression = b.sequence(
                    MULTIPLE_VALUE_EXPRESSION,
                    b.zeroOrMore(
                            b.firstOf(
                                b.sequence(
                                    b.firstOf(DOT,
                                            REMOTE,
                                            b.sequence(MOD, b.nextNot(ROWTYPE), b.nextNot(TYPE))),
                                    b.firstOf(
                                            IDENTIFIER_NAME,
                                            COUNT,
                                            ROWCOUNT,
                                            BULK_ROWCOUNT,
                                            FIRST,
                                            LAST,
                                            LIMIT,
                                            NEXT,
                                            PRIOR,
                                            EXISTS,
                                            FOUND,
                                            NOTFOUND,
                                            ISOPEN,
                                            DELETE,
                                            TRIM,
                                            EXTEND,
                                            NEXTVAL,
                                            CURRVAL)
                                ),
                                // MODEL cell references are an expression-level
                                // extension guarded by the active MODEL context.
                                MODEL_CELL_REFERENCE_SUFFIX
                            )
                    ))
            // After a bind variable in PL/SQL, a reserved word names its member too (`:block.select`).
            b.rule(MEMBER_EXPRESSION).define(b.firstOf(
                    b.sequence(b.next(COLON), notTopLevelSql(b), b.withContext(BIND_NAME_CONTEXT, true, memberExpression)),
                    memberExpression)).skipIfOneChild()

            b.rule(ARGUMENT).define(
                b.optional(IDENTIFIER_NAME, ASSOCIATION),
                b.optional(b.firstOf(DISTINCT, UNIQUE)),
                EXPRESSION
            )

            b.rule(ARGUMENTS).define(LPARENTHESIS, b.optional(ARGUMENT, b.zeroOrMore(COMMA, ARGUMENT)), RPARENTHESIS)

            b.rule(METHOD_CALL).define(MEMBER_EXPRESSION, b.oneOrMore(ARGUMENTS))

            b.rule(SEQUENCE_ITERATOR_CHOICE).define(FOR, ITERATOR, SEQUENCE, ASSOCIATION, EXPRESSION)

            b.rule(POSITIONAL_CHOICE_OPTION).define(b.firstOf(
                SEQUENCE_ITERATOR_CHOICE,
                b.sequence(EXPRESSION, b.nextNot(b.firstOf(SINGLE_PIPE, ASSOCIATION))))).skip()

            b.rule(POSITIONAL_CHOICE_LIST).define(
                POSITIONAL_CHOICE_OPTION,
                b.zeroOrMore(COMMA, POSITIONAL_CHOICE_OPTION)
            )

            b.rule(NAMED_CHOICE_LIST).define(
                IDENTIFIER_NAME,
                b.zeroOrMore(SINGLE_PIPE, IDENTIFIER_NAME),
                ASSOCIATION, EXPRESSION)

            b.rule(INDEXED_CHOICE_LIST).define(
                EXPRESSION,
                b.zeroOrMore(SINGLE_PIPE, EXPRESSION),
                ASSOCIATION, EXPRESSION)

            b.rule(BASIC_ITERATOR_CHOICE).define(
                FOR, ITERATOR, ASSOCIATION, EXPRESSION)

            b.rule(INDEX_ITERATOR_CHOICE).define(
                FOR, ITERATOR, INDEX, EXPRESSION, ASSOCIATION, EXPRESSION)

            b.rule(EXPLICIT_CHOICE_OPTION).define(
                b.firstOf(NAMED_CHOICE_LIST, INDEXED_CHOICE_LIST, BASIC_ITERATOR_CHOICE, INDEX_ITERATOR_CHOICE)).skip()

            b.rule(EXPLICIT_CHOICE_LIST).define(
                EXPLICIT_CHOICE_OPTION, b.zeroOrMore(COMMA, EXPLICIT_CHOICE_OPTION))

            b.rule(QUALIFIED_EXPRESSION).define(
                MEMBER_EXPRESSION,
                LPARENTHESIS,
                b.optional(POSITIONAL_CHOICE_LIST),
                b.optional(EXPLICIT_CHOICE_LIST),
                RPARENTHESIS)

            val singleRowTokens = SingleRowSqlFunctionsGrammar.admissionTokens
            val aggregateTokens = AggregateSqlFunctionsGrammar.admissionTokens

            b.rule(AGGREGATE_ALL_EXPRESSION).define(
                b.isOneOfThem(AggregateSqlFunctionsGrammar.allModifierTokens), LPARENTHESIS, ALL, EXPRESSION, RPARENTHESIS)

            b.rule(CALL_EXPRESSION).define(b.firstOf(
                    b.sequence(
                        b.next(b.isOneOfThem(AggregateSqlFunctionsGrammar.allModifierTokens), LPARENTHESIS, ALL),
                        AGGREGATE_ALL_EXPRESSION
                    ),
                    b.sequence(
                        b.next(b.isOneOfThem(singleRowTokens)),
                        SingleRowSqlFunctionsGrammar.SINGLE_ROW_SQL_FUNCTION
                    ),
                    b.sequence(
                        b.next(b.isOneOfThem(aggregateTokens)),
                        AggregateSqlFunctionsGrammar.AGGREGATE_SQL_FUNCTION
                    ),
                    // Keep the ambiguous two-part reference_model.measure[...]
                    // form on the shared MEMBER_EXPRESSION path while MODEL
                    // syntax is active. JSON access is still available for
                    // the unambiguous forms and ordinary SQL scopes.
                    b.sequence(
                        b.requireContext(MODEL_EXPRESSION_CONTEXT, true),
                        b.next(IDENTIFIER_NAME, DOT, IDENTIFIER_NAME, LBRACKET),
                        MEMBER_EXPRESSION
                    ),
                    b.sequence(
                        JsonArrayStepAdmissionExpression,
                        SingleRowSqlFunctionsGrammar.JSON_OBJECT_ACCESS_EXPRESSION
                    ),
                    // A percentile call must not fall back to a generic call when WITHIN GROUP is missing.
                    b.sequence(
                        b.nextNot(b.firstOf(PERCENTILE_DISC, PERCENTILE_CONT)),
                        b.firstOf(METHOD_CALL, QUALIFIED_EXPRESSION)
                    ))).skipIfOneChild()

            b.rule(OUTER_JOIN_PLUS_SIGN).define(LPARENTHESIS, PLUS, RPARENTHESIS)

            b.rule(OBJECT_REFERENCE).define(
                    // Aggregate model expressions may apply a cell reference
                    // suffix after the function call, for example
                    // SUM(measure)[dimension_value]. The suffix itself is
                    // guarded, so this does not broaden ordinary SQL calls.
                    // The cell reference ends the aggregate: Oracle rejects a
                    // following OVER, KEEP or FILTER clause (ORA-00907).
                    b.firstOf(
                        b.sequence(
                            CALL_EXPRESSION,
                            b.optional(MODEL_CELL_REFERENCE_SUFFIX, b.nextNot(b.firstOf(OVER, KEEP, FILTER)))
                        ),
                        MEMBER_EXPRESSION
                    ),
                    b.zeroOrMore(DOT, b.firstOf(CALL_EXPRESSION, MEMBER_EXPRESSION)),
                    b.optional(OUTER_JOIN_PLUS_SIGN)).skipIfOneChild()

            val partitionOnlyAnalyticClause = b.sequence(
                b.next(b.firstOf(
                    b.sequence(OVER, IDENTIFIER_NAME),
                    b.sequence(
                        OVER, LPARENTHESIS,
                        b.firstOf(PARTITION_BY_CLAUSE, b.sequence(IDENTIFIER_NAME, PARTITION_BY_CLAUSE)),
                        RPARENTHESIS
                    ),
                    b.sequence(OVER, LPARENTHESIS, RPARENTHESIS)
                )),
                ANALYTIC_CLAUSE
            )

            val functionsWithoutAnalyticSuffix = AggregateSqlFunctionsGrammar.functionsWithoutAnalyticSuffix
            val functionWithoutAnalyticSuffix = b.firstOf(
                functionsWithoutAnalyticSuffix[0],
                functionsWithoutAnalyticSuffix[1],
                *functionsWithoutAnalyticSuffix.drop(2).toTypedArray()
            )

            // Oracle rejects these VECTOR/TO_VECTOR calls while parsing (ORA-00936, ORA-00907), so they must not
            // fall back to an ordinary function call.
            val malformedVectorConstructor = b.sequence(
                b.firstOf(VECTOR, TO_VECTOR), LPARENTHESIS,
                b.firstOf(
                    RPARENTHESIS,
                    b.sequence(MULTIPLICATION, RPARENTHESIS),
                    b.sequence(
                        EXPRESSION,
                        COMMA, vectorSpecificationArgument(b), COMMA, vectorSpecificationArgument(b),
                        COMMA, vectorSpecificationArgument(b),
                        COMMA, b.firstOf(IDENTIFIER_NAME, RPARENTHESIS))))

            b.rule(POSTFIX_EXPRESSION).define(
                b.firstOf(
                    b.sequence(
                        b.requireContext(ANALYTIC_VIEW_MEASURE_CONTEXT, true),
                        b.firstOf(AnalyticViewGrammar.AV_LEAD_LAG_EXPRESSION, AnalyticViewGrammar.AV_RANK_EXPRESSION)),
                    b.sequence(b.next(functionWithoutAnalyticSuffix), OBJECT_REFERENCE),
                    b.sequence(
                        b.next(AggregateSqlFunctionsGrammar.LISTAGG_EXPRESSION),
                        OBJECT_REFERENCE,
                        b.optional(partitionOnlyAnalyticClause),
                        b.optional(AggregateSqlFunctionsGrammar.FILTER_CLAUSE)
                    ),
                    b.sequence(
                        b.next(b.firstOf(
                            AggregateSqlFunctionsGrammar.PERCENTILE_DISC_EXPRESSION,
                            AggregateSqlFunctionsGrammar.PERCENTILE_CONT_EXPRESSION
                        )),
                        OBJECT_REFERENCE,
                        b.optional(AggregateSqlFunctionsGrammar.FILTER_CLAUSE),
                        b.optional(partitionOnlyAnalyticClause)
                    ),
                    b.sequence(
                        b.nextNot(functionWithoutAnalyticSuffix),
                        b.nextNot(malformedVectorConstructor),
                        OBJECT_REFERENCE,
                        b.optional(b.firstOf(
                            ANALYTIC_CLAUSE,
                            // MIN(measure) KEEP (...)[dimension_value] is a FIRST/LAST
                            // aggregate cell reference in a MODEL expression.
                            b.sequence(KEEP_CLAUSE, b.optional(b.firstOf(ANALYTIC_CLAUSE, MODEL_CELL_REFERENCE_SUFFIX)))
                        ))
                    )
                )
            ).skipIfOneChild()

            b.rule(IN_EXPRESSION).define(VECTOR_DISTANCE_EXPRESSION,
                    b.optional(b.sequence(
                            b.optional(NOT), IN,
                            b.firstOf(
                                    b.sequence(
                                        LPARENTHESIS,
                                        b.firstOf(
                                            b.withoutContext(MODEL_EXPRESSION_CONTEXT, SELECT_EXPRESSION),
                                            b.sequence(EXPRESSION, b.zeroOrMore(COMMA, EXPRESSION)),
                                        ),
                                        RPARENTHESIS),
                                    EXPRESSION)))).skipIfOneChild()

            b.rule(EXISTS_EXPRESSION).define(
                EXISTS,
                LPARENTHESIS,
                b.withoutContext(MODEL_EXPRESSION_CONTEXT, SELECT_EXPRESSION),
                RPARENTHESIS
            ).skipIfOneChild()

            b.rule(CASE_EXPRESSION).define(
                    CASE,
                    b.firstOf(
                        b.sequence(EXPRESSION, simpleCaseBranches(b, EXPRESSION)),
                        b.oneOrMore(WHEN, EXPRESSION, THEN, EXPRESSION)),
                    b.optional(ELSE, EXPRESSION),
                    END)

            // A string literal zone directly followed by COLLATE leaves the operator to the whole datetime
            // expression; any other zone expression, parenthesized or not, consumes its own COLLATE.
            b.rule(AT_TIME_ZONE_EXPRESSION).define(
                    AT, b.firstOf(
                            LOCAL,
                            b.sequence(TIME, ZONE, b.firstOf(
                                    b.sequence(CHARACTER_LITERAL, b.next(COLLATE)),
                                    EXPRESSION))))

            b.rule(NEW_OBJECT_EXPRESSION).define(NEW, OBJECT_REFERENCE, b.optional(ARGUMENTS))

            //https://docs.oracle.com/cd/E11882_01/server.112/e41084/operators006.htm#SQLRF0032
            b.rule(MULTISET_EXPRESSION).define(
                    OBJECT_REFERENCE,
                    b.oneOrMore(
                            MULTISET,
                            b.firstOf(EXCEPT, INTERSECT, UNION),
                            b.optional(b.firstOf(ALL, DISTINCT)),
                            // Any expression yielding a nested table, not only a column.
                            b.firstOf(
                                    CASE_EXPRESSION,
                                    OBJECT_REFERENCE,
                                    b.sequence(
                                            LPARENTHESIS,
                                            b.withoutContext(MODEL_EXPRESSION_CONTEXT, DmlGrammar.SELECT_EXPRESSION),
                                            RPARENTHESIS))))

            b.rule(RETURNING_VALUE_EXPRESSION).define(
                    b.requireContext(RETURNING_VALUE_CONTEXT, true),
                    b.firstOf(OLD, NEW),
                    b.nextNot(LPARENTHESIS),
                    b.firstOf(LITERAL, OBJECT_REFERENCE))

            b.rule(COLLATE_EXPRESSION).define(COLLATE, IDENTIFIER_NAME)

            // Every alternative of UNARY_EXPRESSION that starts with a parenthesis needs one of these shapes. The rule
            // exists so that a malformed operand is parsed once instead of once per alternative, and it is a rule
            // (not a bare lookahead) because the error location is only recorded when a rule frame is unwound.
            b.rule(PARENTHESIS_ADMISSION).define(
                LPARENTHESIS,
                b.firstOf(
                    b.sequence(
                        b.next(b.firstOf(SELECT, WITH, LPARENTHESIS)),
                        b.withoutContext(MODEL_EXPRESSION_CONTEXT, SELECT_EXPRESSION),
                        RPARENTHESIS),
                    b.sequence(
                        EXPRESSION,
                        b.firstOf(AS, b.sequence(b.zeroOrMore(COMMA, EXPRESSION), RPARENTHESIS))))).skip()

            b.rule(UNARY_EXPRESSION).define(b.firstOf(
                    RETURNING_VALUE_EXPRESSION,
                    b.sequence(
                        b.nextNot(b.requireContext(RETURNING_VALUE_CONTEXT, true), b.firstOf(OLD, NEW)),
                        b.firstOf(b.nextNot(LPARENTHESIS), b.next(PARENTHESIS_ADMISSION)),
                        b.firstOf(
                            b.sequence(PLUS, UNARY_EXPRESSION),
                            b.sequence(MINUS, UNARY_EXPRESSION),
                            b.sequence(PRIOR, UNARY_EXPRESSION),
                            b.sequence(CONNECT_BY_ROOT, UNARY_EXPRESSION),
                            EXISTS_EXPRESSION,
                            MULTISET_EXPRESSION,
                            NEW_OBJECT_EXPRESSION,
                            CASE_EXPRESSION,
                            POSTFIX_EXPRESSION,
                            b.sequence(
                                LPARENTHESIS,
                                b.withoutContext(MODEL_EXPRESSION_CONTEXT, SELECT_EXPRESSION),
                                RPARENTHESIS))))).skipIfOneChild()

            // PRIOR and CONNECT_BY_ROOT operands take no COLLATE (ORA-00920/ORA-00923).
            b.rule(SUFFIXED_UNARY_EXPRESSION).define(b.firstOf(
                    b.sequence(
                        b.next(b.firstOf(PRIOR, CONNECT_BY_ROOT)),
                        UNARY_EXPRESSION, b.optional(AT_TIME_ZONE_EXPRESSION)),
                    b.sequence(
                        UNARY_EXPRESSION, b.optional(AT_TIME_ZONE_EXPRESSION), b.optional(COLLATE_EXPRESSION)))).skipIfOneChild()

            b.rule(EXPONENTIATION_EXPRESSION).define(
                    SUFFIXED_UNARY_EXPRESSION, b.zeroOrMore(EXPONENTIATION, SUFFIXED_UNARY_EXPRESSION)).skipIfOneChild()

            b.rule(MULTIPLICATIVE_EXPRESSION).define(
                EXPONENTIATION_EXPRESSION, b.zeroOrMore(
                    b.firstOf(
                        MULTIPLICATION,
                        b.sequence(b.nextNot(EXECUTE_PLSQL_BUFFER), DIVISION),
                        MOD_KEYWORD
                    ), EXPONENTIATION_EXPRESSION
                )
            ).skipIfOneChild()

            b.rule(ADDITIVE_EXPRESSION).define(MULTIPLICATIVE_EXPRESSION, b.zeroOrMore(b.firstOf(PLUS, MINUS), MULTIPLICATIVE_EXPRESSION)).skipIfOneChild()

            b.rule(VECTOR_DISTANCE_OPERATOR).define(
                    b.firstOf(VECTOR_COSINE_DISTANCE, VECTOR_EUCLIDEAN_DISTANCE, VECTOR_NEGATIVE_DOT_PRODUCT))

            // Binary `+`, `-` and `||` have the same precedence and group from left to right: once a `||` appears, the
            // rest of the run stays in this node, with its operators in order (`a || b + c` is `(a || b) + c`).
            b.rule(CONCATENATION_EXPRESSION).define(
                    ADDITIVE_EXPRESSION,
                    b.zeroOrMore(b.firstOf(CONCATENATION_OPERATOR, PLUS, MINUS), MULTIPLICATIVE_EXPRESSION)).skipIfOneChild()

            b.rule(VECTOR_DISTANCE_EXPRESSION).define(
                    CONCATENATION_EXPRESSION, b.zeroOrMore(VECTOR_DISTANCE_OPERATOR, CONCATENATION_EXPRESSION)).skipIfOneChild()

            // Every alternative below except the JSON conditions and the graph predicate starts with a
            // VECTOR_DISTANCE_EXPRESSION, and failures are not memoized, so a single lookahead keeps a malformed
            // operand from being parsed once per alternative.
            b.rule(COMPARISON_EXPRESSION).define(b.firstOf(
                    b.sequence(
                        b.next(VECTOR_DISTANCE_EXPRESSION),
                        b.firstOf(
                            ConditionsGrammar.CONDITION,
                            // IS PRESENT is defined by Oracle only for MODEL expressions.
                            MODEL_PRESENT_CONDITION,
                            // IS [NOT] SOURCE OF / DESTINATION OF / LABELED exist only inside GRAPH_TABLE.
                            GraphTableGrammar.GRAPH_ELEMENT_PREDICATE,
                            IN_EXPRESSION)),
                    ConditionsGrammar.JSON_EQUAL_CONDITION,
                    ConditionsGrammar.JSON_EXISTS_CONDITION,
                    ConditionsGrammar.JSON_TEXTCONTAINS_CONDITION,
                    GraphTableGrammar.GRAPH_ELEMENT_PREDICATE)).skipIfOneChild()

            b.rule(NOT_EXPRESSION).define(b.optional(NOT), COMPARISON_EXPRESSION).skipIfOneChild()
            b.rule(AND_EXPRESSION).define(NOT_EXPRESSION, b.zeroOrMore(AND, NOT_EXPRESSION)).skipIfOneChild()
            b.rule(OR_EXPRESSION).define(AND_EXPRESSION, b.zeroOrMore(OR, AND_EXPRESSION)).skipIfOneChild()

            b.rule(BOOLEAN_EXPRESSION).define(OR_EXPRESSION).skip()

            b.rule(EXPRESSION).define(BOOLEAN_EXPRESSION).skipIfOneChild()
            // ARGUMENT and POSITIONAL_CHOICE_OPTION replace this memo at the same position before QUALIFIED_EXPRESSION
            // asks for the expression again; without retention incomplete nested calls parse in exponential time.
            b.rule(EXPRESSION).enableMemoRetention()
        }

        private fun simpleCaseBranches(b: PlSqlGrammarBuilder, result: Any): Any = b.oneOrMore(
            WHEN, ConditionsGrammar.CASE_SELECTOR_CHOICE,
            b.zeroOrMore(COMMA, ConditionsGrammar.CASE_SELECTOR_CHOICE),
            THEN, result)

        private fun createDeclarations(b: PlSqlGrammarBuilder) {
            b.rule(DEFAULT_VALUE_ASSIGNMENT).define(b.firstOf(ASSIGNMENT, DEFAULT), EXPRESSION)

            b.rule(PARAMETER_DECLARATION).define(
                    IDENTIFIER_NAME,
                    b.optional(IN),
                    b.firstOf(
                            b.sequence(OUT, b.optional(NOCOPY), DATATYPE),
                            b.sequence(b.nextNot(OUT), DATATYPE, b.optional(DEFAULT_VALUE_ASSIGNMENT)))
            )

            b.rule(PARAMETER_DECLARATIONS).define(LPARENTHESIS, b.oneOrMore(PARAMETER_DECLARATION, b.optional(COMMA)), RPARENTHESIS)

            b.rule(JAVA_DECLARATION).define(LANGUAGE, JAVA, NAME, STRING_LITERAL)

            b.rule(C_DECLARATION).define(
                    b.firstOf(b.sequence(LANGUAGE, "C"), EXTERNAL),
                    b.optional(NAME, IDENTIFIER_NAME), LIBRARY, IDENTIFIER_NAME, b.optional(NAME, IDENTIFIER_NAME),
                    b.optional(AGENT, IN, LPARENTHESIS, b.oneOrMore(IDENTIFIER_NAME, b.optional(COMMA)), RPARENTHESIS),
                    b.optional(WITH, CONTEXT),
                    b.optional(PARAMETERS, LPARENTHESIS, b.oneOrMore(EXTERNAL_PARAMETER, b.optional(COMMA)), RPARENTHESIS))

            b.rule(EXTERNAL_PARAMETER_PROPERTY).define(
                    b.sequence(INDICATOR, b.optional(b.firstOf(STRUCT, TDO))),
                    LENGTH,
                    DURATION,
                    MAXLEN,
                    CHARSETID,
                    CHARSETFORM)

            b.rule(EXTERNAL_PARAMETER).define(b.firstOf(
                    CONTEXT,
                    b.sequence(SELF, b.firstOf(TDO, EXTERNAL_PARAMETER_PROPERTY)),
                    b.sequence(
                            b.firstOf(RETURN, IDENTIFIER_NAME),
                            b.optional(EXTERNAL_PARAMETER_PROPERTY),
                            b.optional(BY, REFERENCE),
                            b.optional(DATATYPE))))

            // Oracle rejects PURE after a module-backed MLE call specification, unlike the diagram.
            val mleName = b.sequence(IDENTIFIER_NAME, b.optional(DOT, IDENTIFIER_NAME))
            b.rule(MLE_DECLARATION).define(
                    MLE,
                    b.firstOf(
                            b.sequence(LANGUAGE, mleName, b.optional(PURE), PlSqlTokenType.MLE_INLINE_SOURCE),
                            b.sequence(MODULE, mleName, b.optional(ENV, mleName), SIGNATURE, STRING_LITERAL)))

            b.rule(CALL_SPECIFICATION).define(b.firstOf(JAVA_DECLARATION, C_DECLARATION, MLE_DECLARATION), SEMICOLON)

            // http://docs.oracle.com/cd/B28359_01/appdev.111/b28370/procedure.htm
            b.rule(PROCEDURE_DECLARATION).define(
                    PROCEDURE, IDENTIFIER_NAME,
                    b.optional(PARAMETER_DECLARATIONS),
                    b.zeroOrMore(subprogramProperty(b)),
                    b.optional(b.firstOf(
                            SEMICOLON,
                            b.sequence(b.firstOf(IS, AS),
                                    b.firstOf(
                                            b.sequence(b.optional(DECLARE_SECTION), STATEMENTS_SECTION),
                                            CALL_SPECIFICATION)))
                    ))

            // http://docs.oracle.com/cd/B28359_01/appdev.111/b28370/function.htm
            b.rule(FUNCTION_DECLARATION).define(
                    FUNCTION, IDENTIFIER_NAME,
                    b.optional(PARAMETER_DECLARATIONS),
                    RETURN, DATATYPE, b.zeroOrMore(subprogramProperty(b)),
                    b.optional(b.firstOf(
                            SEMICOLON,
                            b.sequence(b.firstOf(IS, AS),
                                    b.firstOf(
                                            b.sequence(b.optional(DECLARE_SECTION), STATEMENTS_SECTION),
                                            CALL_SPECIFICATION)))
                    ))

            b.rule(VARIABLE_DECLARATION).define(IDENTIFIER_NAME,
                b.optional(CONSTANT),
                b.firstOf(
                    b.sequence(
                        DATATYPE,
                        b.optional(DATATYPE_NULL_CONSTRAINT),
                        b.optional(DEFAULT_VALUE_ASSIGNMENT)),
                    EXCEPTION),
                SEMICOLON)

            b.rule(EXCEPTION_DECLARATION).define(IDENTIFIER_NAME, EXCEPTION, SEMICOLON)

            b.rule(CUSTOM_SUBTYPE).define(
                SUBTYPE, IDENTIFIER_NAME, IS, DATATYPE,
                b.optional(DATATYPE_NULL_CONSTRAINT),
                // The bounds are constant expressions, not necessarily bare literals.
                b.optional(RANGE_KEYWORD, EXPRESSION, RANGE, EXPRESSION),
                SEMICOLON
            )

            b.rule(CURSOR_PARAMETER_DECLARATION).define(
                    IDENTIFIER_NAME,
                    b.optional(IN),
                    DATATYPE, b.optional(DEFAULT_VALUE_ASSIGNMENT))

            b.rule(CURSOR_PARAMETER_DECLARATIONS).define(
                LPARENTHESIS, b.oneOrMore(CURSOR_PARAMETER_DECLARATION, b.optional(COMMA)), RPARENTHESIS)

            b.rule(CURSOR_DECLARATION).define(
                    CURSOR, IDENTIFIER_NAME,
                    b.optional(CURSOR_PARAMETER_DECLARATIONS),
                    b.optional(RETURN, DATATYPE),
                    b.optional(IS, SELECT_EXPRESSION), SEMICOLON)

            b.rule(RECORD_FIELD_DECLARATION).define(
                IDENTIFIER_NAME, DATATYPE,
                b.optional(DATATYPE_NULL_CONSTRAINT),
                b.optional(DEFAULT_VALUE_ASSIGNMENT)
            )

            b.rule(RECORD_DECLARATION).define(
                    TYPE, IDENTIFIER_NAME, IS, RECORD,
                    LPARENTHESIS, RECORD_FIELD_DECLARATION, b.zeroOrMore(COMMA, RECORD_FIELD_DECLARATION), RPARENTHESIS,
                    SEMICOLON)

            b.rule(NESTED_TABLE_DEFINITION).define(TABLE, OF, DATATYPE, b.optional(DATATYPE_NULL_CONSTRAINT))

            b.rule(TABLE_OF_DECLARATION).define(
                    TYPE, IDENTIFIER_NAME, IS, NESTED_TABLE_DEFINITION,
                    b.optional(INDEX, BY, DATATYPE, b.optional(DATATYPE_NULL_CONSTRAINT)),
                    SEMICOLON)

            b.rule(VARRAY_TYPE_DEFINITION).define(
                b.firstOf(VARRAY, b.sequence(b.optional(VARYING), ARRAY)),
                // The size limit may be a declared constant.
                LPARENTHESIS, b.firstOf(INTEGER_LITERAL, OBJECT_REFERENCE), RPARENTHESIS,
                OF, DATATYPE, b.optional(DATATYPE_NULL_CONSTRAINT)
            )

            b.rule(VARRAY_DECLARATION).define(
                    TYPE, IDENTIFIER_NAME, IS, VARRAY_TYPE_DEFINITION, SEMICOLON)

            b.rule(REF_CURSOR_DECLARATION).define(TYPE, IDENTIFIER_NAME, IS, REF, CURSOR, b.optional(RETURN, DATATYPE), SEMICOLON)

            b.rule(AUTONOMOUS_TRANSACTION_PRAGMA).define(PRAGMA, AUTONOMOUS_TRANSACTION, SEMICOLON)

            b.rule(EXCEPTION_INIT_PRAGMA).define(PRAGMA, EXCEPTION_INIT, LPARENTHESIS, EXPRESSION, COMMA, EXPRESSION, RPARENTHESIS, SEMICOLON)

            b.rule(SERIALLY_REUSABLE_PRAGMA).define(PRAGMA, SERIALLY_REUSABLE, SEMICOLON)

            b.rule(INTERFACE_PRAGMA).define(
                    PRAGMA, INTERFACE,
                    LPARENTHESIS, IDENTIFIER_NAME, COMMA, IDENTIFIER_NAME, COMMA, INTEGER_LITERAL, RPARENTHESIS, SEMICOLON)

            b.rule(RESTRICT_REFERENCES_PRAGMA).define(
                    PRAGMA, RESTRICT_REFERENCES, LPARENTHESIS, b.oneOrMore(b.anyTokenButNot(RPARENTHESIS)), RPARENTHESIS, SEMICOLON)

            b.rule(UDF_PRAGMA).define(PRAGMA, UDF, SEMICOLON)

            b.rule(DEPRECATE_PRAGMA).define(PRAGMA, DEPRECATE, LPARENTHESIS, EXPRESSION, b.optional(COMMA, STRING_LITERAL), RPARENTHESIS)

            b.rule(SUPPRESSES_WARNING_6009_PRAGMA)
                .define(PRAGMA, SUPPRESSES_WARNING_6009, LPARENTHESIS, IDENTIFIER_NAME, RPARENTHESIS)

            b.rule(COVERAGE_PRAGMA)
                .define(PRAGMA, COVERAGE, LPARENTHESIS, STRING_LITERAL, RPARENTHESIS, SEMICOLON)

            b.rule(PRAGMA_DECLARATION).define(
                b.firstOf(
                    EXCEPTION_INIT_PRAGMA,
                    AUTONOMOUS_TRANSACTION_PRAGMA,
                    SERIALLY_REUSABLE_PRAGMA,
                    INTERFACE_PRAGMA,
                    RESTRICT_REFERENCES_PRAGMA,
                    UDF_PRAGMA,
                    b.sequence(DEPRECATE_PRAGMA, SEMICOLON),
                    b.sequence(SUPPRESSES_WARNING_6009_PRAGMA, SEMICOLON),
                    COVERAGE_PRAGMA
                )
            )

            b.rule(DECLARE_SECTION).define(b.oneOrMore(b.firstOf(
                    PRAGMA_DECLARATION,
                    EXCEPTION_DECLARATION,
                    VARIABLE_DECLARATION,
                    PROCEDURE_DECLARATION,
                    FUNCTION_DECLARATION,
                    CUSTOM_SUBTYPE,
                    CURSOR_DECLARATION,
                    RECORD_DECLARATION,
                    TABLE_OF_DECLARATION,
                    VARRAY_DECLARATION,
                    REF_CURSOR_DECLARATION)))
        }

        private fun createTrigger(b: PlSqlGrammarBuilder) {
            // Oracle 26 also accepts a REFERENCING clause with a CALL body, which the documentation forbids.
            b.rule(TRIGGER_CALL_BODY).define(
                    CALL, IDENTIFIER_NAME, b.optional(DOT, IDENTIFIER_NAME, b.optional(DOT, IDENTIFIER_NAME)),
                    b.optional(LPARENTHESIS, ARGUMENT, b.zeroOrMore(COMMA, ARGUMENT), RPARENTHESIS),
                    b.optional(SEMICOLON))

            val triggerBody = b.firstOf(
                    TRIGGER_CALL_BODY,
                    b.sequence(b.optional(DECLARE, b.optional(DECLARE_SECTION)), STATEMENTS_SECTION))

            b.rule(CREATE_TRIGGER).define(
                    CREATE, b.optional(OR, REPLACE),
                    b.optional(b.firstOf(EDITIONABLE, NONEDITIONABLE)),
                    TRIGGER, UNIT_NAME,
                    b.firstOf(SIMPLE_DML_TRIGGER, INSTEAD_OF_DML_TRIGGER, COMPOUND_DML_TRIGGER, SYSTEM_TRIGGER)
            )

            b.rule(SIMPLE_DML_TRIGGER).define(
                    b.firstOf(BEFORE, AFTER),
                    DML_EVENT_CLAUSE, b.zeroOrMore(OR, DML_EVENT_CLAUSE), ON, UNIT_NAME,
                    b.optional(REFERENCING_CLAUSE),
                    b.optional(FOR, EACH, ROW),
                    b.optional(TRIGGER_EDITION_CLAUSE),
                    b.optional(TRIGGER_ORDERING_CLAUSE),
                    b.optional(b.firstOf(ENABLE, DISABLE)),
                    b.optional(WHEN, LPARENTHESIS, EXPRESSION, RPARENTHESIS),
                    triggerBody
            )

            b.rule(INSTEAD_OF_DML_TRIGGER).define(
                    INSTEAD, OF,
                    b.firstOf(
                            DELETE,
                            INSERT,
                            UPDATE),
                    b.zeroOrMore(OR, b.firstOf(
                            DELETE,
                            INSERT,
                            UPDATE)),
                    ON,
                    b.optional(NESTED, TABLE, IDENTIFIER_NAME, OF),
                    UNIT_NAME,
                    b.optional(REFERENCING_CLAUSE),
                    b.optional(FOR, EACH, ROW),
                    b.optional(TRIGGER_EDITION_CLAUSE),
                    b.optional(TRIGGER_ORDERING_CLAUSE),
                    b.optional(b.firstOf(ENABLE, DISABLE)),
                    triggerBody
            )

            b.rule(COMPOUND_DML_TRIGGER).define(
                    FOR, DML_EVENT_CLAUSE, b.zeroOrMore(OR, DML_EVENT_CLAUSE), ON, UNIT_NAME,
                    b.optional(REFERENCING_CLAUSE),
                    b.optional(TRIGGER_EDITION_CLAUSE),
                    b.optional(TRIGGER_ORDERING_CLAUSE),
                    b.optional(b.firstOf(ENABLE, DISABLE)),
                    b.optional(WHEN, LPARENTHESIS, EXPRESSION, RPARENTHESIS),
                    COMPOUND_TRIGGER_BLOCK
            )

            // One timing for every event: Oracle rejects a timing repeated after OR (ORA-04072), and a database event
            // the timing does not fit (ORA-30501, ORA-30508, ORA-30509). It does not single out INSTEAD OF a DDL
            // event other than CREATE (ORA-30513).
            val beforeEvent = b.firstOf(DDL_EVENT, b.sequence(b.next(b.firstOf(SHUTDOWN, LOGOFF, UNPLUG, b.sequence(SET, CONTAINER))), DATABASE_EVENT))
            val afterEvent = b.firstOf(DDL_EVENT, b.sequence(b.nextNot(b.firstOf(SHUTDOWN, LOGOFF, UNPLUG)), DATABASE_EVENT))
            val insteadOfEvent = b.firstOf(DDL_EVENT, DATABASE_EVENT)
            b.rule(SYSTEM_TRIGGER).define(
                    b.firstOf(
                            b.sequence(BEFORE, beforeEvent, b.zeroOrMore(OR, beforeEvent)),
                            b.sequence(AFTER, afterEvent, b.zeroOrMore(OR, afterEvent)),
                            b.sequence(INSTEAD, OF, insteadOfEvent, b.zeroOrMore(OR, insteadOfEvent))),
                    ON,
                    b.firstOf(
                            b.sequence(b.optional(IDENTIFIER_NAME, DOT), SCHEMA),
                            b.sequence(b.optional(PLUGGABLE), DATABASE)),
                    b.optional(TRIGGER_ORDERING_CLAUSE),
                    b.optional(b.firstOf(ENABLE, DISABLE)),
                    triggerBody
            )

            b.rule(DML_EVENT_CLAUSE).define(
                    b.firstOf(
                            DELETE,
                            INSERT,
                            UPDATE),
                    b.optional(OF, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME))
            )

            b.rule(REFERENCING_CLAUSE).define(
                    b.firstOf(REFERENCING, REFERENCES),
                    b.zeroOrMore(
                            b.firstOf(
                                    b.sequence(OLD, b.optional(AS), IDENTIFIER_NAME),
                                    b.sequence(NEW, b.optional(AS), IDENTIFIER_NAME),
                                    b.sequence(PARENT, b.optional(AS), IDENTIFIER_NAME)
                            )))

            b.rule(TRIGGER_EDITION_CLAUSE).define(
                    b.optional(b.firstOf(FORWARD, REVERSE)),
                    CROSSEDITION)

            b.rule(TRIGGER_ORDERING_CLAUSE).define(
                    b.firstOf(FOLLOWS, PRECEDES),
                    UNIT_NAME, b.zeroOrMore(COMMA, UNIT_NAME))

            b.rule(COMPOUND_TRIGGER_BLOCK).define(
                    COMPOUND, TRIGGER,
                    b.optional(DECLARE_SECTION),
                    b.oneOrMore(TIMING_POINT_SECTION),
                    END, b.optional(UNIT_NAME), SEMICOLON)

            b.rule(TIMING_POINT_SECTION).define(
                    TIMING_POINT, IS, b.optional(DECLARE_SECTION), BEGIN, TPS_BODY, END, b.optional(TIMING_POINT), SEMICOLON)

            b.rule(TIMING_POINT).define(
                    b.firstOf(
                            b.sequence(BEFORE, STATEMENT_KEYWORD),
                            b.sequence(BEFORE, EACH, ROW),
                            b.sequence(AFTER, STATEMENT_KEYWORD),
                            b.sequence(AFTER, EACH, ROW),
                            b.sequence(INSTEAD, OF, EACH, ROW)
                    ))

            b.rule(TPS_BODY).define(
                    b.oneOrMore(STATEMENT),
                    b.optional(EXCEPTION_HANDLERS))

            b.rule(DDL_EVENT).define(
                    b.firstOf(
                            ALTER,
                            ANALYZE,
                            b.sequence(ASSOCIATE, STATISTICS),
                            AUDIT,
                            COMMENT,
                            CREATE,
                            b.sequence(DISASSOCIATE, STATISTICS),
                            DROP,
                            GRANT,
                            NOAUDIT,
                            RENAME,
                            REVOKE,
                            TRUNCATE,
                            DDL)
            )

            // The timing the event takes is the trigger's, written once before its first event.
            b.rule(DATABASE_EVENT).define(
                    b.firstOf(
                            STARTUP,
                            SHUTDOWN,
                            DB_ROLE_CHANGE,
                            SERVERERROR,
                            LOGON,
                            LOGOFF,
                            SUSPEND,
                            CLONE,
                            UNPLUG,
                            b.sequence(SET, CONTAINER))
            )
        }

        private fun notTopLevelSql(b: PlSqlGrammarBuilder) = b.nextNot(b.requireContext(TOP_LEVEL_SQL_CONTEXT, true))

        /** The name of a bind variable: in PL/SQL a reserved word too (`:table`). */
        private fun bindName(b: PlSqlGrammarBuilder) =
            b.firstOf(b.sequence(notTopLevelSql(b), b.withContext(BIND_NAME_CONTEXT, true, IDENTIFIER_NAME)), IDENTIFIER_NAME)

        private fun accessor(b: PlSqlGrammarBuilder) = b.sequence(
                b.optional(b.firstOf(FUNCTION, PROCEDURE, PACKAGE, TRIGGER, TYPE)), UNIT_NAME)

        // Oracle 26 parses one property list for standalone and packaged subprograms, in any order.
        // Properties that do not apply to a procedure (PIPELINED, RESULT_CACHE) or to a packaged
        // subprogram (AUTHID) fail only when the unit is compiled (PLS-00655, PLS-00999, PLS-00157).
        private fun subprogramProperty(b: PlSqlGrammarBuilder) = b.firstOf(
                DETERMINISTIC,
                // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/PIPELINED-clause.html
                // PIPELINED ... USING ends the declaration, so only a semicolon may follow it.
                b.sequence(
                        PIPELINED,
                        b.optional(b.firstOf(ROW, TABLE), POLYMORPHIC),
                        b.optional(USING, OBJECT_REFERENCE, b.next(SEMICOLON))),
                SQL_MACRO_CLAUSE,
                PARALLEL_ENABLE_CLAUSE,
                STREAMING_CLAUSE,
                SHARD_ENABLE,
                b.sequence(
                        RESULT_CACHE,
                        b.optional(RELIES_ON, LPARENTHESIS, b.oneOrMore(OBJECT_REFERENCE, b.optional(COMMA)), RPARENTHESIS)),
                b.sequence(AUTHID, b.firstOf(CURRENT_USER, DEFINER)),
                b.sequence(DEFAULT, COLLATION, USING_NLS_COMP),
                ACCESSIBLE_BY_CLAUSE)

        // OR REPLACE and IF NOT EXISTS cannot be combined (ORA-11541).
        private fun createUnitHeader(b: PlSqlGrammarBuilder, kind: Any): Any {
            val editionability = b.optional(b.firstOf(EDITIONABLE, NONEDITIONABLE))
            return b.firstOf(
                    b.sequence(OR, REPLACE, editionability, kind),
                    b.sequence(editionability, kind, b.optional(IF, NOT, EXISTS)))
        }

        private fun createProgramUnits(b: PlSqlGrammarBuilder) {
            b.rule(EXECUTE_PLSQL_BUFFER).define(ExecuteBufferExpression, b.next(b.firstOf(VALID_INPUT, EOF)))

            b.rule(UNIT_NAME).define(b.optional(IDENTIFIER_NAME, DOT), IDENTIFIER_NAME)

            val sharingClause = b.optional(SHARING, EQUALS, b.firstOf(METADATA, NONE))

            b.rule(WRAPPED_SOURCE_CLAUSE).define(WRAPPED, PlSqlTokenType.WRAPPED_SOURCE).skip()

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/CREATE-PROCEDURE-statement.html
            b.rule(CREATE_PROCEDURE).define(
                    CREATE, createUnitHeader(b, PROCEDURE),
                    UNIT_NAME, b.optional(TIMESTAMP_LITERAL),
                    sharingClause,
                    b.firstOf(
                            WRAPPED_SOURCE_CLAUSE,
                            b.sequence(
                                    b.optional(PARAMETER_DECLARATIONS),
                                    b.zeroOrMore(subprogramProperty(b)),
                                    b.firstOf(IS, AS),
                                    b.firstOf(
                                            b.sequence(b.optional(DECLARE_SECTION), STATEMENTS_SECTION),
                                            CALL_SPECIFICATION)))
            )

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/CREATE-FUNCTION-statement.html
            b.rule(CREATE_FUNCTION).define(
                    CREATE, createUnitHeader(b, FUNCTION),
                    UNIT_NAME, b.optional(TIMESTAMP_LITERAL),
                    sharingClause,
                    b.firstOf(
                            WRAPPED_SOURCE_CLAUSE,
                            b.sequence(
                                    b.optional(PARAMETER_DECLARATIONS),
                                    RETURN, DATATYPE,
                                    b.zeroOrMore(subprogramProperty(b)),
                                    b.firstOf(
                                            b.sequence(
                                                    b.firstOf(IS, AS),
                                                    b.firstOf(
                                                            b.sequence(b.optional(DECLARE_SECTION), STATEMENTS_SECTION),
                                                            CALL_SPECIFICATION)),
                                            b.sequence(AGGREGATE, USING, OBJECT_REFERENCE, SEMICOLON),
                                            // PIPELINED ... USING; a declaration without a body fails only at compile time (PLS-00378).
                                            SEMICOLON)))
            )

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/CREATE-PACKAGE-statement.html
            // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/RESETTABLE-clause.html
            // SHARING must come first (PLS-00103); a second RESETTABLE fails at compile time (PLS-00371).
            b.rule(CREATE_PACKAGE).define(
                    b.optional(CREATE), createUnitHeader(b, PACKAGE),
                    UNIT_NAME, b.optional(TIMESTAMP_LITERAL),
                    sharingClause,
                    b.firstOf(
                            WRAPPED_SOURCE_CLAUSE,
                            b.sequence(
                                    b.zeroOrMore(b.firstOf(
                                            b.sequence(AUTHID, b.firstOf(CURRENT_USER, DEFINER)),
                                            b.sequence(DEFAULT, COLLATION, USING_NLS_COMP),
                                            ACCESSIBLE_BY_CLAUSE,
                                            RESETTABLE)),
                                    b.firstOf(IS, AS),
                                    b.optional(DECLARE_SECTION),
                                    END, b.optional(IDENTIFIER_NAME), SEMICOLON)))

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/CREATE-PACKAGE-BODY-statement.html
            // A body accepts only SHARING and then a single RESETTABLE (PLS-00103 otherwise).
            b.rule(CREATE_PACKAGE_BODY).define(
                    b.optional(CREATE), createUnitHeader(b, b.sequence(PACKAGE, BODY)),
                    UNIT_NAME, b.optional(TIMESTAMP_LITERAL),
                    sharingClause,
                    b.firstOf(
                            WRAPPED_SOURCE_CLAUSE,
                            b.sequence(
                                    b.optional(RESETTABLE),
                                    b.firstOf(IS, AS),
                                    b.optional(DECLARE_SECTION),
                                    b.firstOf(
                                            STATEMENTS_SECTION,
                                            b.sequence(END, b.optional(IDENTIFIER_NAME), SEMICOLON)))))

            b.rule(VIEW_RESTRICTION_CLAUSE).define(
                WITH, b.firstOf(
                    b.sequence(READ, ONLY),
                    b.sequence(CHECK, OPTION, b.optional(CONSTRAINT, IDENTIFIER_NAME))
                )
            )

            b.rule(MATERIALIZED_VIEW_ENCRYPTION_SPEC).define(
                b.optional(USING, CHARACTER_LITERAL),
                b.optional(IDENTIFIED, BY, IDENTIFIER_NAME),
                b.optional(CHARACTER_LITERAL),
                b.optional(b.optional(NO), SALT)
            )

            b.rule(MATERIALIZED_VIEW_SCOPED_REF_CONSTRAINT).define(
                SCOPE, FOR, LPARENTHESIS, IDENTIFIER_NAME, RPARENTHESIS,
                IS, UNIT_NAME
            )

            b.rule(MATERIALIZED_VIEW_COLUMN_DEFINITION).define(
                b.firstOf(
                    MATERIALIZED_VIEW_SCOPED_REF_CONSTRAINT,
                    b.sequence(
                        IDENTIFIER_NAME,
                        b.optional(ENCRYPT, b.optional(MATERIALIZED_VIEW_ENCRYPTION_SPEC)),
                        b.optional(ANNOTATIONS_CLAUSE)
                    )
                )
            )

            b.rule(MATERIALIZED_VIEW_REFRESH).define(
                b.firstOf(
                    b.sequence(
                        REFRESH,
                        b.oneOrMore(
                            b.firstOf(
                                FAST,
                                COMPLETE,
                                FORCE,
                                b.sequence(ON, b.firstOf(DEMAND, COMMIT, STATEMENT_KEYWORD)),
                                b.sequence(START, WITH, EXPRESSION),
                                b.sequence(NEXT, EXPRESSION),
                                b.sequence(WITH, b.firstOf(b.sequence(PRIMARY, KEY), ROWID)),
                                b.sequence(
                                    USING,
                                    b.firstOf(
                                        b.sequence(
                                            DEFAULT,
                                            b.optional(b.firstOf(MASTER, LOCAL)),
                                            ROLLBACK,
                                            SEGMENT
                                        ),
                                        b.sequence(
                                            b.optional(b.firstOf(MASTER, LOCAL)),
                                            ROLLBACK,
                                            SEGMENT,
                                            IDENTIFIER_NAME
                                        ),
                                        b.sequence(ENFORCED, CONSTRAINTS),
                                        b.sequence(TRUSTED, CONSTRAINTS)
                                    )
                                )
                            )
                        )
                    ),
                    b.sequence(NEVER, REFRESH)
                )
            )

            b.rule(MATERIALIZED_VIEW_EVALUATION_EDITION_CLAUSE).define(
                EVALUATE, USING,
                b.firstOf(
                    b.sequence(CURRENT, EDITION),
                    b.sequence(EDITION, IDENTIFIER_NAME),
                    b.sequence(NULL, EDITION)
                )
            )
            b.rule(MATERIALIZED_VIEW_UNUSABLE_EDITIONS_CLAUSE).define(
                b.oneOrMore(
                    b.firstOf(
                        b.sequence(
                            UNUSABLE, BEFORE,
                            b.firstOf(
                                b.sequence(CURRENT, EDITION),
                                b.sequence(EDITION, IDENTIFIER_NAME)
                            )
                        ),
                        b.sequence(
                            UNUSABLE, BEGINNING, WITH,
                            b.firstOf(
                                b.sequence(CURRENT, EDITION),
                                b.sequence(EDITION, IDENTIFIER_NAME),
                                b.sequence(NULL, EDITION)
                            )
                        )
                    )
                )
            )

            b.rule(MATERIALIZED_VIEW_QUERY_REWRITE_CLAUSE).define(
                b.firstOf(ENABLE, DISABLE),
                QUERY, REWRITE,
                b.optional(MATERIALIZED_VIEW_UNUSABLE_EDITIONS_CLAUSE)
            )

            b.rule(MATERIALIZED_VIEW_ATTRIBUTE).define(
                b.firstOf(
                    b.sequence(
                        ON, PREBUILT, TABLE,
                        b.optional(b.firstOf(
                            b.sequence(WITH, REDUCED, PRECISION),
                            b.sequence(WITHOUT, REDUCED, PRECISION)
                        ))
                    ),
                    b.sequence(
                        USING,
                        b.firstOf(
                            b.sequence(NO, INDEX),
                            b.sequence(
                                INDEX,
                                b.zeroOrMore(
                                    b.firstOf(
                                        INDEX_PHYSICAL_ATTRIBUTES_WITH_PCTFREE_CLAUSE,
                                        b.sequence(TABLESPACE, IDENTIFIER_NAME)
                                    )
                                )
                            )
                        )
                    ),
                    b.sequence(SEGMENT, CREATION, b.firstOf(IMMEDIATE, DEFERRED)),
                    b.firstOf(PARTITION_BY_RANGE, PARTITION_BY_HASH, PARTITION_BY_LIST, PARTITION_COMPOSITE),
                    SEGMENT_ATTRIBUTES_CLAUSE,
                    MATERIALIZED_VIEW_REFRESH,
                    b.sequence(BUILD, b.firstOf(IMMEDIATE, DEFERRED)),
                    b.firstOf(NOPARALLEL, b.sequence(PARALLEL, b.optional(INTEGER_LITERAL))),
                    MATERIALIZED_VIEW_EVALUATION_EDITION_CLAUSE,
                    b.sequence(b.firstOf(ENABLE, DISABLE), ON, QUERY, COMPUTATION),
                    MATERIALIZED_VIEW_QUERY_REWRITE_CLAUSE,
                    b.sequence(b.firstOf(ENABLE, DISABLE), CONCURRENT, REFRESH),
                    b.firstOf(CACHE, NOCACHE),
                    TABLE_COMPRESSION,
                    INMEMORY_TABLE_CLAUSE,
                    b.sequence(FOR, UPDATE),
                    ANNOTATIONS_CLAUSE
                )
            )

            b.rule(MATERIALIZED_VIEW_LOG_ATTRIBUTE).define(
                b.firstOf(
                    PHYSICAL_ATRIBUTES_CLAUSE,
                    b.sequence(TABLESPACE, IDENTIFIER_NAME),
                    LOGGING_CLAUSE,
                    b.firstOf(CACHE, NOCACHE),
                    b.firstOf(NOPARALLEL, b.sequence(PARALLEL, b.optional(INTEGER_LITERAL))),
                    b.firstOf(PARTITION_BY_RANGE, PARTITION_BY_HASH, PARTITION_BY_LIST, PARTITION_COMPOSITE)
                )
            )

            b.rule(MATERIALIZED_VIEW_LOG_WITH_CLAUSE).define(
                WITH,
                b.optional(
                    b.firstOf(
                        b.sequence(OBJECT, ID),
                        b.sequence(PRIMARY, KEY),
                        ROWID,
                        b.sequence(
                            SEQUENCE,
                            b.optional(
                                LPARENTHESIS,
                                IDENTIFIER_NAME,
                                b.zeroOrMore(COMMA, IDENTIFIER_NAME),
                                RPARENTHESIS
                            )
                        ),
                        b.sequence(COMMIT, SCN)
                    ),
                    b.zeroOrMore(
                        COMMA,
                        b.firstOf(
                            b.sequence(OBJECT, ID),
                            b.sequence(PRIMARY, KEY),
                            ROWID,
                            b.sequence(
                                SEQUENCE,
                                b.optional(
                                    LPARENTHESIS,
                                    IDENTIFIER_NAME,
                                    b.zeroOrMore(COMMA, IDENTIFIER_NAME),
                                    RPARENTHESIS
                                )
                            ),
                            b.sequence(COMMIT, SCN)
                        )
                    )
                ),
                b.optional(
                    LPARENTHESIS,
                    IDENTIFIER_NAME,
                    b.zeroOrMore(COMMA, IDENTIFIER_NAME),
                    RPARENTHESIS
                ),
                b.optional(b.firstOf(INCLUDING, EXCLUDING), NEW, VALUES)
            )

            b.rule(MATERIALIZED_VIEW_LOG_PURGE_CLAUSE).define(
                PURGE,
                b.firstOf(
                    b.sequence(IMMEDIATE, b.optional(b.firstOf(SYNCHRONOUS, ASYNCHRONOUS))),
                    // START WITH may stand alone (Oracle 26 parses `PURGE START WITH SYSDATE`, as documented).
                    b.sequence(
                        START, WITH, EXPRESSION,
                        b.optional(b.firstOf(b.sequence(NEXT, EXPRESSION), b.sequence(REPEAT, EXPRESSION)))),
                    b.sequence(NEXT, EXPRESSION),
                    b.sequence(REPEAT, EXPRESSION)
                )
            )

            val synchronousRefresh = b.sequence(FOR, SYNCHRONOUS, REFRESH, USING, UNIT_NAME)
            b.rule(MATERIALIZED_VIEW_LOG_REFRESH_CLAUSE).define(
                b.firstOf(
                    synchronousRefresh,
                    b.sequence(FOR, FAST, REFRESH)
                )
            )

            b.rule(CREATE_MATERIALIZED_VIEW_LOG).define(
                CREATE, MATERIALIZED, VIEW, LOG,
                b.optional(IF, NOT, EXISTS),
                ON, UNIT_NAME,
                b.optional(SHARING, EQUALS, b.firstOf(METADATA, NONE)),
                b.zeroOrMore(MATERIALIZED_VIEW_LOG_ATTRIBUTE),
                b.optional(MATERIALIZED_VIEW_LOG_WITH_CLAUSE),
                b.optional(MATERIALIZED_VIEW_LOG_PURGE_CLAUSE),
                b.optional(MATERIALIZED_VIEW_LOG_REFRESH_CLAUSE),
                b.optional(SEMICOLON)
            )

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/ALTER-MATERIALIZED-VIEW-LOG.html
            // Every group is optional (a bare `ALTER MATERIALIZED VIEW LOG ON t` succeeds) and they keep this order
            // (ORA-03048/ORA-03049 otherwise). The maintenance group repeats in any order; TABLESPACE is rejected
            // (ORA-12045). The ADD list is the CREATE WITH shape (keyword items, then one optional column list)
            // without COMMIT SCN (ORA-32418). A list ending in a bare keyword item may only be followed by NEW
            // VALUES (ORA-02000 at PURGE or FOR). FOR FAST REFRESH is rejected here (ORA-00922).
            val logItem = b.firstOf(
                b.sequence(OBJECT, ID), b.sequence(PRIMARY, KEY), ROWID, SEQUENCE)
            val logColumns = b.sequence(LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS)
            val newValues = b.sequence(b.firstOf(INCLUDING, EXCLUDING), NEW, VALUES)
            b.rule(ALTER_MATERIALIZED_VIEW_LOG).define(
                ALTER, MATERIALIZED, VIEW, LOG, b.optional(IF, EXISTS), b.optional(FORCE),
                ON, UNIT_NAME,
                b.zeroOrMore(b.firstOf(
                    PHYSICAL_ATRIBUTES_CLAUSE,
                    INDEX_PARALLEL_CLAUSE,
                    LOGGING_CLAUSE,
                    INDEX_ALLOCATE_EXTENT_CLAUSE,
                    INDEX_DEALLOCATE_UNUSED_CLAUSE,
                    INDEX_SHRINK_CLAUSE,
                    b.sequence(MOVE, SEGMENT_ATTRIBUTES_CLAUSE, b.optional(INDEX_PARALLEL_CLAUSE)),
                    CACHE,
                    NOCACHE)),
                b.optional(b.firstOf(
                    b.sequence(
                        ADD,
                        b.firstOf(
                            b.sequence(
                                logItem, b.zeroOrMore(COMMA, logItem),
                                b.firstOf(
                                    b.sequence(b.optional(COMMA), logColumns, b.optional(newValues)),
                                    newValues,
                                    b.nextNot(b.firstOf(PURGE, FOR)))),
                            b.sequence(logColumns, b.optional(newValues)))),
                    newValues)),
                b.optional(MATERIALIZED_VIEW_LOG_PURGE_CLAUSE),
                b.optional(synchronousRefresh),
                b.optional(SEMICOLON)
            )

            b.rule(CREATE_MATERIALIZED_VIEW).define(
                CREATE, MATERIALIZED, VIEW,
                b.optional(IF, NOT, EXISTS),
                UNIT_NAME,
                b.optional(OF, UNIT_NAME),
                b.optional(
                    LPARENTHESIS,
                    MATERIALIZED_VIEW_COLUMN_DEFINITION,
                    b.zeroOrMore(COMMA, MATERIALIZED_VIEW_COLUMN_DEFINITION),
                    RPARENTHESIS
                ),
                b.optional(DEFAULT, COLLATION, IDENTIFIER_NAME),
                b.zeroOrMore(MATERIALIZED_VIEW_ATTRIBUTE),
                AS,
                SELECT_EXPRESSION,
                b.optional(SEMICOLON)
            )

            b.rule(ALTER_MATERIALIZED_VIEW).define(
                ALTER, MATERIALIZED, VIEW, b.optional(IF, EXISTS),
                b.nextNot(LOG, b.firstOf(ON, FORCE)), UNIT_NAME,
                b.nextNot(b.firstOf(SEMICOLON, DIVISION, EOF)),
                b.zeroOrMore(b.firstOf(
                    PHYSICAL_ATRIBUTES_CLAUSE,
                    TABLE_COMPRESSION,
                    INMEMORY_TABLE_CLAUSE,
                    INDEX_PARALLEL_CLAUSE,
                    LOGGING_CLAUSE,
                    INDEX_ALLOCATE_EXTENT_CLAUSE,
                    INDEX_DEALLOCATE_UNUSED_CLAUSE,
                    INDEX_SHRINK_CLAUSE,
                    CACHE,
                    NOCACHE)),
                b.optional(USING, INDEX, b.oneOrMore(b.firstOf(b.sequence(INITRANS, INTEGER_LITERAL), INDEX_STORAGE_CLAUSE))),
                b.optional(MATERIALIZED_VIEW_REFRESH),
                b.optional(MATERIALIZED_VIEW_EVALUATION_EDITION_CLAUSE),
                b.optional(b.firstOf(ENABLE, DISABLE), ON, QUERY, COMPUTATION),
                b.optional(b.firstOf(
                    MATERIALIZED_VIEW_QUERY_REWRITE_CLAUSE,
                    b.sequence(b.firstOf(ENABLE, DISABLE), CONCURRENT, REFRESH),
                    COMPILE,
                    b.sequence(CONSIDER, FRESH))),
                b.optional(ANNOTATIONS_CLAUSE),
                b.optional(SEMICOLON)
            )

            b.rule(VIEW_COLUMN_DEFINITION).define(
                b.firstOf(
                    OUT_OF_LINE_CONSTRAINT,
                    b.sequence(
                        IDENTIFIER_NAME,
                        b.optional(b.firstOf(VISIBLE, INVISIBLE)),
                        b.optional(ANNOTATIONS_CLAUSE),
                        b.zeroOrMore(INLINE_CONSTRAINT)
                    )
                )
            )

            b.rule(OBJECT_VIEW_CLAUSE).define(
                OF, UNIT_NAME,
                b.firstOf(
                    b.sequence(
                        WITH, OBJECT, b.firstOf(IDENTIFIER_KEYWORD, ID, OID),
                        b.firstOf(
                            DEFAULT,
                            b.sequence(
                                LPARENTHESIS,
                                EXPRESSION,
                                b.zeroOrMore(COMMA, EXPRESSION),
                                RPARENTHESIS
                            )
                        )
                    ),
                    b.sequence(UNDER, UNIT_NAME)
                ),
                b.optional(
                    LPARENTHESIS,
                    b.firstOf(
                        OUT_OF_LINE_CONSTRAINT,
                        b.sequence(IDENTIFIER_NAME, b.zeroOrMore(INLINE_CONSTRAINT))
                    ),
                    b.zeroOrMore(
                        COMMA,
                        b.firstOf(
                            OUT_OF_LINE_CONSTRAINT,
                            b.sequence(IDENTIFIER_NAME, b.zeroOrMore(INLINE_CONSTRAINT))
                        )
                    ),
                    RPARENTHESIS
                )
            )

            b.rule(XMLTYPE_VIEW_CLAUSE).define(
                OF, XMLTYPE,
                b.optional(XMLSCHEMA_SPEC),
                WITH, OBJECT, b.firstOf(IDENTIFIER_KEYWORD, ID, OID),
                b.firstOf(
                    DEFAULT,
                    b.sequence(
                        LPARENTHESIS,
                        EXPRESSION,
                        b.zeroOrMore(COMMA, EXPRESSION),
                        RPARENTHESIS
                    )
                )
            )

            b.rule(XMLSCHEMA_SPEC).define(
                XMLSCHEMA,
                b.firstOf(STRING_LITERAL, IDENTIFIER_NAME),
                ELEMENT,
                b.firstOf(
                    b.sequence(
                        b.firstOf(STRING_LITERAL, IDENTIFIER_NAME),
                        PlSqlPunctuator.HASH,
                        b.firstOf(STRING_LITERAL, IDENTIFIER_NAME)
                    ),
                    b.firstOf(STRING_LITERAL, IDENTIFIER_NAME)
                ),
                b.optional(STORE, ALL, VARRAYS, AS, b.firstOf(LOBS, TABLES)),
                b.optional(b.firstOf(ALLOW, DISALLOW), NONSCHEMA),
                b.optional(b.firstOf(ALLOW, DISALLOW), ANYSCHEMA)
            )

            b.rule(CREATE_VIEW).define(
                CREATE,
                b.optional(OR, REPLACE),
                b.optional(b.optional(NO), FORCE),
                b.optional(
                    b.firstOf(
                        EDITIONING,
                        b.sequence(EDITIONABLE, b.optional(EDITIONING)),
                        NONEDITIONABLE
                    )
                ),
                b.optional(JSON, COLLECTION),
                VIEW,
                b.optional(IF, NOT, EXISTS),
                UNIT_NAME,
                b.optional(
                    SHARING,
                    EQUALS,
                    b.firstOf(METADATA, DATA, b.sequence(EXTENDED, DATA), NONE)
                ),
                b.optional(
                    b.firstOf(
                        b.sequence(
                            LPARENTHESIS,
                            VIEW_COLUMN_DEFINITION,
                            b.zeroOrMore(COMMA, VIEW_COLUMN_DEFINITION),
                            RPARENTHESIS
                        ),
                        OBJECT_VIEW_CLAUSE,
                        XMLTYPE_VIEW_CLAUSE
                    )
                ),
                b.optional(DEFAULT, COLLATION, IDENTIFIER_NAME),
                b.optional(BEQUEATH, b.firstOf(CURRENT_USER, DEFINER)),
                b.optional(ANNOTATIONS_CLAUSE),
                AS,
                SELECT_EXPRESSION,
                b.optional(VIEW_RESTRICTION_CLAUSE),
                b.optional(b.firstOf(CONTAINER_MAP, CONTAINERS_DEFAULT)),
                schemaElementTerminator(b)
            )

            b.rule(TYPE_ATTRIBUTE).define(IDENTIFIER_NAME, DATATYPE, b.optional(DATATYPE_NULL_CONSTRAINT))

            b.rule(INHERITANCE_CLAUSE).define(b.oneOrMore(b.optional(NOT), b.firstOf(OVERRIDING, FINAL, INSTANTIABLE)))

            b.rule(TYPE_SUBPROGRAM).define(
                    b.optional(INHERITANCE_CLAUSE),
                    b.firstOf(MEMBER, STATIC),
                    b.firstOf(PROCEDURE_DECLARATION, FUNCTION_DECLARATION))

            b.rule(TYPE_CONSTRUCTOR).define(
                    b.optional(FINAL),
                    b.optional(INSTANTIABLE),
                    CONSTRUCTOR, FUNCTION, IDENTIFIER_NAME,
                    b.optional(
                            LPARENTHESIS,
                            b.optional(SELF, IN, OUT, DATATYPE, COMMA),
                            b.oneOrMore(PARAMETER_DECLARATION, b.optional(COMMA)),
                            RPARENTHESIS),
                    RETURN, SELF, AS, RESULT,
                    b.optional(b.firstOf(IS, AS), b.optional(DECLARE_SECTION), STATEMENTS_SECTION))

            b.rule(MAP_ORDER_FUNCTION).define(
                    b.firstOf(MAP, ORDER),
                    MEMBER, FUNCTION_DECLARATION)

            b.rule(TYPE_ELEMENT_SPEC).define(
                    b.optional(INHERITANCE_CLAUSE),
                    b.firstOf(TYPE_SUBPROGRAM, TYPE_CONSTRUCTOR, MAP_ORDER_FUNCTION))

            b.rule(OBJECT_TYPE_DEFINITION).define(
                b.firstOf(
                    b.sequence(b.firstOf(IS, AS), OBJECT),
                    b.sequence(UNDER, UNIT_NAME)
                ),
                LPARENTHESIS,
                b.optional(b.firstOf(DEPRECATE_PRAGMA, SUPPRESSES_WARNING_6009_PRAGMA), COMMA),
                b.oneOrMore(
                    b.firstOf(TYPE_ELEMENT_SPEC, TYPE_ATTRIBUTE),
                    b.optional(COMMA),
                    b.optional(b.firstOf(DEPRECATE_PRAGMA, SUPPRESSES_WARNING_6009_PRAGMA), b.optional(COMMA))
                ),
                RPARENTHESIS,
                b.zeroOrMore(b.firstOf(
                    b.sequence(b.optional(NOT), b.firstOf(FINAL, INSTANTIABLE)),
                    PERSISTABLE_CLAUSE))
            )

            b.rule(PERSISTABLE_CLAUSE).define(b.optional(NOT), PERSISTABLE)

            val typeProperties = b.zeroOrMore(b.firstOf(
                    b.sequence(AUTHID, b.firstOf(CURRENT_USER, DEFINER)),
                    b.sequence(DEFAULT, COLLATION, USING_NLS_COMP),
                    ACCESSIBLE_BY_CLAUSE))
            val collectionElementSpec = b.sequence(
                LPARENTHESIS, DATATYPE, b.optional(DATATYPE_NULL_CONSTRAINT), RPARENTHESIS, b.optional(PERSISTABLE_CLAUSE))
            val typeDefinition = b.firstOf(
                    OBJECT_TYPE_DEFINITION,
                    b.sequence(
                            b.firstOf(IS, AS),
                            b.firstOf(
                                    b.sequence(TABLE, OF, collectionElementSpec),
                                    b.sequence(
                                        b.firstOf(VARRAY, b.sequence(b.optional(VARYING), ARRAY)),
                                        LPARENTHESIS, b.firstOf(INTEGER_LITERAL, OBJECT_REFERENCE), RPARENTHESIS,
                                        OF, collectionElementSpec),
                                    VARRAY_TYPE_DEFINITION,
                                    NESTED_TABLE_DEFINITION)))

            b.rule(CREATE_TYPE).define(
                    CREATE, b.optional(OR, REPLACE), b.optional(b.firstOf(EDITIONABLE, NONEDITIONABLE)),
                    TYPE, b.optional(IF, NOT, EXISTS), UNIT_NAME,
                    b.optional(SHARING, EQUALS, b.firstOf(METADATA, NONE)),
                    b.firstOf(
                        WRAPPED_SOURCE_CLAUSE,
                        b.sequence(
                            b.optional(b.firstOf(
                                b.sequence(FORCE, b.optional(OID, CHARACTER_LITERAL)),
                                b.sequence(OID, CHARACTER_LITERAL, b.optional(FORCE)))),
                            typeProperties,
                            b.optional(typeDefinition),
                            b.optional(SEMICOLON))))

            // https://docs.oracle.com/en/database/oracle/oracle-database/26/lnpls/ALTER-TYPE-statement.html
            // Oracle 26 parses the evolution clauses as a type specification, so object existence,
            // type kind (MODIFY LIMIT on an object type), duplicate or conflicting options and
            // invalid evolutions fail only afterwards (ORA-04043, ORA-22324, ORA-02342, ORA-22344).
            val typeFinality = b.oneOrMore(b.optional(NOT), b.firstOf(INSTANTIABLE, FINAL))
            // ADD/MODIFY need a datatype and DROP rejects one (PLS-00103), despite the diagram.
            val attributeDefinition = b.firstOf(
                    b.sequence(b.firstOf(ADD, MODIFY), ATTRIBUTE, b.firstOf(
                            b.sequence(LPARENTHESIS, TYPE_ATTRIBUTE, b.zeroOrMore(COMMA, TYPE_ATTRIBUTE), RPARENTHESIS),
                            TYPE_ATTRIBUTE)),
                    b.sequence(DROP, ATTRIBUTE, b.firstOf(
                            b.sequence(LPARENTHESIS, IDENTIFIER_NAME, b.zeroOrMore(COMMA, IDENTIFIER_NAME), RPARENTHESIS),
                            IDENTIFIER_NAME)))
            // Constructors are accepted too, and pragmas may follow a method as in CREATE TYPE.
            val methodSpec = b.sequence(b.firstOf(ADD, DROP), TYPE_ELEMENT_SPEC)
            val collectionClause = b.sequence(MODIFY, b.firstOf(
                    b.sequence(LIMIT, EXPRESSION),
                    b.sequence(ELEMENT, TYPE, DATATYPE, b.optional(DATATYPE_NULL_CONSTRAINT))))
            val dependentHandling = b.firstOf(
                    INVALIDATE,
                    b.sequence(
                            CASCADE,
                            b.optional(b.firstOf(
                                    b.sequence(b.optional(NOT), INCLUDING, TABLE, DATA),
                                    b.sequence(CONVERT, TO, SUBSTITUTABLE))),
                            b.optional(b.optional(FORCE), EXCEPTIONS_CLAUSE)))

            // Attribute and method changes are comma-separated lists that cannot be mixed (PLS-00103).
            b.rule(ALTER_TYPE).define(
                    ALTER, TYPE, b.optional(IF, EXISTS), UNIT_NAME,
                    b.firstOf(
                            EDITIONABLE,
                            NONEDITIONABLE,
                            TYPE_COMPILE_CLAUSE,
                            b.sequence(REPLACE, b.optional(FORCE), typeProperties, typeDefinition),
                            RESET,
                            b.sequence(
                                    b.firstOf(
                                            typeFinality,
                                            b.sequence(attributeDefinition, b.zeroOrMore(COMMA, attributeDefinition)),
                                            b.sequence(methodSpec, b.zeroOrMore(COMMA, b.firstOf(
                                                    methodSpec, DEPRECATE_PRAGMA, SUPPRESSES_WARNING_6009_PRAGMA))),
                                            collectionClause),
                                    b.optional(dependentHandling))),
                    b.optional(SEMICOLON))

            b.rule(CREATE_TYPE_BODY).define(
                    CREATE, b.optional(OR, REPLACE), b.optional(b.firstOf(EDITIONABLE, NONEDITIONABLE)),
                    TYPE, BODY, UNIT_NAME,
                    b.firstOf(
                        WRAPPED_SOURCE_CLAUSE,
                        b.sequence(
                            b.firstOf(IS, AS),
                            b.oneOrMore(b.firstOf(TYPE_SUBPROGRAM, TYPE_CONSTRUCTOR, MAP_ORDER_FUNCTION), b.optional(COMMA)),
                            END, b.optional(SEMICOLON))))

            b.rule(ANONYMOUS_BLOCK).define(BLOCK_STATEMENT)

            b.rule(COMPILATION_UNIT).define(b.firstOf(
                    ANONYMOUS_BLOCK,
                    CREATE_PROCEDURE,
                    CREATE_FUNCTION,
                    CREATE_PACKAGE,
                    CREATE_PACKAGE_BODY,
                    CREATE_MATERIALIZED_VIEW_LOG,
                    CREATE_MATERIALIZED_VIEW,
                    CREATE_VIEW,
                    CREATE_TRIGGER,
                    CREATE_TYPE_BODY,
                    CREATE_TYPE,
                    PROCEDURE_DECLARATION,
                    FUNCTION_DECLARATION))
        }
    }
}
