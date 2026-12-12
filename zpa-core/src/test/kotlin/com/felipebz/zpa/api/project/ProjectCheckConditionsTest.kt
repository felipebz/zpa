//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(ZpaExperimentalApi::class)

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ProjectCheckConditionsTest {
    private fun id(name: String) = ProjectIdentifier.fromSource(name)
    private fun columns(condition: String) = ProjectCheckConditions.notNullColumns(condition)

    @Test
    fun aPartJoinedWithAndRequiresItsColumn() {
        assertThat(columns("code is not null")).containsExactly(id("CODE"))
        assertThat(columns("\"Code\" IS NOT NULL")).containsExactly(id("\"Code\""))
        assertThat(columns("((code is not null)) and (qty > 0) and (\"LOT\" is not null)")).containsExactly(id("CODE"), id("LOT"))
        assertThat(columns("qty between 1 and 9 and code is not null")).containsExactly(id("CODE"))
        assertThat(columns("code /* the key */ is -- of the row\n not null")).containsExactly(id("CODE"))
        assertThat(columns("note = 'a or b' and code is not null")).containsExactly(id("CODE"))
    }

    @Test
    fun anyOtherShapeProvesNothing() {
        assertThat(
            listOf(
                "code is not null or qty > 0",
                "qty > 0 or code is not null and lot is not null",
                "not (code is null)",
                "nvl(code, 'x') is not null",
                "code is not null = 1",
                "case when qty > 0 and code is not null and lot = 1 then 1 end = 1",
                "(code is not null",
                "code is not null and note = 'open",
                "null is not null",
                "t.code is not null"
            ).flatMap(::columns)
        ).isEmpty()
    }
}
