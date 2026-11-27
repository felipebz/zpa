//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.metrics

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.Token
import com.felipebz.flr.api.Trivia
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.checks.PlSqlCheck

public class MetricsVisitor : PlSqlCheck() {

    public var numberOfStatements: Int = 0
        private set
    private val linesOfCode = HashSet<Int>()
    private val linesOfComments = HashSet<Int>()
    private val noSonar = HashSet<Int>()
    private val executableLines = HashSet<Int>()

    public val linesWithNoSonar: Set<Int>
        get() = noSonar

    override fun init() {
        subscribeTo(PlSqlGrammar.STATEMENT)
    }

    override fun visitNode(node: AstNode) {
        if (node.hasDirectChildren(PlSqlGrammar.BLOCK_STATEMENT))
            return

        numberOfStatements++
        executableLines.add(node.tokenLine)
    }

    override fun visitToken(token: Token) {
        for (line in token.line .. token.endLine) {
            linesOfCode.add(line)
        }
    }

    override fun visitComment(trivia: Trivia, content: String) {
        val comment = trivia.token.value
        val line = trivia.token.line
        val endLine = trivia.token.endLine
        val firstLineContainsNoSonar = comment.indexOfAny(newlineChars).let {
            if (it == -1) {
                comment.contains("NOSONAR")
            } else {
                comment.regionMatches(0, "NOSONAR", 0, it)
            }
        }

        for (i in line .. endLine) {
            linesOfComments.add(i)
        }

        if (firstLineContainsNoSonar) {
            linesOfComments.remove(line)
            noSonar.add(line)
        }
    }

    public fun getLinesOfCode(): Set<Int> = linesOfCode

    public fun getLinesOfComments(): Set<Int> = linesOfComments

    public fun getExecutableLines(): Set<Int> = executableLines

    public companion object {
        private val newlineChars = charArrayOf('\n', '\r')
    }

}
