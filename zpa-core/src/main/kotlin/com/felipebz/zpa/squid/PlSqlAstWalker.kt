//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.squid

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.AstNodeType
import com.felipebz.flr.api.Token
import com.felipebz.flr.api.Trivia
import com.felipebz.zpa.api.PlSqlVisitorContext
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.api.checks.PlSqlVisitor
import com.felipebz.zpa.api.squid.PlSqlCommentAnalyzer
import com.felipebz.zpa.dynamicsql.DynamicSqlIssues
import java.util.*

public class PlSqlAstWalker(private val checks: Collection<PlSqlVisitor>) {

    private val rawVisitorsByNodeType = IdentityHashMap<AstNodeType, MutableList<PlSqlVisitor>>()
    private val typedVisitorsByNodeType = IdentityHashMap<AstNodeType, MutableList<PlSqlVisitor>>()
    private val callbackVisitors = checks.mapNotNull { check ->
        val capabilities = callbackCapabilities[check.javaClass]
        if (capabilities.visitsToken || capabilities.visitsComment) {
            CallbackVisitor(check, capabilities.visitsToken, capabilities.visitsComment)
        } else {
            null
        }
    }
    private val fileDispatch = Dispatch(rawVisitorsByNodeType, typedVisitorsByNodeType, callbackVisitors)
    private var lastVisitedToken: Token? = null

    /**
     * The checks among [checks] that also visit the SQL text of the file's dynamic statements, between their
     * `visitFile` and `leaveFile`, with node and token callbacks but no comment callbacks.
     */
    internal var dynamicSqlChecks: Collection<PlSqlVisitor> = emptyList()

    @OptIn(ZpaExperimentalApi::class)
    public fun walk(context: PlSqlVisitorContext) {
        walk(context, SemanticScanCapabilities(createNotPreparedProjectAnalysis()))
    }

    @OptIn(ZpaExperimentalApi::class)
    internal fun walk(context: PlSqlVisitorContext, capabilities: SemanticScanCapabilities) {
        rawVisitorsByNodeType.clear()
        typedVisitorsByNodeType.clear()
        lastVisitedToken = null

        for (check in checks) {
            prepareCheck(check, context, capabilities)
        }

        val tree = context.rootTree()
        if (tree != null) {
            try {
                for (check in checks) {
                    check.visitFile(tree)
                }
                visit(tree, fileDispatch)
                if (dynamicSqlChecks.isNotEmpty()) {
                    visitDynamicSql(context)
                }
                for (check in checks) {
                    check.leaveFile(tree)
                }
            } catch (e: Exception) {
                val plsqlFile = context.plSqlFile()
                if (plsqlFile != null) {
                    throw AnalysisException("Error executing checks on file ${plsqlFile.fileName()}: ${e.message}", e)
                } else {
                    throw AnalysisException("Error executing checks: ${e.message}", e)
                }
            }
        }
    }

    @OptIn(ZpaExperimentalApi::class)
    private fun prepareCheck(check: PlSqlVisitor, context: PlSqlVisitorContext, capabilities: SemanticScanCapabilities) {
        if (check is PlSqlCheck) {
            check.installProjectAnalysisForScan(capabilities.projectAnalysis)
        }
        check.context = context
        check.startScan()
        check.resetSyntaxViewSubscriptions()
        check.init()

        for (type in check.subscribedKinds()) {
            rawVisitorsByNodeType.getOrPut(type) { mutableListOf() }.add(check)
        }
        for (type in check.syntaxViewSubscribedKinds()) {
            typedVisitorsByNodeType.getOrPut(type) { mutableListOf() }.add(check)
        }
    }

    /**
     * Visits the text of each value that the dynamic statements of the file run, once, with [dynamicSqlChecks] only,
     * then fits the issues they reported there to the scanned file.
     */
    @OptIn(ZpaExperimentalApi::class)
    private fun visitDynamicSql(context: PlSqlVisitorContext) {
        val texts = context.dynamicSqlSources()?.values().orEmpty().mapNotNull(context::dynamicSql).filter { !it.holesDropped }
        if (texts.isEmpty()) return
        val visitors: Set<PlSqlVisitor> = Collections.newSetFromMap(IdentityHashMap<PlSqlVisitor, Boolean>()).apply { addAll(dynamicSqlChecks) }
        fun only(byType: Map<AstNodeType, List<PlSqlVisitor>>): Map<AstNodeType, List<PlSqlVisitor>> =
            IdentityHashMap<AstNodeType, List<PlSqlVisitor>>().also { result ->
                byType.forEach { (type, list) -> list.filter { it in visitors }.takeIf { it.isNotEmpty() }?.let { result[type] = it } }
            }
        // A comment inside a literal is no comment of the file: comment callbacks do not run.
        val callbacks = callbackVisitors.filter { it.visitor in visitors && it.visitsToken }
            .map { CallbackVisitor(it.visitor, visitsToken = true, visitsComment = false) }
        val dispatch = Dispatch(only(rawVisitorsByNodeType), only(typedVisitorsByNodeType), callbacks)
        val reporting = dynamicSqlChecks.filterIsInstance<PlSqlCheck>()
        for (text in texts) {
            val marks = IntArray(reporting.size) { reporting[it].issueCount() }
            lastVisitedToken = null
            visit(text.root, dispatch)
            reporting.forEachIndexed { index, check -> DynamicSqlIssues.adjust(check, marks[index], text) }
        }
        lastVisitedToken = null
    }

    private fun visit(ast: AstNode, dispatch: Dispatch) {
        val rawNodeVisitors = dispatch.raw[ast.type] ?: emptyList()
        val typedNodeVisitors = dispatch.typed[ast.type] ?: emptyList()
        visitNode(ast, rawNodeVisitors)
        visitSyntaxViews(ast, typedNodeVisitors)
        visitToken(ast, dispatch.callbacks)
        visitChildren(ast, dispatch)
        leaveNode(ast, rawNodeVisitors)
    }

    private fun leaveNode(ast: AstNode, nodeVisitors: List<PlSqlVisitor>) {
        for (i in nodeVisitors.indices.reversed()) {
            nodeVisitors[i].leaveNode(ast)
        }
    }

    private fun visitChildren(ast: AstNode, dispatch: Dispatch) {
        val children = ast.children
        var index = 0
        while (index < children.size) {
            visit(children[index], dispatch)
            index++
        }
    }

    private fun visitToken(ast: AstNode, callbacks: List<CallbackVisitor>) {
        if (ast.hasToken() && lastVisitedToken !== ast.token) {
            lastVisitedToken = ast.token
            for (i in 0 until callbacks.size) {
                val callbackVisitor = callbacks[i]
                if (callbackVisitor.visitsToken) {
                    callbackVisitor.visitor.visitToken(ast.token)
                }

                if (callbackVisitor.visitsComment) {
                    visitComments(callbackVisitor.visitor, ast.token)
                }
            }
        }
    }

    private fun visitComments(visitor: PlSqlVisitor, token: Token) {
        val allTrivia = token.trivia
        for (i in 0 until allTrivia.size) {
            val trivia = allTrivia[i]
            // Only comments: conditional-compilation text is skipped-text trivia.
            if (!trivia.isComment) continue
            visitor.visitComment(trivia, PlSqlCommentAnalyzer.getContents(trivia.token.originalValue))
        }
    }

    private fun visitNode(ast: AstNode, nodeVisitors: List<PlSqlVisitor>) {
        for (i in 0 until nodeVisitors.size) {
            nodeVisitors[i].visitNode(ast)
        }
    }

    private fun visitSyntaxViews(ast: AstNode, nodeVisitors: List<PlSqlVisitor>) {
        for (i in 0 until nodeVisitors.size) {
            nodeVisitors[i].dispatchSyntaxViews(ast)
        }
    }

    private class Dispatch(
        val raw: Map<AstNodeType, List<PlSqlVisitor>>,
        val typed: Map<AstNodeType, List<PlSqlVisitor>>,
        val callbacks: List<CallbackVisitor>
    )

    private class CallbackVisitor(val visitor: PlSqlVisitor,
                                  val visitsToken: Boolean,
                                  val visitsComment: Boolean)

    private class CallbackCapabilities(val visitsToken: Boolean,
                                       val visitsComment: Boolean)

    private companion object {
        private val callbackCapabilities = object : ClassValue<CallbackCapabilities>() {
            override fun computeValue(type: Class<*>): CallbackCapabilities {
                val visitsToken = type.getMethod("visitToken", Token::class.java).declaringClass != PlSqlVisitor::class.java
                val visitsComment = type.getMethod("visitComment", Trivia::class.java, String::class.java).declaringClass != PlSqlVisitor::class.java
                return CallbackCapabilities(visitsToken, visitsComment)
            }
        }
    }

}
