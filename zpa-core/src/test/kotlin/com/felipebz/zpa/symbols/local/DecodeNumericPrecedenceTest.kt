//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

@file:OptIn(com.felipebz.zpa.api.annotations.ZpaExperimentalApi::class)

package com.felipebz.zpa.symbols.local

import com.felipebz.zpa.api.project.ProjectArgumentType
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class DecodeNumericPrecedenceTest {
    private val number = ProjectArgumentType.builtIn("NUMBER")
    private val float = ProjectArgumentType.builtIn("BINARY_FLOAT")
    private val double = ProjectArgumentType.builtIn("BINARY_DOUBLE")
    private val text = ProjectArgumentType.builtIn("VARCHAR2")
    private val nullValue = ProjectArgumentType.nullLiteral()

    private fun decode(vararg arguments: ProjectArgumentType) = StandardFunctions.result("DECODE", arguments.toList(), sql = true)

    @Test
    fun numericPrecedenceUsesResultsAndDefaultNotComparedValues() {
        assertThat(decode(double, float, number, double, number)).isEqualTo("NUMBER")
        assertThat(decode(number, number, number, number, float)).isEqualTo("BINARY_FLOAT")
        assertThat(decode(number, number, number, number, float, double)).isEqualTo("BINARY_DOUBLE")
        assertThat(decode(number, number, number, float)).isEqualTo("BINARY_FLOAT")
    }

    @Test
    fun numericFirstResultPromotesDespiteCharacterOrNullSearch() {
        assertThat(decode(text, text, number, double)).isEqualTo("BINARY_DOUBLE")
        assertThat(decode(number, nullValue, number, float)).isEqualTo("BINARY_FLOAT")
        assertThat(decode(number, number, number, text)).isEqualTo("NUMBER")
        assertThat(decode(number, number, number, nullValue)).isEqualTo("NUMBER")
    }

    @Test
    fun firstResultAndUnknownResultStillMatter() {
        assertThat(decode(number, number, text, double)).isEqualTo("VARCHAR2")
        assertThat(decode(number, number, nullValue, double)).isEqualTo("VARCHAR2")
        assertThat(decode(number, number, number, ProjectArgumentType.unknown())).isNull()
        assertThat(decode(number, number, number, ProjectArgumentType.builtIn("DATE"))).isNull()
    }
}
