//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.sql

import com.felipebz.flr.tests.Assertions.assertThat
import com.felipebz.zpa.api.DmlGrammar
import com.felipebz.zpa.api.RuleTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.assertj.core.api.Assertions.assertThat as assertThatAst

class JoinClauseTest : RuleTest() {

    @BeforeEach
    fun init() {
        setRootRule(DmlGrammar.JOIN_CLAUSE)
    }

    @Test
    fun matchesSimpleJoin() {
        assertThat(p).matches("foo join bar on foo.a = bar.a")
    }

    @Test
    fun matchesSimpleJoinInParenthesis() {
        assertThat(p).matches("(foo join bar on foo.a = bar.a)")
    }

    @Test
    fun matchesSimpleJoinWithTableAlias() {
        assertThat(p).matches("foo f join bar b on f.a = b.a")
    }

    @Test
    fun matchesInnerJoin() {
        assertThat(p).matches("foo inner join bar on foo.a = bar.a")
    }

    @Test
    fun matchesInnerJoinWithTableAlias() {
        assertThat(p).matches("foo f inner join bar b on f.a = b.a")
    }

    @Test
    fun matchesJoinWithUsing() {
        assertThat(p).matches("foo join bar using (a)")
    }

    @Test
    fun matchesJoinWithUsingWithTableAlias() {
        assertThat(p).matches("foo f join bar b using (a)")
    }


    @Test
    fun matchesInnerJoinWithUsing() {
        assertThat(p).matches("foo inner join bar using (a)")
    }

    @Test
    fun matchesInnerJoinWithUsingWithTableAlias() {
        assertThat(p).matches("foo f inner join bar n using (a)")
    }

    @Test
    fun matchesJoinWithUsingAndMultipleColumns() {
        assertThat(p).matches("foo join bar using (a, b, c)")
    }

    @Test
    fun matchesCrossJoin() {
        assertThat(p).matches("foo cross join bar")
    }

    @Test
    fun matchesCrossJoinWithTableAlias() {
        assertThat(p).matches("foo f cross join ba br")
    }

    @Test
    fun matchesNaturalJoin() {
        assertThat(p).matches("foo natural join bar")
    }

    @Test
    fun matchesNaturalJoinWithTableAlias() {
        assertThat(p).matches("foo f natural join bar b")
    }

    @Test
    fun matchesNaturalInnerJoin() {
        assertThat(p).matches("foo natural inner join bar")
    }

    @Test
    fun matchesFullJoin() {
        assertThat(p).matches("foo full join bar on foo.a = bar.a")
    }

    @Test
    fun matchesFullJoinWithTableAlias() {
        assertThat(p).matches("foo f full join bar b on f.a = b.a")
    }

    @Test
    fun matchesFullJoinWithUsing() {
        assertThat(p).matches("foo full join bar using (a)")
    }

    @Test
    fun matchesFullJoinWithUsingWithTableAlias() {
        assertThat(p).matches("foo f full join bar b using (a)")
    }

    @Test
    fun matchesFullJoinWithUsingMultipleColumns() {
        assertThat(p).matches("foo full join bar using (a, b, c)")
    }

    @Test
    fun matchesFullOuterJoin() {
        assertThat(p).matches("foo full outer join bar on foo.a = bar.a")
    }

    @Test
    fun matchesRightJoin() {
        assertThat(p).matches("foo right join bar on foo.a = bar.a")
    }

    @Test
    fun matchesRightJoinWithTableAlias() {
        assertThat(p).matches("foo f right join bar b on f.a = b.a")
    }

    @Test
    fun matchesRightOuterJoin() {
        assertThat(p).matches("foo right outer join bar on foo.a = bar.a")
    }

    @Test
    fun matchesLeftJoin() {
        assertThat(p).matches("foo left join bar on foo.a = bar.a")
    }

    @Test
    fun matchesLeftJoinWithTableAlias() {
        assertThat(p).matches("foo f left join bar b on f.a = b.a")
    }

    @Test
    fun matchesLeftOuterJoin() {
        assertThat(p).matches("foo left outer join bar on foo.a = bar.a")
    }

    @Test
    fun matchesNaturalFullJoin() {
        assertThat(p).matches("foo natural full join bar")
    }

    @Test
    fun matchesNaturalFullOuterJoin() {
        assertThat(p).matches("foo natural full outer join bar")
    }

    @Test
    fun matchesNaturalRightJoin() {
        assertThat(p).matches("foo natural right join bar")
    }

    @Test
    fun matchesNaturalRightOuterJoin() {
        assertThat(p).matches("foo natural right outer join bar")
    }

    @Test
    fun matchesNaturalLeftJoin() {
        assertThat(p).matches("foo natural left join bar")
    }

    @Test
    fun matchesNaturalLeftOuterJoin() {
        assertThat(p).matches("foo natural left outer join bar")
    }

    @Test
    fun matchesOuterJoinWithQueryPartition() {
        assertThat(p).matches("foo partition by a, b left join bar on foo.a = bar.a")
        assertThat(p).matches("foo partition by (a, b) left join bar on foo.a = bar.a")

        assertThat(p).matches("foo left join bar partition by a, b on foo.a = bar.a")
        assertThat(p).matches("foo left join bar partition by (a, b) on foo.a = bar.a")
    }

    @Test
    fun matchesJoinSubqueryWithTable() {
        assertThat(p).matches("(select a from foo) f join bar b on f.a = b.a")
    }

    @Test
    fun matchesJoinTableWithSubquery() {
        assertThat(p).matches("foo join (select a from bar) b on foo.a = b.a")
    }

    @Test
    fun matchesNestedJoin() {
        assertThat(p).matches("(foo join bar on foo.a = bar.a) join bar on foo.a = bar.a")
    }


    @Test
    fun matchesNestedJoinWithoutParentheses() {
        assertThat(p).matches("hdr a inner join sh s inner join ca c on c.id = s.id on a.va = s.va")
        assertThat(p).matches("a left join b join c on c.id = b.id on b.id = a.id")
    }

    @Test
    fun doesNotMatchNestedInnerJoinWithoutACondition() {
        assertThat(p).notMatches("a join b join c on c.id = b.id")
    }

    @Test
    fun matchesJoinToOne() {
        listOf(
            "sale s join to one (store t)",
            "shop.sale s join to one (shop.store t, shop.item i)",
            "sale s join to one (store t on t.id = s.store_id, item)",
            "sale join to one (left outer join store left outer join item)",
            "sale join to one (outer join store t on t.id = store_id inner join item)",
            "sale join to one (store t inner join item i, clerk)",
            "sale s join to one (store t) join region r on r.id = t.region_id",
            "sale join to one (store) right join region on region.id = store.region_id",
            "sale join to one (store) cross join region",
            "(sale join to one (store))",
        ).forEach { assertThat(p).describedAs(it).matches(it) }
    }

    @Test
    fun rejectsJoinToOneFormsOracleRejects() {
        listOf(
            "sale join to one ()",
            "sale join to one store",
            "sale join to one (left join store)",
            "sale join to one (store join item)",
            "sale join to one (store, inner join item)",
            "sale join to one (store using (id))",
            "sale join to one (store,)",
            "sale join to one (natural join store)",
            "sale inner join to one (store)",
            "sale left join to one (store)",
            "sale join to one (store) join to one (item)",
        ).forEach { assertThat(p).describedAs(it).notMatches(it) }
    }

    @Test
    fun keepsEachItemOfJoinToOneApart() {
        val clause = p.parse("sale join to one (store t on t.id = store_id inner join item, clerk)")
            .getFirstChild(DmlGrammar.JOIN_TO_ONE_CLAUSE)
        assertThatAst(clause.getChildren(DmlGrammar.JOIN_TO_ONE_ITEM).map { item -> item.children.map { it.name } }).containsExactly(
            listOf("DML_TABLE_EXPRESSION_CLAUSE", "ON_OR_USING_EXPRESSION"),
            listOf("INNER", "JOIN", "DML_TABLE_EXPRESSION_CLAUSE"),
            listOf("DML_TABLE_EXPRESSION_CLAUSE"))
    }
}
