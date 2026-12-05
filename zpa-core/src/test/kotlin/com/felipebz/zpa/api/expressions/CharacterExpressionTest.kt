//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.expressions

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.tests.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.RuleTest
import com.felipebz.zpa.api.SingleRowSqlFunctionsGrammar
import org.assertj.core.api.Assertions.assertThat as assertThatAst

class CharacterExpressionTest : RuleTest() {

    @BeforeEach
    fun init() {
        setRootRule(PlSqlGrammar.EXPRESSION)
    }

    @Test
    fun matchesTranslateUsingCharacterSet() {
        assertThat(p).matches("translate(foo using char_cs)")
        assertThat(p).matches("translate(foo using nchar_cs)")
    }

    @Test
    fun matchesValidateConversion() {
        assertThat(p).matches("validate_conversion(foo as number)")
        assertThat(p).matches("validate_conversion(foo as date, 'yyyy-mm-dd')")
        assertThat(p).matches("validate_conversion(foo as date, 'dd-mon-yyyy', 'nls_date_language=english')")
    }

    @Test
    fun doesNotMatchValidateConversionWithAFourthArgument() {
        assertThat(p).notMatches("validate_conversion(foo as date, 'dd-mon-yyyy', 'nls_date_language=english', 1)")
    }

    @Test
    fun matchesIntervalQualifierAfterParenthesizedExpression() {
        assertThat(p).matches("(a - b) year to month")
        assertThat(p).matches("(a - b) day to second")
    }

    @Test
    fun matchesSimpleConcatenation() {
        assertThat(p).matches("'a'||'b'")
    }

    @Test
    fun matchesMultipleConcatenation() {
        assertThat(p).matches("'a'||'b'||'c'")
    }

    @Test
    fun matchesVariableConcatenation() {
        assertThat(p).matches("var||var")
    }

    @Test
    fun matchesFunctionCallConcatenation() {
        assertThat(p).matches("func(var)||func(var)")
    }

    @Test
    fun matchesHostVariableConcatenation() {
        assertThat(p).matches(":var||:var")
    }

    @Test
    fun matchesIndicatorVariableConcatenation() {
        assertThat(p).matches(":var:indicator||:var:indicator")
    }

    @Test
    fun matchesReplace() {
        assertThat(p).matches("replace(var, 'x', 'y')")
    }

    @Test
    fun matchesChrUsingNationalCharacterSet() {
        assertThat(p).matches("chr(196 using nchar_cs)")
        assertThat(p).matches("CHR (196 USING NCHAR_CS)")
        assertThat(p).matches("chr(196 using char_cs)")
        assertThat(p).matches("chr(a + 1 using nchar_cs)")
        assertThat(p).matches("chr(abs(-196) using nchar_cs)")
        assertThat(p).matches("chr((select 196 from dual) using nchar_cs)")
        assertThat(p).matches("chr(case when x = 1 then 65 else 66 end using nchar_cs)")
        assertThat(p).matches("chr(:n using nchar_cs) || 'x'")
        assertThat(p).matches("nvl(chr(196 using nchar_cs), 'a')")
    }

    @Test
    fun keepsOrdinaryChrAndNchrCallsGeneric() {
        assertThat(p).matches("chr(196)")
        assertThat(p).matches("nchr(187)")
        assertThat(p).matches("pkg.chr(196)")
        assertThat(p).matches("pkg.chr(a, b)")
        assertThat(p).matches("chr(a, b)")
        assertThat(p).matches("chr")
    }

    @Test
    fun rejectsMalformedChrUsing() {
        assertThat(p).notMatches("chr(196 using)")
        assertThat(p).notMatches("chr(196 using nchar_cs using nchar_cs)")
        assertThat(p).notMatches("chr(196 using nchar_cs, 1)")
        assertThat(p).notMatches("chr(196, 1 using nchar_cs)")
        assertThat(p).notMatches("chr(using nchar_cs)")
        assertThat(p).notMatches("chr(196 nchar_cs)")
        assertThat(p).notMatches("nchr(187 using nchar_cs)")
        assertThat(p).notMatches("nchr(187 using char_cs)")
        assertThat(p).notMatches("pkg.chr(196 using nchar_cs)")
    }

    @Test
    fun buildsChrUsingNode() {
        val node = p.parse("chr(196 using nchar_cs)").getFirstDescendant(SingleRowSqlFunctionsGrammar.CHR_USING_EXPRESSION)
        assertThatAst(node.children.map { it.tokenOriginalValue }).containsExactly("chr", "(", "196", "using", "nchar_cs", ")")
        assertThatAst(p.parse("chr(196)").getDescendants(SingleRowSqlFunctionsGrammar.CHR_USING_EXPRESSION)).isEmpty()
        assertThatAst(p.parse("nchr(187)").getDescendants(SingleRowSqlFunctionsGrammar.CHR_USING_EXPRESSION)).isEmpty()
    }

    private fun shape(node: AstNode): String =
        if (node.type === PlSqlGrammar.CONCATENATION_EXPRESSION || node.type === PlSqlGrammar.ADDITIVE_EXPRESSION || node.type === PlSqlGrammar.MULTIPLICATIVE_EXPRESSION) {
            "${node.type}[" + node.children.joinToString(", ", transform = ::shape) + "]"
        } else {
            node.tokens.joinToString("") { it.originalValue }
        }

    private fun shape(text: String) =
        shape(p.parse(text).getFirstDescendant(PlSqlGrammar.CONCATENATION_EXPRESSION, PlSqlGrammar.ADDITIVE_EXPRESSION))

    @Test
    fun concatenationAndAdditionShareOnePrecedenceFromLeftToRight() {
        assertThatAst(shape("'a' || 1 + 2")).isEqualTo("CONCATENATION_EXPRESSION['a', ||, 1, +, 2]")
        assertThatAst(shape("'1' || 2 + 3")).isEqualTo("CONCATENATION_EXPRESSION['1', ||, 2, +, 3]")
        assertThatAst(shape("1 + 2 || 'a'")).isEqualTo("CONCATENATION_EXPRESSION[ADDITIVE_EXPRESSION[1, +, 2], ||, 'a']")
        assertThatAst(shape("10 - 2 || 3")).isEqualTo("CONCATENATION_EXPRESSION[ADDITIVE_EXPRESSION[10, -, 2], ||, 3]")
        assertThatAst(shape("'x' || 2 * 3")).isEqualTo("CONCATENATION_EXPRESSION['x', ||, MULTIPLICATIVE_EXPRESSION[2, *, 3]]")
        assertThatAst(shape("1 || 2 + 3 || 4 - 5")).isEqualTo("CONCATENATION_EXPRESSION[1, ||, 2, +, 3, ||, 4, -, 5]")
        // A unary sign keeps its higher precedence.
        assertThatAst(shape("'a' || - 1")).isEqualTo("CONCATENATION_EXPRESSION['a', ||, -1]")
    }

    @Test
    fun aRunOfOnlyConcatenationsOrOnlyAdditionsKeepsItsNode() {
        assertThatAst(shape("a || b || c")).isEqualTo("CONCATENATION_EXPRESSION[a, ||, b, ||, c]")
        assertThatAst(shape("a + b - c")).isEqualTo("ADDITIVE_EXPRESSION[a, +, b, -, c]")
        assertThatAst(p.parse("a + b").getDescendants(PlSqlGrammar.CONCATENATION_EXPRESSION)).isEmpty()
    }

    @Test
    fun concatenationAndAdditionShareOnePrecedenceInPlSql() {
        setRootRule(PlSqlGrammar.FILE_INPUT)
        assertThatAst(shape("declare v varchar2(10); begin v := 'a' || 1 + 2; end;"))
            .isEqualTo("CONCATENATION_EXPRESSION['a', ||, 1, +, 2]")
    }
}
