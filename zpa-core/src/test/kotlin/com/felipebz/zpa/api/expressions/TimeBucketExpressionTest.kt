//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.expressions

import com.felipebz.flr.tests.Assertions.assertThat
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.SingleRowSqlFunctionsGrammar
import com.felipebz.zpa.api.RuleTest
import org.junit.jupiter.api.Test
import org.assertj.core.api.Assertions.assertThat as assertThatAst

class TimeBucketExpressionTest : RuleTest() {

    @Test
    fun matchesTimeBucket() {
        setRootRule(PlSqlGrammar.EXPRESSION)
        listOf(
            "time_bucket(d, interval '5' year, date '2000-01-01', start)",
            "time_bucket(d, interval '5' year, date '2000-01-01', end)",
            "time_bucket(d, interval '5' year, date '2000-01-01' on overflow round)",
            "time_bucket(d, interval '5' year, date '2000-01-01' on overflow error)",
            "time_bucket(d, interval '5' year, date '2000-01-01' last day of month)",
            "time_bucket(d, interval '5' year, date '2000-01-01', start on overflow round)",
            "time_bucket(d, interval '5' year, date '2000-01-01', end last day of month)",
        ).forEach { assertThat(p).describedAs(it).matches(it) }
        listOf(
            "time_bucket(d, interval '5' year, date '2000-01-01', start, on overflow round)",
            "time_bucket(d, interval '5' year, date '2000-01-01' on overflow round, start)",
            "time_bucket(d, interval '5' year, date '2000-01-01' on overflow)",
            "time_bucket(d, interval '5' year, date '2000-01-01' last day)",
            "time_bucket(d, interval '5' year, date '2000-01-01', start end)",
            "time_bucket(d, interval '5' year, date '2000-01-01', start last day of month on overflow round)",
            "other(1, 2, 3, start)",
            "other(1, 2, 3 on overflow round)",
        ).forEach { assertThat(p).describedAs(it).notMatches(it) }
    }

    @Test
    fun keepsACallWithoutKeywordArgumentsGeneric() {
        setRootRule(PlSqlGrammar.EXPRESSION)
        listOf("time_bucket(d, 'P1Y', o)", "pkg.time_bucket(a)", "time_bucket", "t.time_bucket").forEach {
            assertThat(p).describedAs(it).matches(it)
            assertThatAst(p.parse(it).hasDescendant(SingleRowSqlFunctionsGrammar.TIME_BUCKET_EXPRESSION)).describedAs(it).isFalse()
        }
    }
}
