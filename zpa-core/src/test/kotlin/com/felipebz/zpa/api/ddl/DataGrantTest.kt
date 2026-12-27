//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.ddl

import com.felipebz.flr.tests.Assertions.assertThat
import com.felipebz.zpa.api.DdlGrammar
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.RuleTest
import com.felipebz.zpa.api.SqlPlusGrammar
import org.junit.jupiter.api.Test
import org.assertj.core.api.Assertions.assertThat as assertThatAst

class DataGrantTest : RuleTest() {

    @Test
    fun matchesCreateDataGrant() {
        setRootRule(DdlGrammar.CREATE_DATA_GRANT)
        listOf(
            "create data grant g as select on t to r;",
            "create or replace data grant sec.g as select on sec.t where owner = ctx.username to r",
            "create data grant if not exists g as select on t to r",
            "create data grant g as select (a, b), update (all columns except c), insert, delete on t to r, s",
            "create data grant g as select on t where exists (select 1 from u) to \"R\"",
            "create data grant g as select on t to r start time systimestamp end time systimestamp + 1;",
            "create data grant g as select on t to r end time timestamp '2031-01-01 00:00:00'",
        ).forEach { assertThat(p).describedAs(it).matches(it) }
        listOf(
            "create or replace data grant if not exists g as select on t to r",
            "create data grant g select on t to r",
            "create data grant g as select on t",
            "create data grant g as select t to r",
            "create data grant g as all on t to r",
            "create data grant g as select () on t to r",
            "create data grant g as select (all columns) on t to r",
            "create data grant g as select on t, u to r",
            "create data grant g as select on t to a.b",
            "create data grant g as select on t to r where a = 1",
            "create data grant g as select on t to r end time systimestamp start time systimestamp",
        ).forEach { assertThat(p).describedAs(it).notMatches(it) }
    }

    @Test
    fun matchesCreateDataRole() {
        setRootRule(DdlGrammar.CREATE_DATA_ROLE)
        listOf(
            "create data role r;",
            "create or replace data role r",
            "create data role if not exists r enabled",
            "create data role r disabled;",
            "create data role r mapped to 'AZURE_ROLE=clerk';",
        ).forEach { assertThat(p).describedAs(it).matches(it) }
        listOf(
            "create or replace data role if not exists r",
            "create data role a.r",
            "create data role a, b",
            "create data role r mapped to x",
            "create data role r mapped 'x'",
            "create data role r mapped to 'x' enabled",
            "create data role r enabled disabled",
            "create data role r enable",
            "create data role r identified by x",
        ).forEach { assertThat(p).describedAs(it).notMatches(it) }
    }

    @Test
    fun matchesSetUseDataGrantsOnly() {
        setRootRule(DdlGrammar.SET_USE_DATA_GRANTS_ONLY)
        listOf(
            "set use data grants only on t;",
            "set use data grants only on sec.t enabled;",
            "set use data grants only\n  on t disabled",
        ).forEach { assertThat(p).describedAs(it).matches(it) }
        listOf(
            "set use data grants only",
            "set use data grants on t",
            "set use data grants only t",
            "set use data grants only on t enable",
            "set use data grants only on t, u",
        ).forEach { assertThat(p).describedAs(it).notMatches(it) }
    }

    @Test
    fun setUseDataGrantsOnlyIsNotASqlPlusCommand() {
        setRootRule(PlSqlGrammar.FILE_INPUT)
        val file = p.parse("set use data grants only on t;\nset use data grants only\n  on t enabled;\nset define off\n")
        assertThatAst(file.getDescendants(DdlGrammar.SET_USE_DATA_GRANTS_ONLY)).hasSize(2)
        assertThatAst(file.getDescendants(SqlPlusGrammar.SQLPLUS_COMMAND)).hasSize(1)
        assertThat(p).notMatches("set use data grants on t;")
    }
}
