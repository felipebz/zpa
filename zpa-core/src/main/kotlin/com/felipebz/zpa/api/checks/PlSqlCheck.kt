//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.Token
import com.felipebz.zpa.api.PlSqlVisitorContext
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.dynamicsql.DynamicSqlText
import com.felipebz.zpa.api.project.ProjectAnalysis
import com.felipebz.zpa.api.squid.SemanticAstNode
import com.felipebz.zpa.api.syntax.SyntaxView
import com.felipebz.zpa.checks.IssueLocation
import com.felipebz.zpa.squid.createNotPreparedProjectAnalysis
import java.text.MessageFormat
import java.util.*

@OptIn(ZpaExperimentalApi::class)
public open class PlSqlCheck : PlSqlVisitor() {

    private val issues = ArrayList<PreciseIssue>()
    private var projectAnalysisForScan: ProjectAnalysis = createNotPreparedProjectAnalysis()

    override fun startScan() {
        issues.clear()
    }

    public fun semantic(node: AstNode): SemanticAstNode = node as SemanticAstNode

    /** Returns the read-only project capability for the current analysis run. */
    @ZpaExperimentalApi
    protected fun projectAnalysis(): ProjectAnalysis = projectAnalysisForScan

    @JvmSynthetic
    internal fun installProjectAnalysisForScan(projectAnalysis: ProjectAnalysis) {
        projectAnalysisForScan = projectAnalysis
    }

    public fun issues(): List<PreciseIssue> = Collections.unmodifiableList(issues)

    @JvmSynthetic
    internal fun issueCount(): Int = issues.size

    /** Replaces each issue added since [from] with what [transform] gives for it, or removes it when that is null. */
    @JvmSynthetic
    internal fun rewriteIssuesFrom(from: Int, transform: (PreciseIssue) -> PreciseIssue?) {
        if (from >= issues.size) return
        val rewritten = issues.subList(from, issues.size).mapNotNull(transform)
        issues.subList(from, issues.size).clear()
        issues.addAll(rewritten)
    }

    public fun scanFileForIssues(context: PlSqlVisitorContext): List<PreciseIssue> {
        issues.clear()
        scanFile(context)
        return issues()
    }

    public fun addIssue(node: AstNode, message: String): PreciseIssue {
        val newIssue = PreciseIssue(IssueLocation.preciseLocation(node, message))
        issues.add(newIssue)
        return newIssue
    }

    @ZpaExperimentalApi
    public fun addIssue(view: SyntaxView, message: String): PreciseIssue {
        return addIssue(view.astNode, message)
    }

    @ZpaExperimentalApi
    public fun addIssue(view: SyntaxView, message: String, vararg messageParameters: Any): PreciseIssue {
        return addIssue(view, format(message, messageParameters))
    }

    public fun addIssue(node: AstNode, message: String, vararg messageParameters: Any): PreciseIssue {
        return addIssue(node, format(message, messageParameters))
    }

    public fun addIssue(primaryLocation: IssueLocation): PreciseIssue {
        val newIssue = PreciseIssue(primaryLocation)
        issues.add(newIssue)
        return newIssue
    }

    /**
     * An issue on [node] of the dynamic SQL [text], over the range of the scanned file that writes it: inside the string
     * literals the text was built from, escapes and line breaks included. On the node's own tokens when that range is
     * not known.
     */
    @ZpaExperimentalApi
    public fun addIssue(text: DynamicSqlText, node: AstNode, message: String, vararg messageParameters: Any): PreciseIssue {
        val formatted = format(message, messageParameters)
        return addIssue(text.location(node, formatted) ?: IssueLocation.preciseLocation(node, formatted))
    }

    public fun addLineIssue(message: String, lineNumber: Int): PreciseIssue {
        val newIssue = PreciseIssue(IssueLocation.atLineLevel(message, lineNumber))
        issues.add(newIssue)
        return newIssue
    }

    public fun addLineIssue(message: String, lineNumber: Int, vararg messageParameters: Any): PreciseIssue {
        return addLineIssue(format(message, messageParameters), lineNumber)
    }

    public fun addFileIssue(message: String): PreciseIssue {
        val newIssue = PreciseIssue(IssueLocation.atFileLevel(message))
        issues.add(newIssue)
        return newIssue
    }

    public fun addFileIssue(message: String, vararg messageParameters: Any): PreciseIssue {
        return addFileIssue(format(message, messageParameters))
    }

    public fun addIssue(token: Token, message: String): PreciseIssue {
        return addIssue(AstNode(token), message)
    }

    public fun addIssue(token: Token, message: String, vararg messageParameters: Any): PreciseIssue {
        return addIssue(token, format(message, messageParameters))
    }

    /** The message with its parameters, a number in the same form whatever the default locale. */
    private fun format(message: String, parameters: Array<out Any>): String = MessageFormat(message, Locale.ROOT).format(parameters)

    public class PreciseIssue(private val primaryLocation: IssueLocation) {
        private var cost: Int? = null
        private val secondaryLocations = mutableListOf<IssueLocation>()

        public fun cost(): Int? = cost

        public fun withCost(cost: Int): PlSqlCheck.PreciseIssue = apply {
            this.cost = cost
        }

        public fun primaryLocation(): IssueLocation = primaryLocation

        public fun secondary(node: AstNode, message: String): PlSqlCheck.PreciseIssue = apply {
            secondaryLocations.add(IssueLocation.preciseLocation(node, message))
        }

        public fun secondary(issueLocation: IssueLocation): PlSqlCheck.PreciseIssue= apply {
            secondaryLocations.add(issueLocation)
        }

        public fun secondaryLocations(): List<IssueLocation> = secondaryLocations
    }
}
