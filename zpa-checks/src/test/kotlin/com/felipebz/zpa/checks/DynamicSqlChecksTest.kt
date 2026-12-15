//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.api.project.ProjectExternalContext
import com.felipebz.zpa.api.project.ProjectExternalMetadata
import com.felipebz.zpa.api.project.ProjectIdentifier
import com.felipebz.zpa.checks.verifier.PlSqlCheckVerifier
import org.junit.jupiter.api.Test

/** The checks that also visit the SQL text of dynamic statements, on fixtures written as dynamic statements. */
@OptIn(ZpaExperimentalApi::class)
class DynamicSqlChecksTest : BaseCheckTest() {

    private fun verify(fixture: String, check: PlSqlCheck) = PlSqlCheckVerifier.verify(getPath("dynamic_sql/$fixture"), check)

    /** For a fixture that creates its tables: the sources' tables are read in the unit's schema. */
    private fun verifyWithSchema(fixture: String, check: PlSqlCheck) = PlSqlCheckVerifier.verifyWithExternalContext(
        getPath("dynamic_sql/$fixture"), check, ProjectExternalContext.of(ProjectExternalMetadata.none(), ProjectIdentifier.fromSource("APP"))
    )

    @Test
    fun addParenthesesInNestedExpression() = verify("add_parentheses_in_nested_expression.sql", AddParenthesesInNestedExpressionCheck())

    @Test
    fun characterDatatypeUsage() = verify("character_datatype_usage.sql", CharacterDatatypeUsageCheck())

    @Test
    fun columnsShouldHaveTableName() = verify("columns_should_have_table_name.sql", ColumnsShouldHaveTableNameCheck())

    @Test
    fun comparisonWithBoolean() = verify("comparison_with_boolean.sql", ComparisonWithBooleanCheck())

    @Test
    fun comparisonWithNull() = verify("comparison_with_null.sql", ComparisonWithNullCheck())

    @Test
    fun comparisonWithNullInVariable() = verify("comparison_with_null_in_variable.sql", ComparisonWithNullCheck())

    @Test
    fun concatenationWithNull() = verify("concatenation_with_null.sql", ConcatenationWithNullCheck())

    @Test
    fun duplicatedValueInIn() = verify("duplicated_value_in_in.sql", DuplicatedValueInInCheck())

    @Test
    fun identicalExpression() = verify("identical_expression.sql", IdenticalExpressionCheck())

    @Test
    fun implicitColumnConversion() = verifyWithSchema("implicit_column_conversion.sql", ImplicitColumnConversionCheck())

    @Test
    fun inequalityUsage() = verify("inequality_usage.sql", InequalityUsageCheck())

    @Test
    fun insertWithoutColumns() = verify("insert_without_columns.sql", InsertWithoutColumnsCheck())

    @Test
    fun notASelectedExpression() = verify("not_a_selected_expression.sql", NotASelectedExpressionCheck())

    @Test
    fun notInWithNull() = verify("not_in_with_null.sql", NotInWithNullCheck())

    @Test
    fun nullTestOnNotNullColumn() = verifyWithSchema("null_test_on_not_null_column.sql", NullTestOnNotNullColumnCheck())

    @Test
    fun nvlWithNullParameter() = verify("nvl_with_null_parameter.sql", NvlWithNullParameterCheck())

    @Test
    fun outerJoinDiscardedByCondition() = verify("outer_join_discarded_by_condition.sql", OuterJoinDiscardedByConditionCheck())

    @Test
    fun sameCondition() = verify("same_condition.sql", SameConditionCheck())

    @Test
    fun selectAllColumns() = verify("select_all_columns.sql", SelectAllColumnsCheck())

    @Test
    fun selectWithRownumAndOrderBy() = verify("select_with_rownum_and_order_by.sql", SelectWithRownumAndOrderByCheck())

    @Test
    fun sequenceNextvalInConditionalResult() = verify("sequence_nextval_in_conditional_result.sql", SequenceNextvalInConditionalResultCheck())

    @Test
    fun toCharInOrderBy() = verify("to_char_in_order_by.sql", ToCharInOrderByCheck())

    @Test
    fun toDateWithoutFormat() = verify("to_date_without_format.sql", ToDateWithoutFormatCheck())

    @Test
    fun unnecessaryAliasInQuery() = verify("unnecessary_alias_in_query.sql", UnnecessaryAliasInQueryCheck())

    @Test
    fun unnecessaryLike() = verify("unnecessary_like.sql", UnnecessaryLikeCheck())

    @Test
    fun uselessParenthesis() = verify("useless_parenthesis.sql", UselessParenthesisCheck())
}
