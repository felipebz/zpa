//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.squid

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.PlSqlGrammar
import com.felipebz.zpa.api.checks.PlSqlVisitor
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Path

class AstScannerExtraVisitorTest {
    private class Source : PlSqlFile {
        override fun contents() = "begin\n  null;\n  null;\nend;\n/\n"
        override fun fileName() = "sample.sql"
        override fun path(): Path = Path.of("sample.sql")
        override fun type() = PlSqlFile.Type.MAIN
    }

    private class NullStatementCounter : PlSqlVisitor() {
        var count = 0

        override fun init() {
            subscribeTo(PlSqlGrammar.NULL_STATEMENT)
        }

        override fun visitNode(node: AstNode) {
            count++
        }
    }

    @Test
    fun extraVisitorThatIsNotACheckRunsAndContributesNoIssues() {
        val counter = NullStatementCounter()

        val result = AstScanner(emptyList(), null, false).scanFile(Source(), listOf(counter))

        assertThat(counter.count).isEqualTo(2)
        assertThat(result.issues).isEmpty()
    }
}
