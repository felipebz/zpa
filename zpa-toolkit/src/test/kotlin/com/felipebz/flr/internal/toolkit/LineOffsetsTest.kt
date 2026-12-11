//
// SPDX-FileCopyrightText: 2010-2021 SonarSource SA
// SPDX-FileCopyrightText: 2021 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.flr.internal.toolkit

import com.felipebz.flr.api.GenericTokenType
import com.felipebz.flr.api.Token
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.URISyntaxException

class LineOffsetsTest {
    @Test
    fun startOffset() {
        val foo = mockToken(1, 0, "foo")
        val bar = mockToken(2, 2, "bar")
        val lineOffsets = LineOffsets("foo\n??bar")
        assertThat(lineOffsets.getStartOffset(foo)).isEqualTo(0)
        assertThat(lineOffsets.getStartOffset(bar)).isEqualTo(6)
    }

    @Test
    fun endOffsetSingleLine() {
        val foo = mockToken(1, 0, "foo")
        val bar = mockToken(2, 2, "bar")
        val lineOffsets = LineOffsets("foo\n??bar...")
        assertThat(lineOffsets.getEndOffset(foo)).isEqualTo(3)
        assertThat(lineOffsets.getEndOffset(bar)).isEqualTo(9)
    }

    @Test
    fun endOffsetMultiLine() {
        val foo = mockToken(1, 0, "foo")
        val bar = mockToken(2, 2, "bar\nbaz")
        val lineOffsets = LineOffsets("foo\n??bar\nbaz...")
        assertThat(lineOffsets.getEndOffset(foo)).isEqualTo(3)
        assertThat(lineOffsets.getEndOffset(bar)).isEqualTo(13)
    }

    @Test
    fun endOffsetMultiLineRNSingleOffsetIncrement() {
        val foo = mockToken(1, 0, "foo")
        val bar = mockToken(2, 2, "bar\r\nbaz")
        val lineOffsets = LineOffsets("foo\n??bar\r\nbaz...")
        assertThat(lineOffsets.getEndOffset(foo)).isEqualTo(3)
        assertThat(lineOffsets.getEndOffset(bar)).isEqualTo(13)
    }

    @Test
    fun endOffsetMultiLineRNewLine() {
        val foo = mockToken(1, 0, "foo")
        val bar = mockToken(2, 2, "bar\rbaz")
        val lineOffsets = LineOffsets("foo\n??bar\rbaz...")
        assertThat(lineOffsets.getEndOffset(foo)).isEqualTo(3)
        assertThat(lineOffsets.getEndOffset(bar)).isEqualTo(13)
    }

    @Test
    fun offset() {
        val lineOffsets = LineOffsets("int a = 0;\nint b = 0;")
        assertThat(lineOffsets.getOffset(2, 4)).isEqualTo(15)
        assertThat(lineOffsets.getOffset(2, 100)).isEqualTo(21)
        assertThat(lineOffsets.getOffset(100, 100)).isEqualTo(21)
    }

    @Test
    fun offsetCariageReturnAsNewLine() {
        val lineOffsets = LineOffsets("\rfoo")
        assertThat(lineOffsets.getOffset(1, 0)).isEqualTo(0)
        assertThat(lineOffsets.getOffset(2, 0)).isEqualTo(1)
    }

    @Test
    fun offsetCariageReturnAndLineFeedAsSingleOffset() {
        val lineOffsets = LineOffsets("\r\nfoo")
        assertThat(lineOffsets.getOffset(1, 0)).isEqualTo(0)
        assertThat(lineOffsets.getOffset(2, 0)).isEqualTo(1)
    }

    @Test
    fun offsetBadLine() {
        assertThrows<IllegalArgumentException> {
            val lineOffsets = LineOffsets("")
            lineOffsets.getOffset(0, 0)
        }
    }

    @Test
    fun offsetBadColumn() {
        assertThrows<IllegalArgumentException> {
            val lineOffsets = LineOffsets("")
            lineOffsets.getOffset(1, -1)
        }
    }

    @Test
    fun rangeOfLineOneNodeIgnoresLeadingByteOrderMark() {
        val text = "\uFEFFalpha beta\ngamma"
        val lineOffsets = LineOffsets(text)
        val beta = mockToken(1, 6, "beta")
        val gamma = mockToken(2, 0, "gamma")
        assertThat(text.substring(lineOffsets.getStartOffset(beta), lineOffsets.getEndOffset(beta))).isEqualTo("beta")
        assertThat(text.substring(lineOffsets.getStartOffset(gamma), lineOffsets.getEndOffset(gamma))).isEqualTo("gamma")
    }

    @Test
    fun rangeOfLineOneNodeWithoutByteOrderMark() {
        val text = "alpha beta\ngamma"
        val lineOffsets = LineOffsets(text)
        val beta = mockToken(1, 6, "beta")
        val gamma = mockToken(2, 0, "gamma")
        assertThat(text.substring(lineOffsets.getStartOffset(beta), lineOffsets.getEndOffset(beta))).isEqualTo("beta")
        assertThat(text.substring(lineOffsets.getStartOffset(gamma), lineOffsets.getEndOffset(gamma))).isEqualTo("gamma")
    }

    companion object {
        fun mockToken(line: Int, column: Int, value: String?): Token {
            return try {
                Token.builder()
                    .setLine(line)
                    .setColumn(column)
                    .setValueAndOriginalValue(value!!)
                    .setType(GenericTokenType.IDENTIFIER)
                    .build()
            } catch (e: URISyntaxException) {
                throw RuntimeException(e)
            }
        }
    }
}
