//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.squid

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.GenericTokenType
import com.felipebz.flr.api.Token
import com.felipebz.flr.api.Trivia
import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.PlSqlVisitorContext
import com.felipebz.zpa.api.annotations.VisitsDynamicSql
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.api.checks.PlSqlVisitor
import com.felipebz.zpa.api.dynamicsql.DynamicSqlText
import com.felipebz.zpa.api.semantics.ValueCategory
import com.felipebz.zpa.checks.IssueLocation
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Path

@OptIn(ZpaExperimentalApi::class)
class DynamicSqlWalkTest {

    private class Source(private val text: String) : PlSqlFile {
        override fun contents() = text
        override fun fileName() = "probe.sql"
        override fun path(): Path = Path.of("probe.sql")
        override fun type() = PlSqlFile.Type.MAIN
    }

    /** Reports every token of a dynamic text, with the range of the expression that builds the text. */
    @VisitsDynamicSql
    private class EveryToken : PlSqlCheck() {
        val events = ArrayList<String>()
        val expressions = HashMap<Pair<Int, Int>, Pair<Token, Token>>()
        val categories = ArrayList<ValueCategory>()
        private var current: DynamicSqlText? = null

        override fun init() {
            subscribeTo(PlSqlGrammar.FILE_INPUT, PlSqlGrammar.VARIABLE_NAME)
        }

        override fun visitFile(node: AstNode) {
            events += "visitFile"
        }

        override fun leaveFile(node: AstNode) {
            events += "leaveFile"
        }

        override fun visitComment(trivia: Trivia, content: String) {
            events += "comment $content"
        }

        override fun visitNode(node: AstNode) {
            if (node.type === PlSqlGrammar.FILE_INPUT) current = context.dynamicSqlTextOf(node)
            else if (context.dynamicSqlTextOf(node) != null) categories += context.valueCategory(node)
        }

        override fun visitToken(token: Token) {
            val text = current ?: return
            if (token.type === GenericTokenType.EOF) return
            events += "text ${token.value}"
            val expression = text.expression ?: return
            addIssue(token, token.value)
            expressions[token.line to token.column] = expression.token to expression.lastToken
        }
    }

    /** The same, for a check that does not opt in. */
    private class NotOptedIn : PlSqlCheck() {
        override fun init() {
            subscribeTo(PlSqlGrammar.COMPARISON_EXPRESSION)
        }

        override fun visitNode(node: AstNode) {
            addIssue(node, "comparison")
        }
    }

    private class ContextKeeper : PlSqlVisitor() {
        var kept: PlSqlVisitorContext? = null

        override fun leaveFile(node: AstNode) {
            kept = context
        }
    }

    private val source = """
        create or replace procedure probe_ranges(p_tab varchar2) is
          l_cursor sys_refcursor;
        begin
          execute immediate 'delete from order_log where note = ''x''';
          open l_cursor for 'select * from order_log where sta' ||
            'tus = 1';
          execute immediate 'delete from order_log where note = ''a' || chr(10) || 'b''';
          execute immediate 'delete from order_log
             where kind = 1';
          execute immediate 'delete from ' || p_tab || ' where kind = 2';
          execute immediate 'delete from order_log /* NOSONAR */ where kind = 3';
        end;
        /
    """.trimIndent()

    private val lines = source.lines()

    private fun scan(vararg checks: PlSqlCheck, extra: List<PlSqlVisitor> = emptyList()) =
        AstScanner(checks.toList(), null, false).scanFile(Source(source), extra)

    private fun at(line: Int, text: String) = lines[line - 1].indexOf(text).also { assertThat(it).isNotNegative }

    private fun range(location: IssueLocation) =
        listOf(location.startLine(), location.startLineOffset(), location.endLine(), location.endLineOffset())

    @Test
    fun everyRangeIsARangeOfTheFileInsideTheExpressionThatBuildsTheText() {
        val check = EveryToken()
        scan(check)
        val locations = check.issues().map { it.primaryLocation() }
        assertThat(locations).isNotEmpty
        for (location in locations) {
            val (startLine, startOffset, endLine, endOffset) = range(location)
            assertThat(startLine).describedAs(location.message()).isBetween(1, endLine)
            assertThat(endLine).isLessThanOrEqualTo(lines.size)
            assertThat(startOffset).isBetween(0, lines[startLine - 1].length)
            assertThat(endOffset).isBetween(0, lines[endLine - 1].length)
            if (startLine == endLine) assertThat(startOffset).isLessThanOrEqualTo(endOffset)
            val (first, last) = check.expressions.getValue(startLine to startOffset)
            assertThat(startLine to startOffset).describedAs(location.message()).matches { (line, column) -> line > first.line || line == first.line && column >= first.column }
            assertThat(endLine to endOffset).describedAs(location.message()).matches { (line, column) -> line < last.endLine || line == last.endLine && column <= last.endColumn }
        }
    }

    @Test
    fun theEndOfATokenIsItsEndInTheFile() {
        val check = EveryToken()
        scan(check)
        val byMessage = check.issues().map { it.primaryLocation() }.groupBy { it.message() }
        // After `''` escapes: the literal `'x'` is written `''x''`.
        assertThat(byMessage.getValue("'x'").map(::range)).containsExactly(listOf(4, at(4, "''x''"), 4, at(4, "''x''") + 5))
        // Split between two literals on two lines.
        assertThat(byMessage.getValue("STATUS").map(::range)).containsExactly(listOf(5, at(5, "sta'"), 6, at(6, "tus") + 3))
        // A line break from CHR(10) that the file does not have.
        assertThat(byMessage.getValue("'a\nb'").map(::range)).containsExactly(listOf(7, at(7, "''a"), 7, at(7, "b'''") + 3))
        // A literal that spans lines of the file.
        assertThat(byMessage.getValue("KIND").map(::range)).contains(listOf(9, at(9, "kind"), 9, at(9, "kind") + 4))
    }

    @Test
    fun anIssueOnAPlaceholderIsDropped() {
        val check = EveryToken()
        scan(check)
        assertThat(check.events).contains("text ZPA$1")
        assertThat(check.issues().map { it.primaryLocation().message() }).doesNotContain("ZPA$1").contains("WHERE")
    }

    @Test
    fun textsAreVisitedBetweenVisitFileAndLeaveFileWithoutComments() {
        val check = EveryToken()
        scan(check)
        assertThat(check.events.first()).isEqualTo("visitFile")
        assertThat(check.events.last()).isEqualTo("leaveFile")
        assertThat(check.events.count { it == "visitFile" || it == "leaveFile" }).isEqualTo(2)
        assertThat(check.events).noneMatch { it.startsWith("comment") }
        assertThat(check.events).contains("text WHERE")
    }

    @Test
    fun theContextAnswersANodeOfATextWithoutTheFile() {
        val check = EveryToken()
        scan(check)
        assertThat(check.categories).isNotEmpty.allMatch { it is ValueCategory.Unavailable }
    }

    @Test
    fun aCheckThatDoesNotOptInGetsNoIssueFromAText() {
        val check = NotOptedIn()
        val result = scan(check)
        assertThat(check.issues()).isEmpty()
        assertThat(result.issues).isEmpty()
    }

    @Test
    fun anExtraVisitorThatOptsInVisitsNoText() {
        val check = EveryToken()
        scan(extra = listOf(check))
        assertThat(check.events).containsExactly("visitFile", "leaveFile")
    }

    @Test
    fun noTextIsParsedWithoutACheckThatOptsIn() {
        val keeper = ContextKeeper()
        scan(extra = listOf(keeper))
        assertThat(keeper.kept!!.dynamicSqlRequests()).isZero
        scan(NotOptedIn(), extra = listOf(keeper))
        assertThat(keeper.kept!!.dynamicSqlRequests()).isZero
        scan(EveryToken(), extra = listOf(keeper))
        assertThat(keeper.kept!!.dynamicSqlRequests()).isPositive
    }
}
